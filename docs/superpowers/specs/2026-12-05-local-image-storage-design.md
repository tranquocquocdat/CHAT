# Lưu ảnh local và gửi AI

## Phạm vi

Tiếp tục yêu cầu của chủ dự án: lưu ảnh gửi trong chat lên máy local, trong
thư mục dự án, đồng thời gửi ảnh gốc cho AI. Người dùng xác nhận tiếp tục phần
này ngày 05/12/2026; MCP tạm dừng theo yêu cầu.

## Thiết kế

Giữ API IMAGE/Base64 đang có. Sau kiểm ảnh và transaction nhận lượt, ChatService
lưu bytes gốc bằng ImageStorageClient rồi gọi AI với request hiện tại. Không giữ
transaction DB khi ghi file hoặc gọi AI. Validator trả lại bytes đã giải mã để
không giải mã Base64 lần nữa; ảnh không bị resize, nén lại hoặc đọc QR local.

Adapter LocalImageStorageClient ghi file dưới
`chat.storage.directory/{chatId}/{messageId}.png` hoặc `.jpg`. Mặc định
`.local/uploads` tính từ working directory của Java; có thể đặt đường dẫn tuyệt
đối bằng IMAGE_STORAGE_DIRECTORY. Client kiểm thành phần UUID và đường dẫn nằm
trong root cấu hình, ghi file tạm rồi atomic move để không công bố file dở dang.
Thư mục chat phải có đường dẫn thực đúng thư mục dự kiến; không nhận alias/junction
trỏ sang thư mục chat khác dù còn ở bên trong root.
Retry COMPLETE trả replay trước bước lưu; takeover cùng payload dùng lại đường
dẫn cũ. Hai phiên có cùng clientMessageId vẫn có hai đường dẫn riêng.

Interface nằm trong client/storage để sau này thay local bằng object storage.
Đây là quyết định triển khai: ghi file thất bại dùng nhánh lỗi lượt hiện có,
giữ phiếu trước đó và không gọi AI; khách gửi tin mới theo thông báo hiện hành.
Nếu AI thất bại sau khi lưu, ảnh vẫn giữ trên đĩa. Không tự xóa ảnh khi đóng chat.

## Các cách đã cân nhắc

- Chọn adapter ghi file trực tiếp: phù hợp yêu cầu local, không thêm dependency,
  endpoint, DTO wire hoặc bảng DB.
- Upload riêng/multipart hoặc object storage: để khi có contract lưu trữ thực tế;
  hiện tại làm thay đổi luồng Mobile và thêm cấu hình chưa cần dùng.
- Base64 trong DB: không chọn vì mục tiêu là file trên máy; DB tiếp tục chỉ giữ
  metadata attachment, không tăng kích thước body_json/replay_json.

## Giới hạn và kiểm tra

Không thêm API tải ảnh, URL công khai hoặc thay đổi render lịch sử; FE tiếp tục
dùng preview local và metadata đang có. OpenAPI, AI DTO, Postman, schema DB và
migration giữ nguyên. Test dùng thư mục/DB/build riêng; không tác động IntelliJ.

Kiểm bytes PNG/JPEG nguyên vẹn, retry một file/một lần AI, không lưu TEXT hoặc
request bị từ chối/sai chủ phiên, giữ ảnh khi AI lỗi, giữ phiếu khi đĩa lỗi,
không thoát root và không để file tạm sau ghi thành công. Oracle live và object
storage không thuộc lần kiểm tra này.
