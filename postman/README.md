# SAMI ChatPay — bộ Postman local

Để debug riêng nạp điện thoại, import
[SAMI-Mobile-Topup.postman_collection.json](SAMI-Mobile-Topup.postman_collection.json)
và [SAMI-Local.postman_environment.json](SAMI-Local.postman_environment.json).
Collection riêng có **28 request**, dùng chung nguồn sinh với collection tổng;
chạy lần lượt folder **05 → 06 → 07**, hoặc chọn một folder và chạy từ bước mở phiên.

Để gọi riêng Account, Beneficiary, Bank Directory và Name Inquiry, import thêm
[SAMI-Banking-Mock.postman_collection.json](SAMI-Banking-Mock.postman_collection.json)
và chạy 01 → 09. Khởi động bằng `scripts/start-banking-demo.ps1`; xem
[hướng dẫn banking mock](../docs/banking-mock.md).

Luồng ảnh: QR-only, QR kèm text và ảnh thường đều gọi AI. Chat kiểm chứng QR và
ứng viên trước khi dựng phiếu; QR đã xác minh vẫn fallback được sau khi AI lỗi.
Collection dùng contract `/messages` duy nhất, không dùng `/messages/v2`.

## Import và gọi thử

1. Trong Postman chọn **Import**, chọn cả `SAMI-ChatPay.postman_collection.json` và `SAMI-Local.postman_environment.json`.
2. Chọn environment **SAMI Local**. Giữ `samiBaseUrl = http://127.0.0.1:8080` (không thêm `/sami/v1` hoặc dấu `/` cuối), `samiToken = demo-alice`.
3. Mở collection **SAMI ChatPay - Local demo (ordered)**, mở folder **01**, rồi bấm **Send** lần lượt từ request **01 → 10**.
4. Muốn chạy tự động: chọn **Run collection**, chọn các folder cần chạy, **1 iteration**, không cần data file. Đợi mỗi response xong trước khi gọi request kế tiếp.
5. Mỗi folder tự mở phiên riêng và đóng phiên ở request cuối. Muốn chạy lại, bắt đầu từ request mở phiên của folder đó; không gửi thêm tin vào phiên đã đóng.

Các request có tab **Scripts / Post-response** để kiểm status, phase và dữ liệu. Với bản Postman cũ, phần này có tên **Tests**. Xem kết quả trong **Test Results**.

## Ngữ cảnh tự động

- Request mở phiên tạo `samiRunId` mới và lưu `samiChatId` vào **collection variables**.
- Response xử lý tin lấy phiếu từ `assistant_message.blocks` để lưu `samiDraftId` và `samiDraftVersion` mới nhất; marker hiện hành ở `assistant_message.active_draft`. Body ACTION tự lấy các biến này; `version` là số JSON.
- Response lựa chọn lưu `samiOptionRef` đầu tiên. Đây là tham chiếu của phiếu, không phải ID từ danh mục người hưởng.
- Trang lịch sử đầu lưu `samiCursor`; request kế tiếp gửi cursor đó để đọc tin cũ hơn.
- Retry dùng cùng `samiRunId`, cùng `client_msg_id` và cùng payload của request gốc; không tự sinh UUID mới cho retry.
- **Không tự tạo** các biến `samiChatId`, `samiDraftId`, `samiDraftVersion`, `samiOptionRef`, `samiCursor`, `samiRunId` ở environment/global hoặc data file. Biến trùng tên ở scope ưu tiên cao hơn có thể che collection variables.
- Chạy thủ công theo từng folder, không chạy song song trên cùng collection variables. Nếu dừng giữa chừng, dùng request đóng phiên của folder hiện tại trước khi mở phiên khác.

## Thứ tự folder 01 — luồng chính

