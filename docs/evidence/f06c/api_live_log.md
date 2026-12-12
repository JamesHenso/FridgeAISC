# F06-C live API log

Date: 2026-11-30T07:15:11.372Z
Accounts: owner / member (emails masked). Temp fridge id is allowed in this log.

| Step | Actor | Method | Path | Status | ReqId | Result |
| --- | --- | --- | --- | --- | --- | --- |
| S1 | owner | GET | /settings | 200 | 9d53bb65 | snapshot active |
| S1 | member | GET | /settings | 200 | b4934fdf | snapshot active |
| S2 | owner | POST | /fridges | 201 | 8e5b5dce | create "F06-C live 20261130-071501" |
| S2 | owner | POST | /fridges | 409 | 3ade9224 | repeat same key -> 409 (service dedupe precedes RPC cache) |
| S2 | owner | RPC | PostgREST create_fridge (1st) | 200 | - | id=483ba7b4-9bcc-4e04-be99-2bf1ecaf2c20 |
| S2 | owner | RPC | PostgREST create_fridge (repeat) | 200 | - | same key -> cached fridge_id |
| S3 | owner | POST | /fridges | 409 | 8eec7179 | duplicate name diff case -> 409 |
| S3 | owner | POST | /fridges | 400 | e477d0b3 | blank name -> 400 |
| S3 | owner | POST | /fridges | 400 | 25a531d4 | missing Idempotency-Key -> 400 |
| S4 | owner | PATCH | /fridges/:id | 200 | 87c1fe98 | rename -> "F06-C live renamed 904414" |
| S5 | owner | PATCH | /settings | 200 | 774e4b8f | set active=temp |
| S5 | owner | GET | /settings | 200 | c4fac347 | re-read active |
| S5 | owner | GET | PostgREST /user_settings | 200 | - | direct read |
| S6 | member | PATCH | /settings | 403 | 77a3d866 | not-member -> 403 |
| S6 | member | PATCH | PostgREST /user_settings | 403 | - | RLS blocks direct write |
| S7 | owner | PATCH | /fridges/not-a-uuid | 400 | 504c0319 | invalid uuid -> 400 |
| S7 | owner | PATCH | /fridges/:random | 404 | 362f3c6c | unknown uuid -> 404 |
| S8 | member | GET | /fridges/:id/invite-code | 404 | 671dfd0b | before join -> 404 |
| S8 | member | POST | /fridges/:id/invite-code | 404 | 26dd9008 | before join -> 404 |
| S8 | owner | POST | /fridges/:id/invite-code | 200 | 6ea3d823 | rotate -> 200 + code |
| S8 | owner | GET | /fridges/:id/invite-code | 200 | 62113739 | get -> same code, not expired |
| S8 | member | POST | /fridges/join | 200 | 167ea0ca | join with messy code -> JOINED |
| S8 | member | GET | /fridges/:id/invite-code | 403 | e161efd2 | after join -> 403 |
| S8 | member | POST | /fridges/:id/invite-code | 403 | d8c2303b | after join -> 403 |
| S8 | member | POST | /fridges/join | 200 | e0431520 | repeat -> ALREADY_MEMBER |
| S8 | member | GET | /fridges | 200 | 9e5e89d8 | no dup ids, member role != OWNER |
| S8 | member | POST | /fridges/join | 400 | 16ddfa71 | wrong code -> 400 |
| S9 | member | PATCH | /fridges/:id | 403 | f87d7d77 | member rename -> 403 (service role check) |
| S9 | member | PATCH | PostgREST /fridges | 200 | - | RLS blocks direct rename |
| S10 | member | PATCH | /settings | 200 | cff9a9e7 | member set active=temp |
| S11 | anon | GET | /fridges | 401 | c2c03221 | no token -> 401 |
| S11 | anon | GET | /fridges | 401 | 23332fcc | bad token -> 401 |
| CLEANUP | member | PATCH | /settings | 200 | fa20cd26 | restore original active |
| CLEANUP | owner | PATCH | /settings | 200 | 73ca6717 | restore original active |
| CLEANUP | owner | DELETE | PostgREST /fridges?id=eq.575ee97d... | 204 | - | temp fridge deleted |
| CLEANUP | owner | DELETE | PostgREST /fridges?id=eq.483ba7b4... | 204 | - | temp fridge deleted |
| CLEANUP | owner | GET | /fridges | 200 | b654c46c | temp fridges gone |
