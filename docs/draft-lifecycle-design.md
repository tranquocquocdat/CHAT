# Mobile–Chat: sửa phiếu và đồng bộ kết quả

Áp dụng chung cho chuyển tiền (transfer.domestic) và nạp điện thoại (mobile.topup).
JSON camelCase; ngôn ngữ lấy từ X-LanguageCode. Header theo [chuẩn Mobile–Chat](mobile-headers.md).
Contract chuẩn: [OpenAPI](../sacompay-chat-service/src/main/resources/static/api.yaml).

## API Mobile gọi

| API | Khi gọi | Response |
|---|---|---|
| POST /sami/v1/chats | Mở hội thoại | 201: chatId, messages, config |
| POST /sami/v1/chats/{chatId}/messages | Nhập text/gửi ảnh, có thể kèm text | 200: chatId, messages gồm USER và SAMI |
| GET /sami/v1/chats/{chatId}/messages?limit=20&before={cursor} | Tải lịch sử | items, nextCursor, hasMore |
| DELETE /sami/v1/chats/{chatId} | Đóng hội thoại | 204, không có body |
| PATCH /sami/v1/chats/{chatId}/drafts/{draftId} | Sửa form/chọn người nhận/mệnh giá | 200: chatId, messages gồm một SAMI |
| POST /sami/v1/chats/{chatId}/drafts/{draftId}/result | Đồng bộ transactionId đã thực thi | 200: một TRANSFER_SYSTEM/TOPUP_SYSTEM có transaction |

Chỉ POST messages đi qua AI. Không gửi ACTION/action tới endpoint này.
Chat không thực thi chuyển tiền, nạp tiền hoặc MFA.

## Sửa phiếu và chọn lựa chọn

PATCH dùng draftId trên URL, version từ tin SAMI mới nhất:

```json
{
  "requestId": "90c44a0a-b361-47c9-859c-188059d874db",
  "version": 2,
  "changes": { "amount": 100000 }
}
```

| Nghiệp vụ | Trường được sửa trong changes |
|---|---|
| Chuyển tiền | sourceAccountRef, bankCode, accountNo, amount, reference |
| Nạp điện thoại | sourceAccountRef, phoneNumber, amount |

Chọn người nhận gửi bankCode/accountNo từ option; chọn mệnh giá gửi amount.
Không điền composer hoặc tạo USER giả. Không gửi tên chính thức, nhà mạng, phí/tổng tiền để ghi đè.
Tiền là số nguyên VND; STK/SĐT là chuỗi. Bỏ trường không sửa, không gửi null.
Response là `{chatId,messages:[SAMI]}`; tin SAMI có messageId, role, createdAt, text và draft typed/null.

## Mobile render gì?

| Chat trả | Mobile xử lý |
|---|---|
| text | Hiển thị nguyên câu trả lời; không so chuỗi để điều hướng |
| draft=null | Không có phiếu hiện tại |
| PENDING_INPUT | Ở lại chat/màn sửa; dùng missingFields để chỉ ra phần cần bổ sung |
| beneficiaryOptions có dữ liệu, thiếu người nhận | Hiện nút chọn người nhận |
| amount=null, có phoneNumber/providerCode và amountOptions | Hiện mệnh giá; defaultAmount chỉ đánh dấu gợi ý |
| PENDING_CONFIRM, missingFields=[] và đủ dữ liệu typed | Cho sang màn xác nhận nghiệp vụ |

Chỉ hiện lựa chọn của tin SAMI mới nhất; ẩn khi đang gửi, không hiện lại nút ở tin cũ.
missingFields rỗng chưa đủ để xác nhận nếu status vẫn PENDING_INPUT do số dư/hạn mức.
Sau sửa, dùng version và dữ liệu BE trả về, không tự tăng version.

## Báo kết quả giao dịch

Mobile thực thi ở dịch vụ nghiệp vụ rồi gọi POST .../drafts/{draftId}/result:

```json
{
  "requestId": "12a69ad0-5693-4f4c-b42b-e0302e36e743",
  "executedVersion": 2,
  "transactionId": "ma-tu-dich-vu-giao-dich",
  "status": "SUCCEEDED",
  "completedAt": "2026-12-09T14:00:00+07:00"
}
```

executedVersion là phiên bản đã gửi thực thi. Mobile gửi status bắt buộc: SUCCEEDED hoặc FAILED, completedAt tùy chọn. Chat ghi nhận kết quả Mobile báo, không gọi AI hoặc tra cứu Transaction Service. Phiên vẫn phải thuộc customer đang đăng nhập.
Tin kết quả trả transaction: draftId, executedVersion, taskType, transactionId,
status (SUCCEEDED/FAILED), amount, completedAt.

Render biên nhận từ transaction. HTTP 200 nghĩa là đồng bộ xong; kết quả xem transaction.status.
draft là phiếu hiện tại/null, có thể khác transaction.draftId. Không tự điều hướng từ response result.

Tin kết quả chuyển tiền được BE lưu với role TRANSFER_SYSTEM; nạp điện thoại dùng
TOPUP_SYSTEM. Mobile render text và transaction,
merge theo messageId; tải lịch sử vẫn nhận lại tin này. Các câu hội thoại dùng SAMI,
tin khách dùng USER.

React kiểm thử có thể tạo kết quả giao dịch giả trên UI rồi gửi cùng API result. BE không suy ra thành công từ tiền tố transactionId và không tự tạo trạng thái. Các API thực thi tài chính vẫn do Mobile gọi ngoài Chat.

## Retry và lịch sử

- Message: sinh clientMessageId UUID chuẩn viết thường; USER.messageId bằng ID này.
- PATCH/result: sinh requestId UUID cho mỗi thao tác. Retry giữ nguyên ID, URL và body.
- Merge tin theo messageId. Mỗi thao tác chỉ trả tin mới, không trả toàn bộ hội thoại.
- Lịch sử: trang đầu bỏ before, trang sau truyền nextCursor. Prepend items và giữ vị trí cuộn. Hết trang: hasMore=false, nextCursor=null.

| Lỗi | Mobile xử lý |
|---|---|
| 400 INVALID_REQUEST | Sửa request |
| 404 CHAT_NOT_FOUND | Kiểm tra phiên/quyền truy cập |
| 409 STALE_DRAFT | Tải trạng thái mới, tạo thao tác sửa mới |
| 409 IDEMPOTENCY_CONFLICT | ID đã dùng với nội dung khác; kiểm tra request gốc |
| 409 TURN_IN_PROGRESS | Đợi rồi retry cùng ID/body |
| 409 TRANSACTION_MISMATCH / TRANSACTION_ALREADY_LINKED | Kiểm tra transactionId và phiên bản thực thi |

Postman: `postman/SAMI-ChatPay.postman_collection.json`, environment `SAMI Local`.
Chạy theo thứ tự trong từng folder; folder 16 dành cho đồng bộ kết quả.
