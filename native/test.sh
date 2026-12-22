#!/usr/bin/env bash
# Host-side tests compile the Go bridge without its Android-specific JNI shim.
set -eu
p=$(cd "$(dirname "$0")" && pwd)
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
mkdir -p yun
cp "$p/main.go" "$p/integration_test.go" yun/
CC=clang CGO_ENABLED=1 go test -mod=readonly -v ./yun
