# SacomPay Chat Service

Java 21 / Spring Boot 4.1.1, JPA, Oracle và Liquibase. Controller/delegate/model sinh từ `src/main/resources/static/api.yaml`.

Luồng hiện có: chuyển tiền, nạp điện thoại qua text/ảnh, bổ sung/sửa phiếu, lịch sử/retry và đồng bộ kết quả chính thức. Chat không thực thi giao dịch hoặc MFA.

Build: `mvn clean verify`.

Đọc luồng theo thứ tự: `ChatApiDelegateImpl` → `ChatService` →
`ConversationOrchestrator` → handler/processor chuyển tiền hoặc nạp điện thoại →
`ChatRepository`. `AiClient` dựng request, `AiHttpClient` gọi Azure và nhận DTO
typed trực tiếp. Sửa phiếu và đồng bộ kết quả dùng service riêng, không qua AI.
Xem [sơ đồ và trách nhiệm từng phần](../docs/typed-chat-flow.md).

Mặc định profile `sacompay`. Cấu hình Oracle, Azure AI và JWT; cung cấp adapter `BankingData` cùng `TransactionResultClient` từ nền tảng. Không có dữ liệu giả hoặc token khách hàng điền sẵn trong runtime.

Xem [hướng dẫn đưa source vào SacomPay](../docs/sacompay-source-handoff.md) để biết các port, mapping bankNapasCode → mã ngân hàng nhà cung cấp, cấu hình và giới hạn tích hợp hiện tại.

Fixture, H2, token mẫu và catalog chỉ ở `src/test`; không đóng gói vào JAR production. React/banking-mock là công cụ kiểm thử riêng ngoài module BE.

Debug local trong IntelliJ: Reload Maven, chọn **SAMI Local Debug** rồi Debug. Nếu cấu hình chưa hiện, mở `src/test/java/io/marketplace/services/chat/LocalChatApplication.java` và chạy main. Launcher dùng profile `local,debug`, cổng `18080` và DB H2 memory riêng, không chiếm cổng/DB của BE đang chạy. Azure lấy URL/key từ biến môi trường hoặc `.local/ai-remote.env` riêng ở root repo; không chứa credential trong source. Dùng Postman base URL `http://127.0.0.1:18080` và token test hiện có. Khi không cấu hình BANKING_BASE_URL, dùng fixture nghiệp vụ trong test.

`ChatApplication` là entry point production: cần Oracle, adapter BankingData và JwtDecoder/issuer/JWK tin cậy. Không chuyển cấu hình production sang xác thực token giả để chạy local.

Không sửa hoặc xóa migration Liquibase đã áp dụng. Reload Maven và chạy `mvn clean compile` sau khi đổi source để tránh class cũ trong target.
