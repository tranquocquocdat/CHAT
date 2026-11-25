# Hướng dẫn tích hợp Chat Service

## Phạm vi và địa chỉ

Luồng demo: React → Chat Service → Azure AI → phiếu chuyển tiền đủ thông tin để kiểm tra. Dữ liệu ngân hàng/người hưởng/lookup là fixture. Xác nhận thực thi, Fund Transfer, MFA, FAQ và handoff chưa được bật.

Sau khi chạy từ thư mục gốc:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/start-local.ps1
```

| Nội dung | Địa chỉ local |
| --- | --- |
| React demo | http://127.0.0.1:5173 |
| Chat API | http://127.0.0.1:8080/sami/v1 |
| Swagger UI | http://127.0.0.1:8080/swagger-ui/index.html |
| OpenAPI JSON | http://127.0.0.1:8080/v3/api-docs |
| OpenAPI YAML | http://127.0.0.1:8080/v3/api-docs.yaml |
| Azure AI | https://ai-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io/internal/ai/v1/understand |

Swagger được phục vụ từ Chat Java, không đi qua URL frontend. File nguồn là [contracts/chat-service.openapi.json](../contracts/chat-service.openapi.json), sinh bằng `node scripts/generate-contracts.mjs`. Maven đóng gói contract vào classpath; springdoc2.8.14 xuất đúng paths/schema/security từ contract qua OpenApiCustomizer. Request/response Java dùng DTO và các block có kiểu tương ứng với contract này. Swagger có thể sắp xếp tập required và bỏ required rỗng mà không đổi ý nghĩa schema.

## Xác thực và cách thử trên Swagger

Muốn gọi bằng Postman: import [collection](../postman/SAMI-ChatPay.postman_collection.json) và [environment local](../postman/SAMI-Local.postman_environment.json), chọn **SAMI Local**, chạy folder01 từ request01 đến10. Bộ collection tự lưu biến và có thêm ca chọn người nhận/VietQR/lỗi; xem [thứ tự đầy đủ](../postman/README.md).

Profile local/demo dùng các bearer giả: `demo-alice`, `demo-bob`, `demo-empty`, `demo-duplicate`. Không có authentication production.

1. Mở Swagger UI và bấm **Authorize**.
2. Nhập `demo-alice`, không nhập thêm tiền tố Bearer; Swagger tự thêm tiền tố.
3. Execute `POST /sami/v1/chats`; ghi lại chat_id từ response201.
4. Mở POST messages, nhập chatId và chọn example transfer. Gửi “Chuyển mẹ tiền chợ”.
5. Trong cùng chatId, chọn example amount để gửi “500k” với client_msg_id mới.
6. Kiểm phiếu cùng draft_id, version tăng, amount500000 và status=PENDING_CONFIRM nếu policy/lookup hợp lệ.
7. Khi sửa bằng action, lấy draft_id/version mới nhất từ response; example edit có placeholder phải thay trước khi gửi.
8. Kết thúc bằng DELETE chat để trả204.

Mỗi yêu cầu mới cần client_msg_id riêng. Retry giữ đúng ID và payload cũ. Các example Swagger chỉ minh họa body; không phải giao dịch chuyển tiền thật.

## Danh sách endpoint Chat

| Method/path sau /sami/v1 | Thành công | Nội dung |
| --- | --- | --- |
| POST /chats |201 | Mở phiên, trả greeting, config giới hạn nhập |
| POST /chats/{chatId}/messages |200 | Một lượt đồng bộ TEXT/IMAGE/ACTION; trả phase, image_enabled và hai tin server; nội dung chỉ nằm trong assistant_message.blocks |
| GET /chats/{chatId}/messages?limit=20&before=... |200 | Cursor cùng phiên; items cũ→mới, next_cursor và has_more |
| DELETE /chats/{chatId} |204 | Đóng phiên của chủ hiện tại |
| GET /demo/catalog |200 | Dữ liệu ngân hàng/người hưởng theo chủ demo; no-store |

Mọi endpoint nghiệp vụ đều kiểm bearer và chủ phiên. Trang Swagger/OpenAPI không yêu cầu bearer để xem; Try it out vẫn phải xác thực. Có thể tắt bằng springdoc.api-docs.enabled=false và springdoc.swagger-ui.enabled=false qua cấu hình deployment.

## Body gửi tin

```json
{
  "client_msg_id": "guide-turn-1",
  "type": "TEXT",
  "text": "Chuyển mẹ tiền chợ",
  "language": "vi"
}
```

IMAGE gửi cùng endpoint bằng JSON, không dùng multipart: `{client_msg_id,type:"IMAGE",text?,language?,image:{media_type,data_base64}}`. PNG/JPEG tối đa2MiB theo config; text tối đa500 ký tự. VietQR do Chat giải mã/kiểm chứng; UI không tự trích dữ liệu.

```json
{
  "client_msg_id": "guide-edit-1",
  "type": "ACTION",
  "action": {
    "type": "EDIT_DRAFT",
    "draft_id": "lay-tu-response-moi-nhat",
    "version": 2,
    "changes": { "amount": 600000, "reference": "tien cho" }
  }
}
```

changes chỉ gồm ô đã sửa: bank_code,account_no,amount,reference,source_account_ref. SELECT_OPTION gửi `{type:"SELECT_OPTION",draft_id,version,option_ref}` trong action. Option phải thuộc đúng phiên/phiếu/version. Amount suggestions được UI chuyển thành EDIT_DRAFT. Không gửi CONFIRM_DRAFT trong mốc demo.

## Render response và lịch sử

Chat quyết định phase và câu hiển thị. AI chỉ đưa ý định/ứng viên; không trả câu chuyển tiền trực tiếp cho React.

Mọi ảnh được chấp nhận, kể cả VietQR không kèm text, đều gọi AI `/understand`.
Chat giải mã/kiểm QR trước, gửi cả ảnh và kết quả QR trong cùng request AI, rồi
kiểm chứng ứng viên và lookup. Nếu AI lỗi, QR đã xác minh vẫn dùng để fallback.
Retry lượt COMPLETE trả replay, không gọi AI lần nữa.

POST và GET dùng duy nhất `/sami/v1/chats/{chatId}/messages`; các endpoint
`/messages/v2` và bộ converter DTO trùng lặp đã bỏ.

Phiếu không chứa `bank_options`. Mobile lấy danh mục ngân hàng qua API riêng; React demo dùng `GET /sami/v1/demo/catalog` và lọc `banks[].supported = true` cho ô chọn. Nếu danh mục chưa tải được, form cho nhập mã ngân hàng. Chat vẫn kiểm mã ngân hàng và lookup cặp ngân hàng/STK khi sửa phiếu. Lịch sử/replay cũ cũng bỏ field danh mục khi trả về, không sửa dữ liệu đã lưu trong DB.

| Phase | UI |
| --- | --- |
| CHAT | Hiển thị phản hồi; theo active_draft để giữ/vô hiệu phiếu cũ |
| NEED_INFO | Hiển thị câu hỏi ô thiếu; thiếu amount đơn thuần nhập tiếp trong chat |
| NEED_SELECTION | Render option_list, gửi option_ref có version |
| NEED_EDIT | Hiển thị thông báo và form sửa thông tin; Chat kiểm chứng lại khi gửi |
| ENOUGH_INFO | Hiển thị phiếu để kiểm tra; action thực thi vẫn tắt |

`assistant_message.blocks` gồm text,notice,transfer_draft,option_list,amount_suggestions. Dùng content cho text; phiếu nằm trong block.draft. `assistant_message.active_draft=null` vô hiệu thao tác trên phiếu cũ. image_enabled=false chuyển sang nhập chữ. Không có blocks, active_draft hoặc draft_status ở cấp ngoài; trạng thái phiếu đọc từ block transfer_draft. Đọc schema trong Swagger cho toàn bộ field bắt buộc/nullable.

POST trả user_message/assistant_message với ID server ổn định. UI ghép tin khách theo client_msg_id rồi deduplicate bằng message_id; GET dùng cùng ID. Khi tải lịch sử, gửi next_cursor vào before, prepend và giữ scroll; không ghép lịch sử giữa chatId khác. Ảnh gốc không lưu trong lịch sử, chỉ metadata.

FE chỉ có một đường render: ghép `[response.user_message, response.assistant_message]` vào danh sách; mỗi item dùng `text` cho USER và `blocks` cho SAMI. GET `items[]` dùng đúng cùng component. Không dựng thêm tin Sami từ field cấp ngoài. Retry response đã lưu theo contract cũ cũng được chuẩn hóa khi đọc, không viết lại DB.

## Retry và lỗi

| HTTP | Hành vi |
| --- | --- |
|400 | Kiểm body/media/cursor; sửa request trước khi gửi lại |
|401 | Demo bearer thiếu/sai; không coi là lượt đã gửi thành công |
|404 | Phiên không tồn tại, đã đóng hoặc không thuộc chủ hiện tại |
|409 | Cùng ID khác payload, lượt đang chạy, action/version cũ hoặc ảnh bị khóa; đọc code và retryable |
|503 | Service/điều phối tạm không khả dụng; khi retry dùng cùng ID và payload |

Retry technical/network không tự sinh ID mới. Hoàn tất rồi thì replay response đã commit; lượt đang chạy trả TURN_IN_PROGRESS. Lượt treo được tiếp quản sau deadline bằng cùng client ID/payload. API không sửa đè một tin cũ bằng payload mới.

## Kiểm chứng và tài liệu liên quan

```powershell
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 clean verify
node scripts/swagger-smoke.mjs
```

Browser smoke dùng Chrome headless với profile tạm và dependency playwright-core dưới .cache như hướng dẫn README; kiểm5 operation, Authorize, Execute mở phiên và đóng phiên test. Xem [migration Liquibase](database-liquibase.md), [model AI](ai-api-models.md), [ma trận response](chat-response-matrix.md), [kiểm chứng thực tế](verification.md). OpenAPI remote Azure nằm ở file riêng và không thay thế contract Java local.
