#!/usr/bin/env bash
set -eu
p=$(cd "$(dirname "$0")" && pwd)
: "${CC:?Set CC to aarch64-linux-android26-clang in Android NDK 28.2}"
: "${OUT:?Set OUT to an absolute output directory}"
mkdir -p "$OUT/lib/arm64-v8a"
tmp=$(mktemp -d)
trap 'chmod -R u+w "$tmp"; rm -r "$tmp"' EXIT
cd "$tmp"
go mod download -json github.com/rclone/rclone@v1.76.1-0.20261218120434-d4681adba8e7 > module.json
python3 - <<'PY'
from pathlib import Path
import json,shutil
data=json.loads(Path('module.json').read_text())
if data.get('Sum')!='h1:q1HEcfqoKN2mdTx5or/VKbBdV2TGGzi5ZEeXUwK2OZE=': raise SystemExit('Check source module')
shutil.copytree(data['Dir'],'rclone')
PY
cd rclone
chmod -R u+w .
python3 "$p/prepare.py"
gofmt -w backend/iclouddrive/api/{client,drive,session}.go
mkdir yun; cp "$p/main.go" "$p/bridge.c" yun/
GOOS=android GOARCH=arm64 CGO_ENABLED=1 go build -mod=readonly -buildvcs=false -trimpath -buildmode=c-shared -ldflags='-s -w -buildid= -extldflags=-Wl,-z,max-page-size=16384' -o "$OUT/lib/arm64-v8a/libyun.so" ./yun
