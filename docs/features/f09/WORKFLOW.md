# FW-F09-A — Thiết kế chia sẻ tủ lạnh

FW-W3 · Võ Ngọc Cường (24120275) · Trạng thái thiết kế: **READY FOR REVIEW**.

## Phạm vi và nền tảng

Đặc tả task giao gọi F09 là chia sẻ tủ. Tài liệu F23 lại gọi F09 là nhập thủ công. Thiết kế này theo task giao, không đổi mã tính năng trong tài liệu cũ. Cần đối chiếu proposal chính thức và danh mục sprint khi duyệt. Không có bản proposal riêng trong cây mã đã kiểm tra.

F06-B/C/D đã có tạo, đổi tên, chọn tủ, join và lấy/đổi/chia sẻ mã. F01/F02/F04 cung cấp Supabase Auth, tạo profile/settings và logout. F05 đọc kho dưới RLS, còn F23 đọc chi tiết/lịch sử và dùng RPC để chỉnh sửa hoặc bỏ đi. Android dùng Compose, Hilt, Retrofit và Supabase Auth/PostgREST. Express xác thực JWT rồi chuyển JWT của chính user sang Supabase. PostgreSQL giữ dữ liệu, membership và các giao dịch. Chưa thấy plugin Android Realtime, kênh, trigger Broadcast hay publication cho F09 trong repo. Các REST path quản lý thành viên trong OpenAPI là thiết kế tham chiếu. `get_fridge_members` đã được repository chi tiết thực phẩm sử dụng để đọc tên người thực hiện. Xem [hợp đồng F06](../../plans/FW-F06-A-fridge-management-contract.md) và [đối chiếu API F09](API.md).

Trong tài liệu này, **Member** là nhãn nghiệp vụ, gồm `EDITOR` và `VIEWER`. Join qua mã hiện gán `EDITOR`. Không thêm role `MEMBER` vào DB. Gán quyền chỉ đọc khi join, quản lý thành viên đầy đủ, chuyển chủ và xóa tủ từ giao diện cần quyết định riêng của reviewer.

## Luồng nghiệp vụ

