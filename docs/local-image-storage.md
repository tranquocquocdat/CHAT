# Lưu ảnh gửi trong chat

Chat lưu file gốc trên đĩa và gửi cùng ảnh đó sang AI bằng API IMAGE đang có.
Không cần gọi upload riêng; request, response và Postman giữ nguyên.

## Thư mục lưu

```yaml
chat:
  storage:
    directory: ${IMAGE_STORAGE_DIRECTORY:.local/uploads}
```

`.local/uploads` được tính từ working directory của Java, ví dụ chạy ở gốc repo:

```text
E:/IT-project/sami/.local/uploads/
└── <chatId>/
    └── <clientMessageId>.png   # JPEG dùng .jpg
```

Trong IntelliJ, có thể đặt environment variable để luôn lưu đúng một nơi:

```text
IMAGE_STORAGE_DIRECTORY=E:/IT-project/sami/.local/uploads
```

Không dùng tên file khách gửi lên. `chatId` và `messageId` là UUID chuẩn; đối với
USER, `messageId` chính là `clientMessageId`. Thư mục `.local/` đã bị Git ignore.
Profile debug dùng thư mục trên; các test dùng thư mục tạm riêng.

## Luồng xử lý

1. HTTP boundary kiểm request; MessageValidator giải mã/kiểm ảnh một lần và trả bytes.
2. ChatRepository kiểm chủ phiên, hash/replay và nhận lượt trong transaction ngắn.
3. Chỉ IMAGE: submit lưu ảnh vào executor riêng, đồng thời xử lý AI trên request thread để giữ customerId/ngôn ngữ. TEXT không tạo tác vụ nền.
4. AI nhận nguyên mediaType, Base64 và text. Service join upload trước finish; timeout upload mặc định 5 giây, giới hạn tối đa nửa turn budget để còn thời gian ghi kết quả.
5. Transaction cuối kiểm fencing, cập nhật USER attachment.url, lưu SAMI/phiếu và replay cùng nhau.

LocalImageStorageClient ghi file tạm trong thư mục đích rồi atomic move thành
file PNG/JPEG; từ chối thư mục chat là alias/junction sang vị trí khác. Không
resize, nén lại hoặc giải mã QR. Retry COMPLETE trả response
cũ trước bước ghi file/gọi AI. Takeover cùng payload dùng lại đường dẫn ảnh cũ;
cùng UUID tin nhắn ở hai chat được lưu ở hai thư mục khác nhau.

Nếu upload lỗi/timeout, không trả URL và không áp dụng thay đổi phiếu từ AI; AI
có thể đã chạy vì hai việc song song. Lượt trả thông báo lỗi hiện có, retry giữ
kết quả cũ. Nếu AI lỗi, upload thành công vẫn giữ ảnh/URL và phiếu trước đó.
Upload kết thúc muộn không được cập nhật DB sau finish; có thể còn file local.
Đặt IMAGE_STORAGE_TIMEOUT_MS nếu cần thay timeout upload.

## DB, lịch sử và thay adapter

DB giữ attachment.mediaType và attachment.url; không lưu Base64, bytes hoặc đường dẫn máy
trong body_json/replay_json. Không đổi bảng hay Liquibase migration.

Ảnh giữ trên đĩa sau chat; chưa có retention. URL tương đối:
`/sami/v1/chats/{chatId}/messages/{messageId}/image`. GET với Authorization và
header chuẩn; API kiểm chủ phiên đang mở và metadata ảnh đã lưu. Trả PNG/JPEG,
Cache-Control: no-store; thiếu xác thực trả 401, sai chủ/ảnh thiếu/phiên đóng
trả 404. Ảnh cũ không có URL được giữ nguyên, không backfill.
POST/history/retry cùng trả URL đã lưu. FE bổ sung optional url trong type;
không thay UI hiện tại. Postman có bước đọc ảnh sau IMAGE.

Các kiểu nằm trong client/storage: ImageStorageClient, LocalImageStorageClient,
StoredImage và ImageContent.
Bean được tạo ở ClientConfiguration. Khi có object storage, thay implementation
của ImageStorageClient và cấu hình bean; ChatService vẫn gọi cùng interface.
