# Hash request và replay

Luồng hiện tại đi thẳng qua các class, không có annotation idempotency, Aspect, SpEL hoặc RequestReplay:

1. `api/request/ChatRequestConverter` chỉ đọc ba model MessageRequest, EditDraftRequest, UpdateDraftResultRequest. `ChatRequestConfiguration` đăng ký converter trước converter JSON mặc định; response và các model khác vẫn dùng converter của Spring. Không có body advice hay đọc lại stream.
2. Converter đọc JSON gốc trực tiếp từ stream, dùng InboundRequestJson bind model OpenAPI một lần, từ chối field lạ/ép kiểu và null tường minh trong request sửa phiếu. Với message, converter giữ chính object đã bind cùng hash JSON gốc trong InboundMessageContext. Spring chạy @Valid rồi mới gọi delegate/service, không bind lần thứ hai. MessageValidator kiểm quy tắc TEXT/IMAGE tại service. Mapper chặt chỉ dùng tại boundary này, không thay mapper AI/DB; ngôn ngữ lấy từ context/header.
   InboundRequestJson chỉ cấu hình/bind model; lỗi binding được converter chuyển thành HttpMessageNotReadableException chuẩn Spring. ApiExceptionHandler tập trung ánh xạ lỗi kiểu dữ liệu/field lạ/ảnh sang envelope và ngôn ngữ hiện tại.
3. ChatService gọi repository.replay trước khi gọi AI. Repository kiểm chủ phiên, trạng thái phiên, clientMessageId và hash. Có lượt COMPLETE thì trả response đã lưu; cùng ID khác nội dung trả 409.
4. Lượt mới vào repository.start trong transaction ngắn. Bước này kiểm lại replay dưới khóa phiên để bảo vệ hai request đến cùng lúc; unique key, attempt và base version vẫn được giữ.
5. Gọi AI ngoài transaction. repository.finish lưu response replay cùng tin nhắn/phiếu trước khi trả kết quả.

Hash chỉ dùng JSON gốc: thứ tự property không ảnh hưởng; thiếu field và field có null vẫn khác nhau. Header/default của DTO không được thêm vào hash. Thuật toán và hình dạng replay cũ giữ nguyên, không sửa dữ liệu khi đọc.

PATCH sửa phiếu và POST đồng bộ kết quả giữ hash/khóa/version riêng hiện có. Không đổi API, DB hay migration.

## Redis

Replay vẫn dùng Oracle, không dùng Redis hoặc distributed lock để khóa lượt. Cache hai tầng là phần riêng, mặc định tắt và chưa áp dụng vào nghiệp vụ. Hash không phụ thuộc loại storage; việc chuyển trạng thái retry sang Redis phải giữ kiểm quyền, chống trùng nguyên tử và tính nhất quán với dữ liệu đã commit.