| Bước | Request / ngữ cảnh | Kết quả mong đợi |
| --- | --- | --- |
| 01 | GET danh mục ngân hàng/người hưởng | 200, dataset SacomPay |
| 02 | POST mở phiên | 201; tự lưu chatId |
| 03 | “Chuyển mẹ tiền chợ” | NEED_INFO; NGUYEN THI MAI; thiếu tiền |
| 04 | “500k” trong cùng phiên | ENOUGH_INFO; cùng phiếu; 500000 VND |
| 05 | Retry nguyên request 04 | Response giống request 04, không thêm lượt |
| 06 | EDIT_DRAFT số tiền 600000 | Cùng phiếu; version tăng |
| 07 | EDIT_DRAFT TCB / 19036789012345 | Lookup VU THI LAN; giữ 600000 VND |
| 08 | GET lịch sử limit=2 | Hai tin mới nhất; tự lưu cursor |
| 09 | GET lịch sử trước cursor | Hai tin cũ hơn, không trùng trang trước |
| 10 | DELETE đóng phiên | 204 |

## Thứ tự folder 02 — trùng người nhận

| Bước | Ngữ cảnh | Kết quả mong đợi |
| --- | --- | --- |
| 01 | Mở phiên riêng | 201 |
| 02 | “Chuyển Anh Nam 500k” | NEED_SELECTION; hai lựa chọn |
| 03 | SELECT_OPTION đầu tiên | ENOUGH_INFO; LE VAN NAM |
| 04 | Đóng phiên | 204 |

## Thứ tự folder 03 — VietQR và sửa sai bằng chat

Ảnh PNG fixture thật đã nhúng base64 trong collection variables, không cần chọn file trên máy. API IMAGE dùng JSON/base64.

| Bước | Ngữ cảnh | Kết quả mong đợi |
| --- | --- | --- |
| 01 | Mở phiên riêng | 201 |
| 02 | Gửi VietQR chưa có tiền | NEED_INFO; thiếu số tiền |
| 03 | Bổ sung “500k” | ENOUGH_INFO; 500000 VND |
| 04 | Gửi VietQR có sẵn tiền | ENOUGH_INFO; NGUYEN VAN CUONG; 500000 VND |
| 05 | “Sai số tiền 500k” | NEED_INFO; xóa số tiền bị phủ định |
| 06 | “Sửa số tiền thành 600k” | ENOUGH_INFO; 600000 VND |
| 07 | Đóng phiên | 204 |

## Thứ tự folder 04 — lỗi dự kiến

Các HTTP 409/404/400 trong folder này là **kết quả kiểm thử mong đợi**, không phải lỗi cần sửa request để chạy tiếp. Test phải PASS.

| Bước | Ngữ cảnh | Kết quả mong đợi |
| --- | --- | --- |
| 01 | Mở phiên riêng | 201 |
| 02 | “Chuyển mẹ 500k tiền chợ” | ENOUGH_INFO |
| 03 | Dùng lại ID bước 02 nhưng đổi thành 600k | 409 / IDEMPOTENCY_CONFLICT |
| 04 | demo-bob đọc lịch sử phiên demo-alice | 404 |
| 05 | Sửa phiếu bằng version 999999 | 409 |
| 06 | Đọc lịch sử với cursor sai | 400 / INVALID_CURSOR |
| 07 | Đóng phiên | 204 |

## Khởi động và phạm vi

