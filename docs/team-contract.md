# Contract tích hợp Mobile–Chat

POST messages chỉ nhận TEXT/IMAGE đi AI. Sửa form, chọn người nhận/mệnh giá dùng
PATCH; đồng bộ kết quả dùng POST result. Hai API dùng chung cho chuyển tiền và
nạp điện thoại đã được tích hợp vào OpenAPI runtime. Xem [vòng đời phiếu](draft-lifecycle-design.md).
Result nhận status SUCCEEDED/FAILED do Mobile gửi, completedAt tùy chọn; Chat lưu tin kết quả, không gọi AI hoặc tra cứu Transaction Service.

Tra cứu triển khai từng màn: [text BE và phần Mobile render](mobile-rendering.md#chi-tiết-từng-màn-text-từ-be-và-phần-mobile-render).
Bao gồm nguyên văn câu hỏi, nhãn UI bổ trợ, điều kiện lựa chọn, bàn giao, lỗi và retry.

Hướng dẫn theo màn hình, trường thiếu và điều kiện render lựa chọn:
[Mapping Chat → Mobile](mobile-rendering.md). Câu hiển thị do Chat trả qua text;
Mobile không suy luận nghiệp vụ từ câu chữ.

BE Chat chịu trách nhiệm tạo câu hỏi nghiệp vụ trong `messages[].text`, bao gồm
câu hỏi số tiền có STK/ngân hàng. `draft.missingFields` mô tả trạng thái để Mobile
render UI, không yêu cầu Mobile tự sinh hoặc thay thế câu hỏi SAMI. Riêng chuyển
tiền chỉ thiếu amount, Mobile hiển thị nguyên text và không thêm hướng dẫn lặp.

Giao diện đã đối chiếu Figma ngày 01/12/2026: xem bảng màn hình và thao tác trong
[Mapping Chat → Mobile](mobile-rendering.md#đồng-bộ-giao-diện-figma-ngày-01122026).
Thay đổi UI này không bổ sung field API hoặc thay schema DB. Form sửa chuyển tiền
đóng mặc định trên màn nghiệp vụ; chat chỉ hiển thị tin, hướng dẫn và lựa chọn.

Nguồn chuẩn: [OpenAPI YAML](../sacompay-chat-service/src/main/resources/static/api.yaml),
[JSON snapshot](../contracts/chat-service.openapi.json). HTTP request–response đồng
bộ, JSON camelCase; contract với AI và các dịch vụ nghiệp vụ được quản lý riêng.

| API | Request | Response |
| --- | --- | --- |
| POST /sami/v1/chats | Không cần body | 201 `{chatId,messages,config}` |
| POST /sami/v1/chats/{chatId}/messages | TEXT hoặc IMAGE, có thể kèm text cùng ảnh | 200 `{chatId,messages:[USER,SAMI]}` |
| GET /sami/v1/chats/{chatId}/messages | limit, before | 200 `{items,nextCursor,hasMore}` |
| DELETE /sami/v1/chats/{chatId} | Không cần body | 204, body rỗng |
| PATCH /sami/v1/chats/{chatId}/drafts/{draftId} | requestId, version, changes | 200 `{chatId,messages:[SAMI]}` |
| POST /sami/v1/chats/{chatId}/drafts/{draftId}/result | requestId, executedVersion, transactionId, status; completedAt tùy chọn | 200 `{chatId,messages:[TRANSFER_SYSTEM/TOPUP_SYSTEM]}` có transaction |

Header theo [chuẩn Mobile–Chat](mobile-headers.md). Authorization dùng AccessToken;
ngôn ngữ lấy từ X-LanguageCode, không gửi language trong body mới.
clientMessageId là UUID thuần, tạo mới cho mỗi lượt, không phụ thuộc tenant/chatId.
UUID phải ở dạng chuẩn viết thường. USER.messageId trong response bằng UUID này;
response không có clientMessageId. SAMI.messageId do server sinh. FE dùng messageId
cho cả tin optimistic, POST và history. Xem [định danh và migration](user-message-id.md).

Tin có messageId, role, createdAt và text/attachment khi có. draft luôn
là object typed hoặc null. Tin Sami mới nhất quyết định phiếu hiện tại; lịch sử
giữ snapshot từng thời điểm. Không có blocks, phase hoặc active_draft.

Hai DTO phân biệt bằng taskType: transfer.domestic và mobile.topup; cùng có
draftId, version, status, missingFields và dữ liệu nghiệp vụ tương ứng.
Giá trị trong missingFields là mã nghiệp vụ, giữ quy ước hiện hành
(ví dụ account_no, phone_number, source_account).

Mobile hiển thị tin và hướng dẫn thiếu dữ liệu, không hiện form trong chat.
Khi PENDING_CONFIRM, missingFields=[] và đủ dữ liệu hợp lệ, Mobile bàn giao sang
chức năng tương ứng. Trạng thái này không xác nhận đã thực thi hoặc thành công.
PATCH sửa trên màn nghiệp vụ bằng draftId trên URL và requestId/version/changes,
không gọi AI và không tạo USER. ACTION/action trong POST messages bị từ chối 400.

Với nạp điện thoại, xem [UI và contract topup](mobile-topup.md): chỉ hiện lưới
mệnh giá khi có phoneNumber/providerCode và amount=null. Khách chọn gửi PATCH
changes.amount; defaultAmount chỉ là gợi ý. React sửa cả hai loại phiếu trên màn nghiệp vụ.

Mỗi TEXT/IMAGE mới gọi AI một lần. Ảnh gốc gửi trực tiếp; Chat không giải mã QR cục
bộ hoặc fallback. Contract AI giữ riêng: image_id, media_type, data_base64,
image.qr_status/qr_transfer. Không gửi token, chủ phiên, thiết bị, IP, danh bạ,
tài khoản nguồn hoặc số dư sang AI.

Retry message giữ nguyên clientMessageId/body; PATCH/result giữ nguyên requestId,
URL và body. Metadata HTTP đổi theo quy tắc ký.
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

## Thứ tự tin nhắn và phân trang

Dùng `(createdAt,messageId)` để sắp xếp và phân trang. Cursor v2 do server cấp,
gắn phiên/thời gian/ID; cursor phiên bản
cũ trả INVALID_CURSOR và client phải tải lại trang mới nhất. createdAt do server
cấp, tăng tối thiểu 1 ms so với tin mới nhất của phiên dưới khóa dòng DB.

Liquibase 005 bảo toàn thứ tự lịch sử theo thời gian. Payload lưu cũ không bị
viết lại; khi đọc, timestamp hàng
DB là nguồn chuẩn. Cần dừng toàn bộ instance phiên bản cũ và sao lưu DB trước
nâng cấp; hai phiên bản schema không chạy đồng thời. DB H2 local đã được nâng cấp
theo yêu cầu khởi động lại, sau khi sao lưu; Oracle chưa được kiểm thử thực tế.

Checkpoint trước thử nghiệm: 1de55ca. Đây không phải thay đổi sang lưu trữ
stateless: phiên/phiếu/lịch sử/replay vẫn ở DB, chỉ bỏ bộ đếm thứ tự riêng.

## Lựa chọn theo ngữ cảnh — 01/12/2026

Phiếu chuyển tiền thêm `beneficiaryOptions`; phiếu nạp thêm `amountOptions/defaultAmount`. Mặc định chỉ là gợi ý, không tự điền tiền. Mobile gửi PATCH typed cho lựa chọn và form; không điền composer, không tạo USER, không gọi AI. [Contract và ví dụ](draft-options.md).

## Mở phiên từ Mobile

`POST /sami/v1/chats` không cần body. Mobile gửi header chuẩn của SacomPay.
SacomPay common phụ trách xác thực; Chat đọc customerId và userName qua ContextUtils,
không tự decode/verify token và không nhận danh tính từ body/header tự khai.
Chat lưu customer_id và user_name trên chat_session; quyền phiên dựa vào customerId.
Bản độc lập dùng danh tính giả tập trung trong ContextUtils/ChatProtocol.
Response giữ nguyên `{chatId,messages,config}`; không đưa danh tính đăng nhập vào AI.
