# Gọi trực tiếp SAMI AI Azure

Import [SAMI-AI-Azure.postman_collection.json](SAMI-AI-Azure.postman_collection.json)
và file local **`postman/SAMI-AI-Azure.postman_environment.json`**. Chọn environment
**SAMI AI Azure - Ready**. File này chứa key và bị Git ignore. Không dùng environment
Chat local/remote cho collection AI.

Nếu chưa có file ready, cấu hình `AI_INTERNAL_KEY` qua môi trường hoặc
`.local/ai-remote.env`, rồi chạy:

```powershell
node scripts/generate-ai-postman.mjs
```

Generator tự ghi một file ready có key, không in key ra log. Nếu nguồn key tạm
thời mất, nó giữ file ready hiện có; không ghi đè key bằng chuỗi rỗng.
[Template chia sẻ](templates/SAMI-AI-Azure.postman_environment.template.json) luôn
có key trống. Không commit hoặc chia sẻ file ready. Các bản `.private` trùng lặp
không phải file chuẩn để import.

Chạy lần lượt **01–12** hoặc Run collection một iteration. Pre-request sinh
request ID, turn ID và image ID mỗi lần Send. Mỗi request độc lập, không cần
Chat Java, React hoặc banking mock và không ghi phiếu vào DB Chat.

| Request | Nội dung |
| --- | --- |
| 01 | Health không cần key |
| 02–03 | Text chuyển tiền và “500k” với task_state thiếu số tiền |
| 04 | Text nạp 50k cho số 0981234567 |
| 05–06 | Answer có/không có passage đủ thông tin |
| 07–08 | Summarize history/handoff từ dữ liệu giả |
| 09 | Ảnh QR có số tiền |
| 10 | Ảnh QR chưa có số tiền |
| 11 | Ảnh chữ chuyển tiền |
| 12 | Ảnh chữ nạp điện thoại |

Ảnh gửi chỉ có `image_id`, `media_type`, `data_base64`; không gửi QR đã giải mã.
Azure trả QR qua `image.qr_status="qr_decoded"` và `image.qr_transfer`. `fields`
có thể rỗng trong trường hợp QR. Ảnh chữ trả ứng viên `from="image"`, với evidence
nằm trong `image.description`. Đây là dữ liệu đầu vào để Chat kiểm chứng và
lookup; AI không cung cấp tên người nhận chính thức thay cho banking mock.

Ngày 26/11/2026 đã chạy toàn bộ collection bằng Newman 6.2.1: **12 request,
49 assertion, 0 failure**, tất cả HTTP 200, khoảng 37 giây. Bốn request ảnh dùng
đúng ba field không có `qr`; Azure tự giải mã hai QR và trả ứng viên ảnh chữ
chuyển tiền/nạp đúng fixture. Đây là kiểm tra có giới hạn trên dữ liệu demo,
không phải số đo chất lượng ảnh chung hoặc kiểm thử toàn luồng Chat Java.

Runtime Chat chỉ gọi `/understand`. Các request `/answer` và `/summarize` trong
collection này là công cụ kiểm tra AI độc lập. Dữ liệu phí/passages/turns là giả;
không phải biểu phí ngân hàng hoặc thao tác bàn giao thực tế.