Mọi luồng đọc/ghi tủ yêu cầu phiên hợp lệ và UUID đúng dạng khi có ID trong request. Các quyền cụ thể nằm trong [ma trận](DATA_SECURITY.md#ma-trận-quyền-hiện-có-và-ui-đề-xuất). **Hiện có** nghĩa là tìm thấy cơ chế trong repo. **Đề xuất** nghĩa là cần triển khai và kiểm thử ở F09-B/C.

| ID · Actor · Điều kiện · Trigger | Luồng chuẩn và tương tác | Kiểm tra quyền, nhánh thay thế và lỗi | Trạng thái UI · Hậu điều kiện |
|---|---|---|---|
| WF-F09-01 · User đã xác thực · Bấm Tạo tủ | Chuẩn hóa tên 1–100, gửi `POST /fridges` với key ổn định. RPC cấp UUID và insert tủ + OWNER cùng transaction. Android chọn tủ qua settings. | Không nhận owner từ body. Tên trùng trả 409. Timeout giữ key và tải lại trước khi kết luận, vì Express hiện có thể trả 409 khi replay. PATCH chọn tủ lỗi không hủy tủ đã tạo. | Creating → Content hoặc inline error. Tủ và OWNER cùng tồn tại. Chỉ xác nhận chọn khi settings đồng bộ. |
| WF-F09-02 · OWNER của tủ đã chọn · Tạo/đổi mã | GET xem mã hiện tại. POST rotate với TTL nguyên 1–30, mặc định 7. RPC sinh 8 ký tự CSPRNG, lưu mã mới và hạn. | Outsider 404 ở REST, member 403. Va chạm unique thử tối đa 5 lần. POST rotate không idempotent, lỗi không rõ kết quả thì GET lại trước khi bấm mới. | Generating → Ready/Missing/Error. Mã mới thay mã cũ. |
| WF-F09-03 · OWNER · Có mã chưa hết hạn · Bấm Sao chép/Chia sẻ | Dùng clipboard hoặc Android share chooser hiện có. Không gửi thêm yêu cầu ghi. | Kiểm tra vai trò và hạn trên UI, quyết định join vẫn ở RPC. Hủy chooser không đổi DB. Đóng sheet, đổi phiên hoặc mất quyền thì bỏ mã trong state. | Ready, thông báo đã sao chép nếu thành công. Không log mã, không tự gửi tới người nhận. |
| WF-F09-04 · User đã xác thực · Nhập mã hợp lệ | Chuẩn hóa, POST join. RPC lấy `auth.uid()`, khóa lần thử và dòng tủ, kiểm mã/hạn, insert EDITOR. Android refresh list và thử PATCH active. F09-B chỉ bật realtime sau snapshot được cấp quyền. | Không tin user_id/role từ client. PK chống trùng. Nếu PATCH lỗi, membership vẫn đã lưu. | Joining → Joined/Partial. Tủ xuất hiện trong danh sách, chỉ đánh dấu active sau xác nhận. |
| WF-F09-05 · User có phiên · Mở màn hoặc thực hiện thao tác | Dùng vai trò từ membership của chính caller. REST/RPC/RLS kiểm lại mỗi thao tác. | Role lạ đọc an toàn, không cấp khả năng ghi. Nếu quyền thay đổi giữa lúc mở screen và mutation thì xóa state nhạy cảm và tải lại. | Chưa tải quyền thì không mở thao tác ghi. Role được làm mới hoặc chuyển AccessRevoked. |
| WF-F09-06 · Thành viên · Mở danh sách thành viên | Đề xuất đưa `get_fridge_members` hiện có vào repository màn tủ. Validate UUID, RPC trả hồ sơ tối thiểu. | RPC kiểm membership và chặn người ngoài, không trả email. Rỗng bất thường sau thu hồi quyền thì xác minh membership lại. | Loading/Content/Error có Retry. Dữ liệu thuộc một tủ được phép. |
| WF-F09-07 · OWNER/EDITOR ghi kho, thành viên xem · Commit thêm/sửa/bỏ | Dùng RPC kho hiện có. Đề xuất Broadcast tín hiệu tới người nhận được phép. Client tải lại `foods` với JWT/RLS. | VIEWER chỉ đọc. Không stream row hoặc hard DELETE. Bỏ thực phẩm là `DISCARD`. Trùng/mất event thì coalesce hoặc resync. | Connected hoặc dữ liệu cần làm mới. Snapshot đúng tủ sau resync. |
| WF-F09-08 · User · Nhập mã không khớp hoặc sai định dạng | Android và Zod chuẩn hóa; hiện kiểm chiều dài 6–16. Với mã đạt kiểm đầu vào, RPC trả trạng thái chung nếu không khớp. | Không trả thông tin tủ. Lỗi đầu vào không có DB write ở REST. RPC đếm lần sai đủ điều kiện; 429 sau ngưỡng. | Lỗi inline, giữ form; không có membership mới. |
| WF-F09-09 · User · Gửi mã hết hạn hoặc đã bị thay | RPC kiểm hạn tại server và so mã hiện tại. Thay mã là hình thức thu hồi đang có. | Khóa dòng tủ cho join/rotate; kiểm chứng thứ tự tranh chấp và hết hạn trong lúc chờ khóa. Trả cùng lỗi với mã sai. Không có revoke độc lập. | Lỗi inline, yêu cầu mã mới. Không đổi quyền. |
| WF-F09-10 · Thành viên · Gửi lại mã còn hiệu lực | RPC trả `ALREADY_MEMBER` và role thật. Android có thể thực hiện PATCH active như luồng join. | Không insert lại hay đổi role, kể cả hai request đồng thời. Nếu mã đã đổi/hết hạn, lỗi chung và tải list để hòa giải. | Thông báo đã là thành viên. Một dòng membership. |
| WF-F09-11 · Người ngoài · Đọc/ghi/chọn tủ ngoài scope | RLS lọc list/read, RPC checks và REST kiểm settings. | Không dựa vào ID có thể đoán. Rename/invite ở REST trả 404; PATCH settings 403; đọc Data API có thể 200 + [] mà không tiết lộ tủ. | Permission denied, xóa dữ liệu cũ của tủ và không đăng ký scope tủ. |
| WF-F09-12 · Thành viên · Chọn tủ khác | PATCH settings bằng UUID trong danh sách, sau xác nhận tải snapshot. Tại F09-B invalidate workspace cũ ngay, tăng generation và đăng ký scope mới. | Chọn lại tủ hiện tại no-op. Khi 403 xác minh lại membership. Timeout đối chiếu GET settings trước khi đổi UI. | Switching → Content. Nếu không còn tủ hợp lệ thì Empty; phản hồi cũ bị bỏ qua. |
| WF-F09-13 · User · Logout, relogin hoặc refresh JWT thất bại | Auth graph hiện key theo session. Đề xuất hủy jobs/kênh và xóa cache/sheet cùng generation. Đăng nhập lại lấy list/settings mới. | 401 không phải empty. Không giữ mã mời/tồn kho trong saved state dùng chung. Nếu JWT refresh được, cập nhật Realtime rồi snapshot lại. | SessionExpired → đăng nhập hoặc Loading → Content/Empty. Không hiện dữ liệu tài khoản trước. |
| WF-F09-14 · Thành viên · Mạng rớt hoặc kênh lỗi | Đề xuất reconnect với backoff+jitter, kiểm Auth/membership, subscribe rồi lấy snapshot và resync khi có invalidation xen vào. | UI báo mất mạng, không replay mutation mù. Khi chưa xác minh vai trò thì khóa thao tác cần quyền. | Disconnected → Reconnecting → Connected/Revoked. Không suy diễn đã nhận đủ event. |

### Quản lý bổ sung chờ chốt phạm vi

- **Kick/rời tủ**: RPC `remove_or_leave_fridge` hiện kiểm OWNER hoặc chính mình, cập nhật settings của người rời và trigger chặn bỏ OWNER cuối. F09-B chỉ mở UI sau khi duyệt. Xác nhận mục tiêu UUID trong tủ, nạp lại roster, gửi tín hiệu xóa cache cho người rời, chọn fallback hoặc Empty. Timeout GET lại membership. Quyền viewer không được kick người khác.
- **Đổi role/chuyển chủ**: RPC role hiện cho OWNER gán ba vai trò và có thể có nhiều OWNER. Chuyển chủ đơn nhất chưa có giao dịch chuyên biệt. Nếu chốt, khóa tủ, nâng người nhận trước khi hạ người cũ, đồng bộ `owner_id` trong cùng transaction. Không ghép hai lệnh từ Android. Cancel/401/403 giữ nguyên dữ liệu đã xác nhận.
- **Xóa tủ**: Data API hiện có grant DELETE cho OWNER theo RLS. REST route/OpenAPI không đồng nghĩa có handler. Chờ quyết định đối với lịch sử kho, receipts, thông báo cho thành viên và xác nhận phá hủy trước khi đưa thao tác vào UI.
- **Thu hồi mã**: dùng rotate hiện có để thay mã. Revoke mà không cấp mã mới cần quyết định nghiệp vụ trước khi thêm mutation, cùng khóa với join và không trả lý do chi tiết cho người ngoài.

```mermaid
sequenceDiagram
  participant O as Android chủ tủ
  participant U as Android người nhận
  participant E as Express
  participant D as Supabase
  O->>E: Tạo tủ, JWT và key
  E->>D: create_fridge
  D-->>E: Tủ + OWNER cùng giao dịch
  O->>E: Yêu cầu tạo hoặc đổi mã
  E->>D: rotate_fridge_invite_code
  O-->>U: Chia sẻ mã qua hệ điều hành
  U->>E: POST fridges/join, JWT và mã
  E->>D: join_fridge_by_invite_code
  alt Mã hợp lệ
    D-->>E: JOINED hoặc ALREADY_MEMBER
    E-->>U: Fridge và role
    U->>E: Đọc list và cập nhật active
    U->>D: Đọc kho với JWT và RLS
  else Mã sai, hết hạn hoặc đã đổi
    D-->>E: INVALID_OR_EXPIRED
    E-->>U: Lỗi chung, không có dữ liệu tủ
  end
```

## Android và trạng thái UI

Tái dùng `FridgeManagementDestination`, sheet Create/Join/Details và tab Inventory của graph hiện có. Truyền UUID nội bộ cho chi tiết khi cần, không truyền mã mời, hồ sơ hay role tin cậy trong route. `FridgeManagementViewModel` quản lý form/effects, use cases điều phối list/settings, `FridgeRepository` qua `FridgeApiService`, `InventoryRepository` đọc Supabase. `RepositoryModule` và `NetworkModule` tiếp tục cung cấp Hilt. F09-B đề xuất thêm adapter membership và coordinator Realtime theo phiên, không refactor root graph.

| State | Hành vi |
|---|---|
| Initial / Loading | Skeleton khi chưa có snapshot; header không mở thao tác theo role cũ. |
| Content / Empty | Empty chỉ sau lần đọc thành công và danh sách hợp lệ rỗng. Tạo và nhập mã vẫn khả dụng. |
| Refreshing / Switching | Độc lập với create/join/invite. Xóa nội dung workspace cũ khi đổi scope, reconcile server nếu timeout. |
| Error / Retry | Giữ draft có liên quan, nút Thử lại chỉ gọi thao tác cần thiết. Refresh lỗi không thành Empty. |
| Creating / Generating / Joining | Khóa nút của đúng mutation. Điều chỉnh `isBusy` đang gộp cờ nếu cản thao tác độc lập. |
| Invalid/Expired / Already member | Lỗi chung inline “Mã mời không hợp lệ hoặc đã hết hạn”. `ALREADY_MEMBER` là thành công, thông báo nhẹ vị trí sheet hiện tại. |
| Permission denied / Membership revoked | Dừng thao tác và subscription tủ, xóa cache. Chọn tủ khác hợp lệ hoặc Empty. |
| Connected / Disconnected / Reconnecting | Chỉ báo đồng bộ độc lập; snapshot qua RLS quyết định nội dung. Khôi phục kết nối phải resync. |
| Session expired | Xóa state nhạy cảm, đóng sheet/navigate auth. Không dùng Snackbar từ ViewModel của phiên cũ. |

F09-B gắn mỗi coroutine với `sessionGeneration` và `workspaceGeneration`. Hủy load cũ khi đổi tủ/logout, giữ guard sau mọi await vì cancel không đảm bảo callback cũ không tới. Dùng string resources và `SharedFlow` cho effect một lần đúng màn hình; không lưu dữ liệu tủ ngoài bộ nhớ cho tới khi policy offline được duyệt.

## Handoff

Xem [quyết định và checklist triển khai](CHECKLIST.md), [thiết kế bảo mật](DATA_SECURITY.md), [Realtime](REALTIME.md), [ma trận kiểm thử](TEST_CASES.md).
