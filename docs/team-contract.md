# Contract tích hợp Mobile–Chat

Nguồn chuẩn: [OpenAPI YAML](../chat-service/src/main/resources/static/api.yaml),
[JSON snapshot](../contracts/chat-service.openapi.json). HTTP request–response đồng
bộ, JSON camelCase; contract với AI và các dịch vụ nghiệp vụ được quản lý riêng.

| API | Request | Response |
| --- | --- | --- |
| POST /sami/v1/chats | Không cần body | 201 `{chatId,messages,config}` |
| POST /sami/v1/chats/{chatId}/messages | TEXT, IMAGE hoặc ACTION | 200 `{chatId,messages:[USER,SAMI]}` |
| GET /sami/v1/chats/{chatId}/messages | limit, before | 200 `{items,nextCursor,hasMore}` |
| DELETE /sami/v1/chats/{chatId} | Không cần body | 204, body rỗng |

Header theo [chuẩn Mobile–Chat](mobile-headers.md). Authorization dùng AccessToken;
ngôn ngữ lấy từ X-LanguageCode, không gửi language trong body mới.
clientMessageId là UUID thuần, tạo mới cho mỗi lượt, không phụ thuộc tenant/chatId.

Tin có messageId, sequence, role, createdAt và text/attachment khi có. draft luôn
là object typed hoặc null. Tin Sami mới nhất quyết định phiếu hiện tại; lịch sử
giữ snapshot từng thời điểm. Không có blocks, phase hoặc active_draft.

Hai DTO phân biệt bằng taskType: transfer.domestic và mobile.topup; cùng có
draftId, version, status, missingFields và dữ liệu nghiệp vụ tương ứng.
Giá trị trong missingFields là mã nghiệp vụ, giữ quy ước hiện hành
(ví dụ account_no, phone_number, source_account).

Mobile hiển thị tin và hướng dẫn thiếu dữ liệu, không hiện form trong chat.
Khi PENDING_CONFIRM, missingFields=[] và đủ dữ liệu hợp lệ, Mobile bàn giao sang
chức năng tương ứng. Trạng thái này không xác nhận đã thực thi hoặc thành công.
ACTION EDIT_DRAFT sửa trên màn nghiệp vụ bằng draftId/version/changes, không gọi AI.

Mỗi TEXT/IMAGE mới gọi AI một lần. Ảnh gốc gửi trực tiếp; Chat không giải mã QR cục
bộ hoặc fallback. Contract AI giữ riêng: image_id, media_type, data_base64,
image.qr_status/qr_transfer. Không gửi token, chủ phiên, thiết bị, IP, danh bạ,
tài khoản nguồn hoặc số dư sang AI.

Retry giữ nguyên clientMessageId/body; metadata HTTP đổi theo quy tắc ký.
COMPLETE replay đúng kết quả lưu. Payload khác cùng ID: 409 IDEMPOTENCY_CONFLICT;
lượt đang xử lý: 409 TURN_IN_PROGRESS; version cũ: 409 STALE_DRAFT.
GET trả mỗi trang cũ → mới; Mobile merge theo messageId, prepend và giữ vị trí cuộn.
StoredChatJson đọc lịch sử/replay cũ mà không sửa dữ liệu DB khi đọc.

## Điều kiện tích hợp còn phải hoàn tất

- Xác minh AccessToken, chữ ký, cửa sổ thời gian/nonce và trusted proxy với nền tảng.
- Endpoint, xác thực và schema chính thức của BankInfo/Bene/tra cứu tên.
- API thực thi chuyển tiền/nạp điện thoại, MFA và callback/tra cứu kết quả theo
  contract nghiệp vụ riêng. Các API này chưa thuộc contract Chat hiện tại.

Endpoint hỗ trợ phát triển, cấu hình khởi động và kết quả kiểm thử được quản lý
trong tài liệu vận hành, không phải API tích hợp của Mobile.
