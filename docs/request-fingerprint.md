# Hash request và replay

Luồng hiện tại đi thẳng qua các class, không có annotation idempotency, Aspect, SpEL hoặc RequestReplay:

1. InboundMessageDeserializer kiểm JSON gốc, bind MessageRequest do OpenAPI sinh và tính SHA-256 bằng CanonicalPayload.
2. StrictMessageBodyAdvice gắn ngôn ngữ từ header, kiểm request và truyền InboundMessage (request + hash) sang service. Body gốc được giữ để generated binding đọc tiếp.
3. ChatService gọi repository.replay trước khi gọi AI. Repository kiểm chủ phiên, trạng thái phiên, clientMessageId và hash. Có lượt COMPLETE thì trả response đã lưu; cùng ID khác nội dung trả 409.
4. Lượt mới vào repository.start trong transaction ngắn. Bước này kiểm lại replay dưới khóa phiên để bảo vệ hai request đến cùng lúc; unique key, attempt và base version vẫn được giữ.
5. Gọi AI ngoài transaction. repository.finish lưu response replay cùng tin nhắn/phiếu trước khi trả kết quả.

Hash chỉ dùng JSON gốc: thứ tự property không ảnh hưởng; thiếu field và field có null vẫn khác nhau. Header/default của DTO không được thêm vào hash. Thuật toán và hình dạng replay cũ giữ nguyên, không sửa dữ liệu khi đọc.

PATCH sửa phiếu và POST đồng bộ kết quả giữ hash/khóa/version riêng hiện có. Không đổi API, DB hay migration.

## Redis

Hiện vẫn dùng Oracle, không có Redis hoặc distributed lock. Hash không phụ thuộc loại storage. Chỉ tách cache/port khi có nhu cầu thực tế; việc chuyển trạng thái retry sang Redis phải giữ kiểm quyền, chống trùng nguyên tử và tính nhất quán với dữ liệu đã commit.
