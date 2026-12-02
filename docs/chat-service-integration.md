# Tích hợp Mobile với Chat Service

Nguồn contract: [OpenAPI YAML](../sacompay-chat-service/src/main/resources/static/api.yaml)
và [JSON snapshot](../contracts/chat-service.openapi.json).
Giao tiếp HTTP request–response đồng bộ, JSON camelCase.
Header theo [chuẩn Mobile–Chat](mobile-headers.md); ngôn ngữ lấy từ X-LanguageCode.

| Endpoint | Response |
| --- | --- |
| POST /sami/v1/chats | 201 `{chatId,messages,config}` |
| POST /sami/v1/chats/{chatId}/messages | 200 `{chatId,messages:[USER,SAMI]}` |
| GET /sami/v1/chats/{chatId}/messages?limit=20&before=... | 200 `{items,nextCursor,hasMore}` |
| DELETE /sami/v1/chats/{chatId} | 204, body rỗng |

Config gồm imageEnabled, imageLimitBytes, textLimit, chỉ có ở response mở phiên.
Mỗi endpoint kiểm chủ phiên; phiên không tồn tại/đóng/khác chủ trả 404.

## Gửi tin và chỉnh sửa

```json
{
  "clientMessageId": "f471da42-c9a7-43cc-9d22-3dcf9b18dd01",
  "type": "TEXT",
  "text": "Chuyển mẹ tiền chợ"
}
```

Tin mới dùng UUID mới. Bổ sung “500k” trong cùng chatId cập nhật cùng phiếu.
IMAGE dùng image={mediaType,dataBase64}, text tùy chọn; nhận PNG/JPEG theo config.
Chat gửi ảnh gốc cho AI, không giải mã QR cục bộ hoặc fallback. Lịch sử chỉ giữ
metadata attachment, không có ảnh gốc/base64 để tải lại.

ACTION EDIT_DRAFT sửa trên màn nghiệp vụ bằng draftId/version/changes, không gọi AI.
Chuyển tiền cho sửa bankCode, accountNo, amount, reference, sourceAccountRef;
nạp điện thoại cho sửa phoneNumber, amount, sourceAccountRef.

## Render, thứ tự và lịch sử

Tin có messageId, role, createdAt, text/attachment khi có và draft object/null.
Tin USER có messageId bằng clientMessageId UUID chuẩn viết thường của request;
response không trả clientMessageId. Tin SAMI mới nhất quyết định
phiếu hiện tại, kể cả draft=null. Không render form trong chat; hiển thị text và
hướng dẫn missingFields. Chỉ bàn giao nghiệp vụ khi PENDING_CONFIRM và đủ dữ liệu
hợp lệ; điều này không xác nhận giao dịch đã thực thi hoặc thành công.

Mobile sắp theo thời điểm createdAt tăng dần, rồi messageId tăng dần nếu trùng.
Phải parse ISO-8601 thành thời điểm, không so chuỗi ngày giờ. Server cấp thời gian
tăng trong từng phiên dưới khóa DB, giữ USER trước SAMI khi đồng hồ hệ thống lùi.
Merge và ghép tin optimistic theo messageId (bằng UUID client đối với USER).

GET lấy trang mới nhất nếu không có before; các trang đều trả cũ → mới.
Dùng nguyên nextCursor để prepend trang cũ, giữ vị trí cuộn. Cursor opaque gắn đúng
chatId và cặp thời gian/ID có thật, không tự tạo. Hết trang: hasMore=false,
nextCursor=null. Cursor cũ hoặc sai trả INVALID_CURSOR; tải lại trang đầu và merge.
Bỏ response muộn khi đã đóng/đổi phiên, không dùng snapshot cũ ghi đè phiếu mới.

## Retry và trách nhiệm tích hợp

Retry giữ nguyên UUID/body; timestamp, trace ID, nonce và chữ ký HTTP đổi theo
chuẩn nền tảng. COMPLETE replay ID/thời gian/nội dung đã lưu. Payload khác cùng ID
trả 409 IDEMPOTENCY_CONFLICT; đang xử lý trả TURN_IN_PROGRESS; sửa version cũ trả
STALE_DRAFT. Retry không tạo thêm tin hay tăng phiên bản phiếu.

JPA/Liquibase quản lý bốn bảng, hai transaction ngắn và khóa dòng session; không
giữ transaction qua AI/banking. Attempt/base version tiếp tục bảo vệ worker muộn.
Xác thực token/chữ ký và contract chính thức với dịch vụ nghiệp vụ còn phải hoàn
tất; xem [contract](team-contract.md). Chuyển tiền/nạp thực tế, MFA và kết quả
giao dịch thuộc contract riêng.
