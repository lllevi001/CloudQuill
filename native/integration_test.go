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
func TestDriveFolders(t *testing.T) {
	var docCalls int
	var srv *httptest.Server
	srv = httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "application/json")
		switch r.URL.Path {
		case "/retrieveItemDetailsInFolders":
			b, _ := io.ReadAll(r.Body)
			switch {
			case strings.Contains(string(b), "FOLDER::com.apple.CloudDocs::root"):
				fmt.Fprint(w, `[{"status":"OK","items":[
					{"type":"FOLDER","name":"工作","drivewsid":"work"},
					{"type":"APP_LIBRARY","name":"Obsidian","drivewsid":"app"},
					{"type":"APP_CONTAINER","name":"Pages","drivewsid":"pages"},
					{"type":"FOLDER","name":".hidden","drivewsid":"hidden"},
					{"type":"FILE","name":"文档","drivewsid":"file"}]}]`)
			case strings.Contains(string(b), "work"):
				fmt.Fprint(w, `[{"status":"OK","items":[{"type":"FOLDER","name":"资料","drivewsid":"docs"}]}]`)
			case strings.Contains(string(b), "docs"):
				fmt.Fprint(w, `[{"status":"OK","items":[{"type":"FILE","name":"说明","extension":"txt","drivewsid":"FILE::com.apple.CloudDocs::sample","size":5}]}]`)
			case strings.Contains(string(b), "pages"):
				fmt.Fprint(w, `[{"status":"OK","items":[]}]`)
			case strings.Contains(string(b), "app"):
				fmt.Fprint(w, `[{"status":"OK","items":[{"type":"FOLDER","name":"笔记","drivewsid":"vault"}]}]`)
			case strings.Contains(string(b), "vault"):
				fmt.Fprint(w, `[{"status":"OK","items":[{"type":"FOLDER","name":".obsidian","drivewsid":"cfg"},{"type":"FILE","name":"示例","extension":"md","drivewsid":"FILE::iCloud.md.obsidian::doc","etag":"b","size":0}]}]`)
			default:
				t.Error("unexpected directory")
				w.WriteHeader(400)
			}
		case "/ws/com.apple.CloudDocs/download/by_id":
			fmt.Fprintf(w, `{"data_token":{"url":%q}}`, srv.URL+"/text")
		case "/text":
			fmt.Fprint(w, "hello")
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
	root := dispatch(request{Op: "folders"})["items"].([]result)
	if len(root) != 3 || root[0]["name"] != "工作" || root[1]["name"] != "Obsidian" || root[2]["name"] != "Pages" {
		t.Fatal("root folders", root)
	}
	work := dispatch(request{Op: "folders", ID: root[0]["id"].(string)})["items"].([]result)
	if len(work) != 1 || work[0]["name"] != "资料" || work[0]["id"] != "docs" {
		t.Fatal("nested folder", work)
	}
	for _, id := range []string{"docs", "pages", "vault"} {
		if items := folders(ctx, id)["items"].([]result); len(items) != 0 {
			t.Fatal("expected no visible subfolders", id, items)
		}
	}
	docs := listing(ctx, "docs")["items"].([]result)
	if len(docs) != 1 || docs[0]["name"] != "说明.txt" || docs[0]["dir"] != false {
		t.Fatal("ordinary files", docs)
	}
	if download(ctx, request{ID: docs[0]["id"].(string), Size: docs[0]["size"].(int64)})["ok"] != true {
		t.Fatal("ordinary download")
	}
	if content, e := os.ReadFile(filepath.Join(cache, "incoming")); e != nil || string(content) != "hello" {
		t.Fatal("ordinary content")
	}
	v := folders(ctx, "app")["items"].([]result)
	if len(v) != 1 || v[0]["name"] != "笔记" || v[0]["id"] != "vault" {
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
