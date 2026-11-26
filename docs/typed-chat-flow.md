# Luồng chat tối giản

Phạm vi chốt ngày 26/11/2026: chuyển tiền và nạp điện thoại đến phiếu kiểm tra;
text/ảnh, bổ sung thông tin, sửa qua form, lịch sử và retry cơ bản.

## Đọc source theo thứ tự

1. `api/dto/InboundMessageDeserializer` kiểm kiểu request và tính hash payload
   gốc. `MessageValidator` kiểm giới hạn text/ảnh và loại request.
2. `application/ChatService` kiểm chủ phiên, replay, đầu vào sửa phiếu; gọi
   `ChatRepository.start`, xử lý lượt, rồi `ChatRepository.finish`.
3. `application/ChatTurnProcessor` gọi AI một lần cho TEXT/IMAGE; chọn processor
   theo `intent`. ACTION sửa form đi thẳng processor, không gọi AI.
4. `ai/UnderstandRequestMapper` dựng request từ tin và phiếu hiện tại.
   `AiClient` gọi Spring AI `UnderstandModel`, kiểm response trước khi bind vào
   record `UnderstandResponse`.
5. `AiIntentMapper.transfer/topup` lấy các ứng viên typed cho đúng nghiệp vụ.
   `CandidateValues` kiểm evidence, chuẩn hóa và lấy một giá trị rõ ràng.
6. `TransferProcessor` hoặc `MobileTopupProcessor` cập nhật draft, đối chiếu
   banking/catalog, dùng form xác định ô thiếu, dựng câu hỏi kiểm tra.
7. `ProcessedTurn` chỉ có draft, text và cờ đóng phiếu cũ. Repository lưu tin,
   draft, replay rồi trả `SendResponse(chat_id,messages)`.

```mermaid
flowchart LR
  A[TEXT / IMAGE] --> B[UnderstandRequestMapper]
  B --> C[AI Azure / Ollama]
  C --> D[UnderstandResponse]
  D --> E[AiIntentMapper]
  E --> F[TransferProcessor / MobileTopupProcessor]
  G[ACTION sửa form] --> F
  F --> H[Form: ô thiếu + kiểm dữ liệu]
  H --> I[DraftView + text]
  I --> J[JPA: lưu tin / phiếu / replay]
  J --> K[FE append messages]
```

## Hai form và nguồn dữ liệu

| Intent | DTO AI | Form và dữ liệu chính |
| --- | --- | --- |
| transfer.domestic | TransferAiFields: bank, accountNo, amount, reference | TransferForm: nguồn, ngân hàng, STK, tên chính thức, tiền, nội dung |
| mobile.topup | TopupAiFields: phoneNumber, amount | MobileTopupForm: nguồn, SĐT, nhà mạng, mệnh giá, phí, tổng tiền |

AI cung cấp intent, relation/change_type và ứng viên có value/evidence/from.
Với ảnh QR, Azure còn trả `image.qr_transfer` gồm bank_bin, account_no, amount,
reference. Chat gửi ảnh gốc, không tự đọc QR. Tên chủ tài khoản chính thức lấy
từ Name Inquiry; nguồn/số dư, ngân hàng hỗ trợ, danh bạ và catalog lấy từ dữ liệu
nghiệp vụ mock. Nhà mạng/phí/tổng tiền do quy tắc catalog tính.

`TransferForm.missingFields()` kiểm ngân hàng, STK, tiền, tên lookup
và nguồn. Nội dung trống được điền mặc định demo. `MobileTopupForm.missingFields()`
kiểm nguồn, SĐT, nhà mạng và mệnh giá hợp lệ. Phí/tổng tiền là dữ liệu tính toán.
Sau kiểm ô thiếu, processor vẫn kiểm hạn mức/số dư trước PENDING_CONFIRM.
Nếu nhiều ứng viên khác nhau, giữ ô chưa xác định và yêu cầu nhập rõ hơn.

## FE và response

POST chỉ trả `chat_id` và `messages` gồm tin USER/SAMI của lượt. Open thêm config;
history trả items/next_cursor/has_more. Tin Sami luôn có `draft`: snapshot đầy đủ
hoặc null. Phiếu có task_type, draft_id, version, status, missing_fields và dữ liệu
hiển thị. Không cần tìm blocks hoặc ghép active_draft.

React append tin mới, prepend history và merge theo server/client ID. Tin Sami
có sequence mới nhất quyết định form đang mở; đọc trang cũ không phục hồi form cũ.
Form gửi ACTION EDIT_DRAFT với draft_id/version/changes; version cũ trả STALE_DRAFT.
Ảnh chỉ hiển thị local trong phiên; history chỉ giữ metadata đính kèm.

## Retry và DB

Giữ bốn bảng: chat_session (phiên/current_draft_id), chat_message (snapshot tin),
chat_turn (idempotency/trạng thái/replay), transfer_draft (draft hiện tại của cả hai
nghiệp vụ). JPA entity tách khỏi DTO AI/API; Liquibase quản lý schema.

Transaction đầu nhận lượt và ghi tin khách. Commit trước lời gọi AI/banking.
Transaction cuối kiểm attempt token, deadline và base draft/version, rồi lưu kết
quả. Unique chat/client ID + hash ngăn cùng ID khác payload. COMPLETE replay kết
quả cũ; PENDING còn hạn trả409, retry cùng payload sau deadline được tiếp quản khi
base còn khớp. FAILED cần tin mới. Không distributed lock hoặc Redis.

`StoredChatJson` là boundary tương thích JSON cũ: đọc snapshot/replay dạng blocks
và chuyển về model mới; không ghi lại lịch sử. Changelog đã áp dụng không sửa.
Cột image_failures cũ không còn mapped hoặc dùng trong runtime, giữ vật lý để
không yêu cầu migration phá dữ liệu.

## Package

| Package | Trách nhiệm |
| --- | --- |
| api / api.dto | HTTP, request/response typed |
| application | Điều phối một lượt |
| ai / ai.dto | HTTP AI, schema, mapper và ứng viên typed |
| transfer / topup | Form, draft, quy tắc và processor từng nghiệp vụ |
| model | Contract nội bộ dùng chung cho draft |
| persistence | JPA, hai transaction, lịch sử/replay |
| demo | Fixture và banking HTTP adapter |
| validation / security / config / support | Kiểm đầu vào, auth, cấu hình, kiểu/constant chung |

JSON tree chỉ ở boundary kiểm kiểu request/AI và tương thích CLOB cũ. Không có
bước chuyển DTO → Map → DTO trong nghiệp vụ. Không thêm engine form động hay
strategy factory. Thêm nghiệp vụ sau này bằng DTO ứng viên, form, processor và
đăng ký intent. Các phần đã bỏ: gợi ý tiền, chọn nhiều ứng viên, objection engine,
QR decoder/fallback, kho ảnh tạm, blocks/phase/active_draft và bộ đếm ảnh lỗi.
