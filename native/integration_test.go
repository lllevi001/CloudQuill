package main

import (
	"context"
	"encoding/json"
	"encoding/pem"
	"fmt"
	"github.com/rclone/rclone/backend/iclouddrive/api"
	"github.com/rclone/rclone/fs"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

// No remote network calls or account credentials. Exercise the rclone JSON adapter over loopback.
func TestVault(t *testing.T) {
	var docCalls int
	var srv *httptest.Server
	srv = httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		switch r.URL.Path {
		case "/retrieveItemDetailsInFolders":
			b, _ := io.ReadAll(r.Body)
			switch {
			case strings.Contains(string(b), "CloudDocs"):
				fmt.Fprint(w, `[{"status":"OK","items":[{"type":"APP_LIBRARY","name":"Obsidian","drivewsid":"app"}]}]`)
			case strings.Contains(string(b), "app"):
				fmt.Fprint(w, `[{"status":"OK","items":[{"type":"FOLDER","name":"笔记","drivewsid":"vault"}]}]`)
			case strings.Contains(string(b), "vault"):
				fmt.Fprint(w, `[{"status":"OK","items":[{"type":"FOLDER","name":".obsidian","drivewsid":"cfg"},{"type":"FILE","name":"示例","extension":"md","drivewsid":"FILE::iCloud.md.obsidian::doc","etag":"b","size":0}]}]`)
			default:
				t.Error("unexpected directory")
				w.WriteHeader(400)
			}
		case "/ws/iCloud.md.obsidian/download/by_id":
			docCalls++
			if r.URL.Query().Get("document_id") == "sample" {
				fmt.Fprintf(w, `{"data_token":{"url":%q}}`, srv.URL+"/file")
				return
			}
			fmt.Fprint(w, `{}`)
		case "/file":
			fmt.Fprint(w, "# 笔记")
		default:
			t.Error("unexpected request")
			w.WriteHeader(400)
		}
	}))
	defer srv.Close()
	cache = t.TempDir()
	ca := filepath.Join(cache, "fixture.pem")
	cert := pem.EncodeToMemory(&pem.Block{Type: "CERTIFICATE", Bytes: srv.Certificate().Raw})
	if e := os.WriteFile(ca, cert, 0600); e != nil {
		t.Fatal(e)
	}
	fs.GetConfig(context.Background()).CaCert = []string{ca}
	if clientID == "" {
		t.Fatal("missing client option")
	}
	c, e := api.New("", "", "", clientID, nil, nil, tag, api.WsDrive)
	if e != nil {
		t.Fatal(e)
	}
	if c.Session.SetDomainToUse("iCloud.com.cn") != nil {
		t.Fatal("region")
	}
	cfg := fmt.Sprintf(`{"webservices":{"drivews":{"url":%q},"docws":{"url":%q}}}`, srv.URL, srv.URL)
	if json.Unmarshal([]byte(cfg), &c.Session.AccountInfo) != nil {
		t.Fatal("fixture")
	}
	files, e = c.DriveService()
	if e != nil {
		t.Fatal(e)
	}
	ctx := context.Background()
	v := vaults(ctx)["items"].([]result)
	if len(v) != 1 || v[0]["name"] != "笔记" {
		t.Fatal("vault")
	}
	rows := listing(ctx, "vault")["items"].([]result)
	if len(rows) != 1 || rows[0]["name"] != "示例.md" {
		t.Fatal("list")
	}
	if download(ctx, request{ID: "FILE::iCloud.md.obsidian::doc", Size: 0})["ok"] != true {
		t.Fatal("zero")
	}
	if stat, e := os.Stat(filepath.Join(cache, "incoming")); e != nil || stat.Size() != 0 {
		t.Fatal("zero size")
	}
	if download(ctx, request{ID: "FILE::iCloud.md.obsidian::doc", Size: 1})["error"] != "partial" || docCalls != 1 {
		t.Fatal("missing URL")
	}
	sample := request{ID: "FILE::iCloud.md.obsidian::sample", Size: int64(len("# 笔记"))}
	if result := download(ctx, sample); result["ok"] != true {
		t.Fatal("download", result)
	}
	if content, e := os.ReadFile(filepath.Join(cache, "incoming")); e != nil || string(content) != "# 笔记" {
		t.Fatal("content")
	}
	sample.Size++
	if result := download(ctx, sample); result["error"] != "partial" {
		t.Fatal("short download", result)
	}
	if connect(ctx, session{})["error"] != "expired" {
		t.Fatal("missing session")
	}
	if authenticate(ctx, request{Op: "login"})["error"] != "empty" {
		t.Fatal("empty form")
	}
	if problem(fmt.Errorf("HTTP 503"))["error"] != "service" {
		t.Fatal("unavailable")
	}
}
