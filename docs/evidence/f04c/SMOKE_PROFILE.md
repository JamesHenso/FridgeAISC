# FW-Q3-03 API smoke log

Date: 2026-12-03T08:00:12.864Z
Run id: wtknirzy
API base: localhost:3000
Account: t***@gmail.com
Result: 5 PASS, 0 FAIL

| Step | Feature | Actor | Method | Path | Status | ReqId | Result | ms | Note |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| P1 | F04 | smoke | GET | PostgREST /profiles?select=id,email,name,avatar_url | 200 | - | PASS | 204 | email match |
| P2 | F04 | smoke | GET | PostgREST /profiles?select=id | 200 | - | PASS | 167 | 1 row(s) |
| P3 | F04 | smoke | PATCH | PostgREST /profiles?id=eq.<uid> | 200 | - | PASS | 901 | round trip + restore |
| P4 | F04 | smoke | PATCH | PostgREST /profiles (email) | 403 | - | PASS | 177 | 403 code=42501 |
| P5 | F04 | smoke | PATCH | PostgREST /profiles?id=eq.<other> | 200 | - | PASS | 144 | 0 rows affected |
