# FW-Q3-03 API smoke log

Date: 2026-12-04T04:11:46.249Z
Run id: t4qh8lps
API base: localhost:3000
Account: t***@gmail.com
Result: 5 PASS, 0 FAIL

| Step | Feature | Actor | Method | Path | Status | ReqId | Result | ms | Note |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| D1 | F16 | smoke | GET | PostgREST /recipes?id=eq.00c96c89-cbe0-4c78-9e17-838eb97e013b&select=...,recipe_details(...) | 200 | - | PASS | 118 |  |
| D2 | F16 | smoke | GET | PostgREST /recipe_ingredients?recipe_id=eq.… | 200 | - | PASS | 100 | 12 lines, 7 numeric |
| D3 | F16 | smoke | POST | PostgREST /rpc/get_recipe_availability | 200 | - | PASS | 647 | 7 numeric lines doubled, fridge_status=OK |
| D4 | F16 | smoke | POST | PostgREST /rpc/get_recipe_availability | 400 | - | PASS | 91 | p_servings=0 -> 400 |
| D5 | F16 | smoke | POST | PostgREST /rpc/get_recipe_availability | 400 | - | PASS | 183 | random recipe -> 400 |
