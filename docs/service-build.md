# Build service theo cấu trúc mẫu Sacombank

Project dùng thư viện công khai để build độc lập, không cần source, credential
hoặc repository nội bộ. Đây là bản thay thế cho cách build và tài liệu API;
không mô phỏng các chức năng bảo mật/đăng ký dịch vụ của starter nội bộ.

## POM

| Thành phần | Cấu hình |
| --- | --- |
| Parent | `spring-boot-starter-parent:4.1.1` |
| Java | 21 |
| Maven coordinates | `io.marketplace.services:chat-service:0.1.0` |
| Packaging/name | `jar` / `SAMI Chat Service` |
| AI | Spring AI BOM `2.0.3`, `spring-ai-model` |
| Web/API docs | Boot WebMVC, springdoc WebMVC UI `3.1.1` |
| JSON | Jackson 3 do Boot quản lý; annotation dùng package chính thức `com.fasterxml.jackson.annotation` |
| Persistence | Boot Data JPA + Liquibase starter; JDBC Oracle do Boot quản lý |
| Local DB | H2 `2.3.232`, giữ phiên bản demo cũ |
| Build plugins | Compiler `3.16.0`, Source `3.4.0`, Boot repackage, Surefire và format check |

H2 `2.4.240` từ BOM gây lỗi check constraint với connection đã đóng trong test
migration hiện hành; giữ `2.3.232` để bảo toàn đường chạy local và DB cũ. Không
thay các changelog đã áp dụng để né lỗi dependency. Oracle vẫn cần kiểm thử trên
môi trường Oracle thực tế khi tích hợp.

Không thêm Kafka, Netty, ModelMapper hoặc MapStruct khi code chưa dùng. Các
phiên bản Spring/Jackson/Hibernate/validator được lấy từ Boot BOM. Không chép
các override lặp của mẫu. Chưa có cơ sở để giả lập auto-configuration của
`sacompay-marketplace-starter`, nên không đưa dependency/profile rỗng cho nó.

Giữ version artifact `0.1.0` và tên jar để các script local/Docker tiếp tục
hoạt động. Package Java vẫn là `vn.sacompay.chat`.

## OpenAPI từ controller/DTO

Thay cơ chế đọc JSON rồi ghi đè toàn bộ OpenAPI. Springdoc đọc route, DTO và
annotation trong Java; DTO wire khai báo `@JsonProperty` tường minh cho các
trường snake_case. `InboundMessage` và `payloadHash` là chi tiết nội bộ, request
Swagger hiển thị `MessageRequest`. Hai loại phiếu dùng `oneOf` và discriminator
`task_type`. Response lỗi và các mã thành công được khai báo tại controller.

`OpenApiConfiguration` chỉ cấu hình metadata, bearer scheme và nhóm API.
`OpenApiNullability` chuẩn hóa annotation nullable trên reference/union thành
`anyOf` hợp lệ cho OpenAPI 3.1. Hai loại phiếu có `task_type` khác nhau; union
đặt trên `ChatMessage.draft` để tránh vòng tham chiếu `oneOf`/`allOf`.
Các thuộc tính giống mẫu được đặt trong POM:

```xml
<api.name>SAMI Chat Service</api.name>
<api.groupName>Platform Services</api.groupName>
<api.iconName>chat</api.iconName>
<api.tags>chat-service,Platform</api.tags>
<is.api>true</is.api>
<api.version>1.0.0</api.version>
```

Maven chỉ filter `META-INF/sami-api.properties` bằng delimiter `@...@`; không
filter YAML hoặc chèn secret vào artifact. `api.name`/`api.version` thành
title/version; nhóm/icon/tags/is-api thành các extension `x-api-*` và `x-is-api`
trong `info`. Chúng là metadata tài liệu, không tự đăng ký vào gateway nội bộ.

- Swagger UI: `http://127.0.0.1:8080/swagger-ui/index.html`
- OpenAPI JSON/YAML: `/v3/api-docs`, `/v3/api-docs.yaml`
- Nhóm Chat: `/v3/api-docs/chat-service`

`contracts/chat-service.openapi.json` là snapshot xuất từ ứng dụng, không còn
được nạp vào runtime. Khi sửa endpoint/DTO, build và chạy BE rồi xuất lại:

```powershell
node scripts/export-chat-openapi.mjs
```

Có thể đặt `CHAT_BASE_URL` để xuất từ một cổng khác. Script
`generate-contracts.mjs` chỉ còn sinh contract/fixture AI, không ghi đè Chat spec.
Postman Chat hiện có tiếp tục gọi cùng endpoint và payload.

## Build và chạy

```powershell
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 clean verify
```

Kết quả: `chat-service/target/chat-service-0.1.0.jar` và jar sources tương ứng.
Sau khi đổi POM, reload Maven trong IntelliJ và chọn JDK 21. Chạy main class
`vn.sacompay.chat.ChatApplication` như trước, profile local mặc định. Maven
`process-resources`/`compile` phải chạy để sinh metadata nếu IDE chưa filter
resource. Không cần cung cấp cấu hình dịch vụ thật để chạy demo.

Khi compiler của IDE đang dùng `target`, có thể build tách output:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 verify '-Dservice.build.directory=E:/IT-project/sami/.local/public-build-target'
```

Boot 4/Jackson 3 giữ nguyên payload nghiệp vụ. Adapter nhận request vẫn kiểm
kiểu chặt; cách đọc JSON lịch sử cũ chỉ nằm ở `StoredChatJson`. Hai client
BankInfo/Bene, cơ chế replay và bốn bảng không đổi trong lần chuyển nền tảng.
