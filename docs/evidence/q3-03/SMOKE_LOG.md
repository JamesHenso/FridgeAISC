# FW-Q3-03 API smoke log

Date: 2026-12-04T04:12:25.303Z
Run id: xeq1upmu
API base: localhost:3000
Account: t***@gmail.com
Result: 34 PASS, 0 FAIL

| Step | Feature | Actor | Method | Path | Status | ReqId | Result | ms | Note |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| H1 | F00 | anon | GET | /health/live | 200 | smoke-xeq1upmu-3 | PASS | 4 |  |
| H2 | F00 | anon | GET | /health | 200 | smoke-xeq1upmu-4 | PASS | 2 | status=ok |
| H3 | F00 | anon | GET | /smoke-no-such-route | 404 | smoke-xeq1upmu-5 | PASS | 3 |  |
| A1 | F01 | anon | GET | /fridges | 401 | smoke-xeq1upmu-6 | PASS | 3 |  |
| A2 | F01 | anon | GET | /fridges | 401 | smoke-xeq1upmu-7 | PASS | 89 |  |
| A3 | F01 | smoke | GET | /fridges | 200 | smoke-xeq1upmu-8 | PASS | 204 |  |
| FS1 | F06 | smoke | GET | /fridges | 200 | smoke-xeq1upmu-9 | PASS | 208 | 2 fridge(s) |
| FS2 | F06 | smoke | GET | /settings | 200 | smoke-xeq1upmu-10 | PASS | 200 | lead_days=3, active=41fbeea0-0250-4c24-860e-09786df7ec53 |
| FS3 | F06 | smoke | PATCH | /settings | 200 | smoke-xeq1upmu-11 | PASS | 446 | value unchanged |
| FS4 | F06 | smoke | PATCH | /settings | 400 | smoke-xeq1upmu-13 | PASS | 88 |  |
| FS5 | F06 | smoke | GET | /fridges/833df039-dee8-408a-9a4b-00d3507faf18/invite-code | 200 | smoke-xeq1upmu-14 | PASS | 264 | invite_code null, is_expired=true |
| FS6 | F06 | smoke | GET | /fridges/not-a-uuid/invite-code | 400 | smoke-xeq1upmu-15 | PASS | 85 |  |
| I1 | F21 | smoke | GET | /ingredients?q=ca+chua | 200 | smoke-xeq1upmu-16 | PASS | 264 | 15 rows, matched "Cà chua" |
| I2 | F21 | smoke | GET | /ingredients?q=ca&limit=999 | 400 | smoke-xeq1upmu-17 | PASS | 89 |  |
| I3 | F21 | smoke | GET | /ingredients?q= | 200 | smoke-xeq1upmu-18 | PASS | 88 |  |
| P1 | F04 | smoke | GET | PostgREST /profiles?select=id,email,name,avatar_url | 200 | - | PASS | 106 | email match |
| P2 | F04 | smoke | GET | PostgREST /profiles?select=id | 200 | - | PASS | 98 | 1 row(s) |
| P3 | F04 | smoke | PATCH | PostgREST /profiles?id=eq.<uid> | 200 | - | PASS | 369 | round trip + restore |
| P4 | F04 | smoke | PATCH | PostgREST /profiles (email) | 403 | - | PASS | 98 | 403 code=42501 |
| P5 | F04 | smoke | PATCH | PostgREST /profiles?id=eq.<other> | 200 | - | PASS | 107 | 0 rows affected |
| D1 | F16 | smoke | GET | PostgREST /recipes?id=eq.00c96c89-cbe0-4c78-9e17-838eb97e013b&select=...,recipe_details(...) | 200 | - | PASS | 165 |  |
| D2 | F16 | smoke | GET | PostgREST /recipe_ingredients?recipe_id=eq.… | 200 | - | PASS | 110 | 12 lines, 7 numeric |
| D3 | F16 | smoke | POST | PostgREST /rpc/get_recipe_availability | 200 | - | PASS | 304 | 7 numeric lines doubled, fridge_status=OK |
| D4 | F16 | smoke | POST | PostgREST /rpc/get_recipe_availability | 400 | - | PASS | 110 | p_servings=0 -> 400 |
| D5 | F16 | smoke | POST | PostgREST /rpc/get_recipe_availability | 400 | - | PASS | 109 | random recipe -> 400 |
| R1 | F15 | smoke | GET | PostgREST /recipes?select=id&limit=1 | 206 | - | PASS | 91 |  |
| R2 | F15 | smoke | GET | PostgREST /recipes?select=category | 200 | - | PASS | 208 | 218 recipes, 12 categories |
| R3 | F15 | smoke | GET | PostgREST /recipes?search_text=ilike.*hap* | 200 | - | PASS | 387 | 10 row(s): Bí đỏ hấp hải sản, Cá bống mú hấp cay, Cá hấp mồng tơi |
| R4 | F16 | smoke | POST | PostgREST /rpc/get_recipe_availability | 200 | - | PASS | 278 | fridge_status=OK |
| R5 | F16 | smoke | POST | PostgREST /rpc/get_recipe_availability | 400 | - | PASS | 265 | non-member fridge -> 400 |
| S1 | F11-F15 | smoke | GET | /fridges/41fbeea0-0250-4c24-860e-09786df7ec53/scans?limit=5 | 200 | smoke-xeq1upmu-19 | PASS | 818 | 5 scan(s) |
| S2 | F11-F15 | smoke | GET | /fridges/41fbeea0-0250-4c24-860e-09786df7ec53/scans?limit=1000 | 400 | smoke-xeq1upmu-20 | PASS | 107 |  |
| S3 | F11-F15 | smoke | GET | /scans/c8e7ac0b-3ab6-41fa-8f13-47b195cf11d2 | 404 | smoke-xeq1upmu-21 | PASS | 180 |  |
| S4 | F11-F15 | smoke | POST | /fridges/41fbeea0-0250-4c24-860e-09786df7ec53/scans | 400 | smoke-xeq1upmu-22 | PASS | 108 |  |