Từ thư mục gốc repo:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/start-local.ps1
```

Collection dùng **Chat Java local + Azure AI + fixture SacomPay**, bao phủ cả 5 operation của Chat OpenAPI. Không dùng `-FixtureDataset legacy` cho các kỳ vọng dữ liệu trong collection này. Không dùng bộ này cho Chat Azure vì wire contract/xác thực khác. Token trong environment là token demo giả.

Demo kết thúc ở phiếu để kiểm tra; không có request thực thi chuyển tiền/MFA. Collection không chứa khóa AI nội bộ và không gọi trực tiếp AI `/answer` hay `/summarize`.

Sinh lại JSON sau khi sửa nguồn:

```powershell
node scripts/generate-postman.mjs
```

Kiểm chứng ngày 24/11/2026 bằng Newman6.2.1 với Chat local gọi **Azure AI**: **45 requests, 175 assertions, 0 failure**. Collection kiểm chuyển tiền, nạp điện thoại, hạn mức, retry, lịch sử và VietQR. Banking collection: **9 requests, 17 assertions, 0 failure**. Xem [kiểm chứng](../docs/verification.md), [hướng dẫn tích hợp](../docs/chat-service-integration.md) và [OpenAPI](../contracts/chat-service.openapi.json).

## Folder 05–07: nạp điện thoại

Collection tổng có **56 request trong 7 folder**. Folder 05 chạy từ mở phiên → nhập SĐT → 50k → retry → sửa amount/nguồn/SĐT → 70k không hỗ trợ → lịch sử → đổi sang chuyển tiền → chặn action phiếu cũ → nạp đủ một lượt → hủy → đóng. Folder 06 dùng demo-bob để kiểm hạn mức ngày còn 20k.

Folder 07 bổ sung các ca debug:

| Bước | Request / ngữ cảnh | Kết quả mong đợi |
| --- | --- | --- |
| 01 | Mở phiên | 201 |
| 02 | “Nạp điện thoại 50k” | NEED_INFO; giữ 50000, thiếu SĐT |
| 03 | “0981234567” | ENOUGH_INFO; cùng phiếu |
| 04 | EDIT_DRAFT SĐT `123` | 400 / INVALID_REQUEST |
| 05 | EDIT_DRAFT ngân hàng trên phiếu nạp | 400 / INVALID_REQUEST |
| 06 | EDIT_DRAFT mệnh giá 100000 | ENOUGH_INFO; version tăng |
| 07 | Retry nguyên action bước 06 | Response và version giữ nguyên |
| 08 | Cùng ID bước 06 nhưng tiền 200000 | 409 / IDEMPOTENCY_CONFLICT |
| 09 | Action mới dùng version 1 | 409 / STALE_OPTION |
| 10 | GET lịch sử limit=2 | Phiếu vẫn 100000; ca âm/retry không thêm tin |
| 11 | Đóng phiên | 204 |

## Debug BE bằng IntelliJ

Giữ frontend `5173` và banking mock `8092` chạy; tắt Java cổng `8080` trước khi Debug.
Chạy main class `vn.sacompay.chat.ChatApplication`, JDK 21, working directory là
thư mục gốc repo. **Để trống Active profiles và Program arguments**; ứng dụng mặc
định dùng `local`. Xóa giá trị `--spring.profiles.active=local` đã nhập sai trong
Active profiles. `application-local.yml` tự đọc key trong `.local/ai-remote.env`.
Các biến sau chỉ cần khi muốn override cấu hình mặc định:

| Biến | Giá trị |
| --- | --- |
| `AI_INTERNAL_KEY` | Chỉ cần nếu không có key trong `.local/ai-remote.env`; không commit |
| `BANKING_BASE_URL` | `http://127.0.0.1:8092` |
| `LOCAL_DB_URL` | `jdbc:h2:file:E:/IT-project/sami/.local/chat;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_ON_EXIT=FALSE` |

Spring tự đọc `.local/ai-remote.env` khi dùng profile local, kể cả chạy main trực
tiếp. File này được ignore; không đưa key vào YAML có commit. Provider mặc định
Azure nằm trong YAML. Khi BE lên, Postman dùng `samiBaseUrl` cổng `8080` và
token demo trong environment như thường lệ. Breakpoint hữu ích: `ChatController.send`,
`ChatService.send`, `AiClient.understand`, `MobileTopupProcessor.process`,
`ChatRepository.start` và `finish`. Nếu dừng lâu tại breakpoint sau bước start,
deadline lượt vẫn chạy; có thể tăng `TURN_TIMEOUT_MS` trong Run Configuration khi debug.

Biến local dùng tiền tố `sami` để không bị `chatId` hoặc `baseUrl` của environment remote ghi đè. Khi import bản mới, chọn **SAMI Local** mới, bắt đầu từ mở phiên; không tái dùng ID phiên đã đóng.
