package main

/*
#include <stdlib.h>
*/
import "C"
import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log/slog"
	"net/url"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
	"unicode"
	"unsafe"

	cloud "github.com/rclone/rclone/backend/iclouddrive"
	"github.com/rclone/rclone/backend/iclouddrive/api"
	"github.com/rclone/rclone/fs"
	"github.com/rclone/rclone/fs/config"
	"github.com/rclone/rclone/fs/config/configmap"
	"github.com/rclone/rclone/fs/config/obscure"
	"golang.org/x/text/unicode/norm"
)

const tag = "yun"

type result map[string]any
type session struct{ Cookies, Trust string }
type request struct {
	Op, Cache, Account, Password, Answer, ID string
	Session                                  session
	Size                                     int64
}

var mu sync.Mutex
var files *api.DriveService
var auth configmap.Simple
var step string
var validUntil time.Time
var clientID string
var cache string
var expired = errors.New("expired")
var incomplete = errors.New("incomplete")

func main() {}
func init() {
	fs.SetLogger(slog.DiscardHandler)
	info, _ := fs.Find("iclouddrive")
	clientID = info.Options.Get("client_id").String()
}
func forget() {
	auth = nil
	step = ""
	files = nil
	api.ClearCacheDir(tag)
	api.ClearCacheDir("_config")
}
func problem(e error) result {
	msg := strings.ToLower(e.Error())
	for _, p := range []struct{ part, code string }{
		{"incorrect username", "denied"}, {"incorrect password", "denied"}, {"invalid password", "denied"}, {"503", "service"}, {"429", "limit"},
		{"validate2facode", "code"}, {"validatesmscode", "code"}, {"interactive login", "expired"}, {"expired", "expired"}, {"reauth", "expired"}, {"421", "expired"}, {"401", "expired"},
		{"pcs", "approval"}, {"423", "approval"}, {"403", "denied"}, {"timeout", "network"}, {"no such host", "network"}, {"network", "network"}, {"dial tcp", "network"}, {"x509", "tls"}, {"incomplete", "partial"}, {"no space", "space"},
	} {
		if strings.Contains(msg, p.part) {
			return result{"error": p.code}
		}
	}
	return result{"error": "icloud"}
}
func authenticate(ctx context.Context, q request) result {
	if q.Op == "login" {
		forget()
		if q.Account == "" || q.Password == "" {
			return result{"error": "empty"}
		}
		pw, e := obscure.Obscure(q.Password)
		if e != nil {
			return problem(e)
		}
		auth = configmap.Simple{"apple_id": q.Account, "password": pw, "region": "china", "client_id": clientID, "service": "drive"}
	} else if auth == nil || time.Now().After(validUntil) || q.Answer == "" {
		forget()
		return problem(expired)
	}
	out, e := cloud.Config(ctx, tag, auth, fs.ConfigIn{State: step, Result: q.Answer})
	if e != nil {
		forget()
		return problem(e)
	}
	if out == nil {
		s := session{auth["cookies"], auth["trust_token"]}
		auth = nil
		step = ""
		if s.Trust == "" || s.Cookies == "" {
			return problem(expired)
		}
		return result{"session": s}
	}
	if out.Error != "" || out.Option == nil {
		forget()
		return result{"error": "code"}
	}
	step = out.State
	validUntil = time.Now().Add(5 * time.Minute)
	// The GCBD region is already explicit. Discard the password before waiting for confirmation.
	delete(auth, "password")
	switch out.Option.Name {
	case "config_2fa_phone":
		var phones []result
		for _, opt := range out.Option.Examples {
			phones = append(phones, result{"text": opt.Help, "value": opt.Value})
		}
		return result{"stage": "phone", "phones": phones}
	case "config_2fa":
		return result{"stage": "code"}
	case "config_2fa_sms":
		return result{"stage": "sms"}
	}
	forget()
	return result{"error": "icloud"}
}
func connect(ctx context.Context, s session) result {
	files = nil
	api.ClearCacheDir(tag)
	if s.Trust == "" || s.Cookies == "" {
		return problem(expired)
	}
	c, e := api.New("", "", s.Trust, clientID, cloud.ReadCookies(s.Cookies), nil, tag, api.WsDrive)
	if e != nil {
		return problem(e)
	}
	if c.Session.SetDomainToUse("iCloud.com.cn") != nil {
		return problem(expired)
	}
	if e = c.Authenticate(ctx); e != nil {
		return problem(e)
	}
	if c.Session.Requires2FA() {
		return problem(expired)
	}
	ws := c.Session.AccountInfo.Webservices
	for _, k := range []string{api.WsDrive, api.WsDocs} {
		if ws[k] == nil || !strings.HasPrefix(ws[k].URL, "https://") {
			return result{"error": "approval"}
		}
	}
	files, e = c.DriveService()
	if e != nil {
		return problem(e)
	}
	s.Cookies = c.Session.GetCookieString()
	return result{"session": s}
}
func entries(ctx context.Context, id string) ([]*api.DriveItem, error) {
	if id == "" {
		return nil, incomplete
	}
	rows, _, err := files.GetItemsByDriveID(ctx, []string{id}, true)
	if err != nil {
		return nil, err
	}
	if len(rows) != 1 || rows[0] == nil || (rows[0].Status != "" && rows[0].Status != "OK") {
		return nil, incomplete
	}
	return rows[0].Items, nil
}
func normalize(it *api.DriveItem) string {
	return norm.NFC.String(strings.Map(func(r rune) rune {
		if unicode.IsControl(r) {
			return -1
		}
		return r
	}, it.FullName()))
}
func vaults(ctx context.Context) result {
	top, e := entries(ctx, "FOLDER::com.apple.CloudDocs::root")
	if e != nil {
		return problem(e)
	}
	list := []result{}
	for _, a := range top {
		if a == nil || !a.IsFolder() {
			continue
		}
		nm := strings.ToLower(a.FullName())
		if nm != "obsidian" && nm != "icloud.md.obsidian" && nm != "icloud~md~obsidian" && !strings.Contains(strings.ToLower(a.Drivewsid), "md.obsidian") {
			continue
		}
		children, e := entries(ctx, a.Drivewsid)
		if e != nil {
			return problem(e)
		}
		for _, v := range children {
			if v == nil || !v.IsFolder() || strings.HasPrefix(v.Name, ".") {
				continue
			}
			list = append(list, result{"name": normalize(v), "id": v.Drivewsid})
		}
	}
	return result{"items": list}
}
func listing(ctx context.Context, id string) result {
	rows, e := entries(ctx, id)
	if e != nil {
		return problem(e)
	}
	out := make([]result, 0, len(rows))
	skipped := 0
	for _, it := range rows {
		if it == nil {
			skipped++
			continue
		}
		n := normalize(it)
		if strings.HasPrefix(n, ".") {
			continue
		}
		if it.Drivewsid == "" || n == "" || n != norm.NFC.String(it.FullName()) || (!it.IsFolder() && it.Type != "FILE") {
			skipped++
			continue
		}
		version := fmt.Sprint(it.Drivewsid, "/", it.Etag, "/", it.DateModified.UnixNano(), "/", it.Size)
		if it.Etag == "" && it.DateModified.IsZero() {
			version = ""
		}
		out = append(out, result{"name": n, "id": it.Drivewsid, "dir": it.IsFolder(), "size": it.Size, "version": version})
	}
	return result{"items": out, "skipped": skipped}
}
func download(ctx context.Context, q request) result {
	if q.ID == "" || q.Size < 0 {
		return problem(incomplete)
	}
	path := filepath.Join(cache, "incoming")
	f, e := os.OpenFile(path, os.O_WRONLY|os.O_CREATE|os.O_TRUNC, 0600)
	if e != nil {
		return result{"error": "space"}
	}
	defer f.Close()
	if q.Size == 0 {
		return result{"ok": true}
	}
	link, _, err := files.GetDownloadURLByDriveID(ctx, q.ID)
	if err != nil {
		return problem(err)
	}
	u, err := url.Parse(link)
	if err != nil || u.Scheme != "https" || u.Hostname() == "" {
		return problem(incomplete)
	}
	resp, err := files.DownloadFile(ctx, link, nil)
	if err != nil {
		return problem(err)
	}
	if resp == nil || resp.Body == nil {
		return problem(incomplete)
	}
	defer resp.Body.Close()
	n, err := io.Copy(f, io.LimitReader(resp.Body, q.Size+1))
	if err != nil {
		return problem(err)
	}
	if n != q.Size {
		return problem(incomplete)
	}
	return result{"ok": true}
}
func dispatch(q request) result {
	if cache == "" {
		if !filepath.IsAbs(q.Cache) {
			return result{"error": "space"}
		}
		cache = q.Cache
		config.SetCacheDir(cache)
	}
	ctx, cancel := context.WithTimeout(context.Background(), 3*time.Minute)
	defer cancel()
	switch q.Op {
	case "reset":
		forget()
		os.Remove(filepath.Join(cache, "incoming"))
		return result{"ok": true}
	case "login", "verify":
		return authenticate(ctx, q)
	case "connect":
		return connect(ctx, q.Session)
	case "close":
		files = nil
		return result{"ok": true}
	}
	if files == nil {
		return problem(expired)
	}
	switch q.Op {
	case "vaults":
		return vaults(ctx)
	case "list":
		return listing(ctx, q.ID)
	case "get":
		return download(ctx, q)
	}
	return problem(incomplete)
}

//export YunCall
func YunCall(buf *C.char, n C.int) (response *C.char) {
	mu.Lock()
	defer mu.Unlock()
	defer func() {
		if recover() != nil {
			auth = nil
			step = ""
			response = C.CString("{\"error\":\"partial\"}")
		}
	}()
	b := C.GoBytes(unsafe.Pointer(buf), n)
	defer clear(b)
	var q request
	if json.Unmarshal(b, &q) != nil {
		return nil
	}
	data, err := json.Marshal(dispatch(q))
	if err != nil {
		return nil
	}
	defer clear(data)
	return C.CString(string(data))
}
