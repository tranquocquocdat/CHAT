# Chế độ lưu ảnh chat

`POST messages` giữ nguyên request ảnh: `mediaType`, `dataBase64` và text tùy chọn.
Ảnh gốc luôn được gửi cho AI ở cả hai chế độ.

```yaml
chat:
  storage:
    enabled: ${IMAGE_STORAGE_ENABLED:false}
    directory: ${IMAGE_STORAGE_DIRECTORY:.local/uploads}
  image-storage-timeout-ms: ${IMAGE_STORAGE_TIMEOUT_MS:5000}
```

| Cấu hình | Xử lý IMAGE | Metadata tin USER |
|---|---|---|
| `enabled: false` (mặc định) | Chỉ gọi AI, không submit upload hay ghi file | Có mediaType, không có URL |
| `enabled: true` | Upload trên executor riêng đồng thời gọi AI; join trước khi ghi kết quả | Có mediaType và URL khi lưu thành công |

TEXT không gọi storage. Retry lượt hoàn tất trả kết quả đã lưu, không gọi lại AI/upload.
Đổi cấu hình áp dụng cho lượt mới sau khi restart; không tạo URL ngược cho ảnh cũ.
Tắt lưu ảnh không chặn đọc ảnh đã lưu trước đó bằng client hiện hành.

## Phân chia trách nhiệm

- `ChatService`: bắt đầu lượt, gọi AI, chờ upload và hoàn tất lượt.
- `ImageStorageService`: kiểm tra mode, submit upload, áp dụng timeout, chuyển lệnh đọc ảnh tới client.
- `ImageStorageClient`: contract gọi storage; `store` trả `StoredImage(url)`, `read` trả bytes/mediaType.
- `LocalImageStorageClient`: implementation hiện tại, lưu dưới `directory/<chatId>/<messageId>.png` hoặc `.jpg`.
- `ClientConfiguration`: tạo client local mặc định bằng `@ConditionalOnMissingBean`.

Khi có API storage thật, cung cấp một bean implement `ImageStorageClient` trong thư mục
`client/storage`. Bean đó thay local client tự động; bật `IMAGE_STORAGE_ENABLED=true`
để dùng. Cần cấu hình URL/xác thực theo contract storage thật khi có; bật mode hiện tại
vẫn dùng local client nếu chưa đăng ký client thay thế. Không cần đổi logic AI/chat/repository.

## Transaction, lỗi và lịch sử

Hai transaction ngắn và fencing giữ nguyên. Upload và HTTP AI chạy ngoài transaction.
Timeout upload mặc định 5 giây, giới hạn tối đa nửa turn budget. Context customer/ngôn ngữ
vẫn ở request thread khi gọi AI; upload nhận tham số riêng, không dùng ThreadLocal.

Khi bật storage, lỗi/timeout upload giữ phiếu cũ và trả thông báo lỗi hiện có, không trả URL.
AI lỗi nhưng upload thành công vẫn giữ URL ảnh và phiếu cũ. Tác vụ upload kết thúc muộn
không ghi lại DB/replay; có thể còn file cần dọn ở storage.

DB chỉ lưu metadata attachment, không lưu Base64/bytes hoặc đường dẫn máy.
Không đổi request/response schema hay migration. Local URL:
`/sami/v1/chats/{chatId}/messages/{messageId}/image`; GET kiểm tra chủ phiên đang mở,
trả PNG/JPEG và `Cache-Control: no-store`. POST, history và replay dùng cùng URL đã lưu.
Local storage ghi file tạm rồi atomic move, chưa có retention tự động.
