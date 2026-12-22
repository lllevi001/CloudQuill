"""Apply the limited compatibility changes to a fresh copy of the pinned upstream source."""
from pathlib import Path
p = Path('backend/iclouddrive/api/client.go')
s = p.read_text()
def change(a,b):
    global s
    if s.count(a)!=1: raise SystemExit('Unexpected upstream version')
    s=s.replace(a,b)
# Keep GCBD cloud and setup URLs, use the standard Apple account login endpoint.
change('"https://idmsa.apple.com.cn/appleauth/auth"', 'authEndpoint')
# A background job may reuse the session, but must never attempt sign-in on its own.
change('fs.Debugf(nil, "iclouddrive: authenticating")',
       'if c.password == "" { return errors.New("interactive login required") }')
p.write_text(s)
# Session validation can fail because the network is unavailable. Only expire on auth failures.
s = p.read_text()
change('c.saveCachedWebservices()\n\t\t\treturn nil\n\t\t}\n\t\tc.Session.Cookies = nil',
       'c.saveCachedWebservices()\n\t\t\treturn nil\n\t\t} else if c.password == "" {return err}\n\t\tc.Session.Cookies = nil')
p.write_text(s)
p=Path('backend/iclouddrive/api/session.go')
s=p.read_text()
change('_, err := s.Request(ctx, opts, nil, &s.AccountInfo)\n\tif err != nil {\n\t\treturn fmt.Errorf("validateSession failed: %w", err)',
       'resp, err := s.Request(ctx, opts, nil, &s.AccountInfo)\n\tif err != nil {\n\t\tif resp != nil && (resp.StatusCode==401 || resp.StatusCode==403 || resp.StatusCode==421) {return errors.New("expired")}\n\t\treturn fmt.Errorf("validateSession failed: %w", err)')
p.write_text(s)
p=Path('backend/iclouddrive/api/drive.go')
s=p.read_text()
change('var url string\n\tif filer.DataToken != nil {',
       'if filer == nil || (filer.DataToken == nil && filer.PackageToken == nil){return "",resp,fmt.Errorf("incomplete download URL")}\n\tvar url string\n\tif filer.DataToken != nil {')
p.write_text(s)
change('"context"', '"context"\n\t"fmt"')
p.write_text(s)
