# Build service theo OpenAPI-first

Nguồn chính là `sacompay-chat-service/src/main/resources/static/api.yaml`. Maven đọc YAML
để sinh Java, giống luồng Identity đã chốt. Không sinh contract ngược từ code.

## Build

Trong thư mục chứa POM:

```powershell
cd chat-service
mvn clean compile
```

Hoặc từ gốc repo, dùng Maven wrapper hiện có:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 clean compile
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 clean verify
```

`generate-sources` chạy trước `compile`; không cần gọi generator bằng tay.
`package`/`verify` tạo thêm executable JAR và sources JAR trong `target`.

## File đầu vào và code sinh ra

POM dùng `openapi-generator-maven-plugin:7.26.0`, generator `spring`, library
`spring-boot`, `delegatePattern=true`, `useSpringBoot4=true`, `useJackson3=true`.
Không khai báo `templateDirectory`: bộ template công khai đã đủ, không cần
source/template riêng của Sacombank.

```text
src/main/resources/static/api.yaml
  → target/generated-sources/openapi/src/main/java/
      io/marketplace/services/chat/api/
        ChatApi.java
        ChatApiController.java
        ChatApiDelegate.java
        DemoApi.java / DemoApiController.java / DemoApiDelegate.java
        ApiUtil.java
      io/marketplace/services/chat/model/api/
        MessageRequest.java / ImageInput.java / DraftChanges.java
        OpenChatResponse.java / SendResponse.java / HistoryPage.java
        ChatMessage.java / DraftView.java / TransferDraft.java / TopupDraft.java
        ErrorResponse.java / DemoCatalog.java / các model con
  → target/classes/io/marketplace/services/chat/...
```

Các controller sinh ra là controller thực sự nhận request. Hai controller viết
 tay cũ đã được bỏ để không trùng route. Không sửa hoặc commit file trong `target`.

## Nghiệp vụ viết ở đâu

### Dữ liệu upstream

Chat tin tưởng contract AI và banking: bind vào model typed, không dò lại evidence/OCR,
không parse lại số tiền AI đã trích xuất và không kiểm định dạng từng field ngân hàng.
Vẫn xử lý HTTP lỗi/timeout, JSON không đọc được, đối chiếu requestId AI và tài khoản
của kết quả tra tên. Nhiều giá trị AI khác nhau vẫn cần khách làm rõ.
Form giữ trách nhiệm xác định ô thiếu, tên chính thức, phí, số dư và hạn mức;
quyền truy cập phiên và retry không thay đổi.

- `api/delegate/ChatApiDelegateImpl`: mở phiên, gửi tin, lịch sử và đóng phiên.
- `api/delegate/DemoApiDelegateImpl`: catalog demo, giữ `Cache-Control: no-store`.
- Service/repository trả trực tiếp `generated.model.OpenChatResponse`,
  `SendResponse`, `HistoryPage`, `ChatMessage` và các model phiếu/kết quả từ OpenAPI.
- `api/ChatResponses`: gán dữ liệu nghiệp vụ đã kiểm chứng vào model generated
  một lần. Không có DTO response trung gian hoặc `ApiResponseMapper`.
- `api/request/ChatRequestConverter`: đọc JSON gốc, bind model sinh tự động một lần
  qua InboundRequestJson và giữ payload hash theo request. Spring chạy @Valid trên
  model converter trả về; không đọc lại body. ChatRequestConfiguration chỉ áp dụng
  converter này cho ba request Chat, không thay converter response hoặc client AI.
  JSON gốc không bị ghi vào schema/response và không được lưu thêm vào DB.

Phân biệt field bị bỏ qua với field `null` là bắt buộc để phát hiện retry cùng ID
nhưng khác payload. Không băm lại DTO sau khi generator đã chuẩn hóa giá trị.
`MessageValidator.validateFields` kiểm quy tắc nghiệp vụ ở service sau bind/@Valid; ảnh vẫn
được kiểm nội dung một lần tại service, không có giải mã QR hoặc fallback.

Request, response và snapshot trả Mobile dùng trực tiếp `generated.model`.
Không định nghĩa lại `MessageRequest`, `ImageInput`, `DraftChanges`,
`EditDraftRequest` hoặc `UpdateDraftResultRequest`. Delegate chuyển request thẳng
vào service, không dùng `convertValue` qua DTO trung gian.
`api/request` chỉ giữ wrapper `InboundMessage` (model generated + payload hash)
và bộ kiểm JSON/hash cho retry. `StoredChatJson` vẫn chuẩn hóa JSON lịch sử
cũ khi đọc, không ghi lại DB. JPA entity, bốn bảng và logic chuyển/nạp giữ riêng.

YAML dùng OpenAPI 3.1 để biểu diễn chính xác các ô `null` và hai loại phiếu. POM
có một schema mapping cho wrapper `ChatMessage_draft` sang interface `DraftView`
cũng được sinh từ YAML, tránh generator gộp trường chuyển tiền/nạp điện thoại
thành một model. Annotation trong YAML giữ `draft: null` nhưng vẫn bỏ các key
optional null khác của message. Test đối chiếu JSON bảo vệ hình dạng này.

## Swagger và bản JSON

Sau khi chạy BE:

- Swagger UI: `http://127.0.0.1:8080/swagger-ui/index.html`
- YAML đóng gói: `http://127.0.0.1:8080/api.yaml`

Swagger UI đọc `/api.yaml` trực tiếp. `/v3/api-docs` chỉ là tài liệu introspection
của springdoc; không phải nguồn để sinh code. Group URL cũ
`/v3/api-docs/chat-service` không còn được dùng.

Cập nhật JSON snapshot cho công cụ ngoài từ gốc repo:

```powershell
node scripts/export-chat-openapi.mjs
```

Script đọc trực tiếp YAML bằng thư viện `yaml` trong devDependencies của frontend,
ghi `contracts/chat-service.openapi.json`; không cần BE đang chạy. Chạy
`npm ci --prefix frontend` trước nếu chưa cài công cụ frontend. Parser này không
được đưa vào bundle React hoặc dependency Java. Đọc raw YAML giữ đúng union/null
của OpenAPI 3.1, không dùng bản đã được Java generator chuẩn hóa.
Không sửa snapshot JSON để thay API: sửa YAML rồi build và export lại.
Postman hiện có giữ nguyên URL, payload và thứ tự gọi.

## Nền tảng và IDE

Dùng Java 21, Boot 4.1.1, springdoc 3.1.1 và Jackson 3 bằng
dependency công khai. H2 local giữ 2.3.232 vì 2.4.240 gây lỗi closed-session
constraint trong test migration cũ; Oracle/JPA/Liquibase vẫn theo cấu hình hiện
có. Chưa kiểm chứng trên Oracle thật trong lần chuyển build này.

Metadata `api.*` trong POM giữ vai trò nhãn service; `info`, route và schema trong
YAML là contract công khai. Không có starter bảo mật/đăng ký gateway nội bộ và
không thêm Kafka/Netty/ModelMapper khi source chưa dùng.

Reload Maven trong IntelliJ sau khi đổi POM, chọn JDK 21. `ChatApplication` là
entry point tích hợp, cần Oracle và adapter nghiệp vụ; xác thực dùng SacomPay common, danh tính truy cập qua ContextUtils. Debug local bằng
**SAMI Local Debug** hoặc main `LocalChatApplication` trong `src/test`; launcher
dùng profile `local,debug`, cổng 18080 và H2 memory riêng. Nếu IDE chưa nhận
generated source, chạy `mvn clean test-compile` rồi Reload Maven. Không tạo Java
thủ công trong thư mục output để chữa lỗi compile.

AI Service cung cấp API nghiệp vụ HTTP. `AiHttpClient` nhận `UnderstandRequest`
và trả `UnderstandResponse` trực tiếp bằng Spring `RestClient`. URL/key/timeout
được đọc từ `chat.ai.azure` và `chat.ai.timeout-ms` khi tạo bean trong
`ClientConfiguration`. Không thêm dependency hoặc proxy `@HttpExchange`.

`SimpleClientHttpRequestFactory` đặt timeout kết nối 3 giây và timeout đọc theo
cấu hình. Timeout đọc áp dụng cả khi đang nhận body, tính cho mỗi lần chờ đọc;
không phải giới hạn tổng thời gian của toàn bộ lời gọi. HTTP/JSON lỗi giữ mã
AI hiện có; không tự retry hoặc đổi provider. JSON converter riêng giữ quy tắc
typed/field theo intent và hỗ trợ upstream thiếu Content-Type, không sửa mapper
của Mobile hoặc JSON lưu DB. Không dùng lớp bọc model của Spring AI.

Khi IDE đang compile `target`, có thể kiểm tra bằng output riêng:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 clean verify '-Dservice.build.directory=E:/IT-project/sami/.local/openapi-first-target'
```

## IntelliJ: lỗi `${ORACLE_URL}` khi debug local

Nếu log ghi profile mặc định sacompay và OracleDriver không nhận `${ORACLE_URL}`,
bạn đang chạy ChatApplication mà chưa cấu hình Oracle. Chọn cấu hình SAMI Local Debug,
hoặc Debug main LocalChatApplication ở src/test; dùng JDK 21 và test classpath.
Launcher này bật local,debug, dùng H2 memory và cổng 18080 mặc định. AI key đọc từ
.local/ai-remote.env bị ignore. Reload Maven và chạy test-compile nếu IDE chưa nhận test/generated classes.

DebugTransactionConfiguration chỉ nằm trong src/test và profile debug; nó cho phép
khởi động khi chưa có TransactionResultClient thật. API đồng bộ kết quả sẽ trả
RESULT_LOOKUP_UNAVAILABLE, không tạo kết quả thành công giả. JAR tích hợp vẫn yêu cầu
Oracle và các client nghiệp vụ thật. scripts/start-local.ps1 dùng cùng launcher,
nhưng đặt cổng 8080 và DB local riêng theo cấu hình script.

Chọn DB rõ ràng bằng profile h2 hoặc oracle: xem [hai mode DB](database-modes.md).
SAMI H2/SAMI Oracle dùng cổng 8080; SAMI Local Debug cũ vẫn mặc định cổng 18080.

Cấu hình khuyến nghị mới: [local / sacompay](database-modes.md). Chọn SAMI Local để chạy H2 + Azure từ private YAML, không phải set env. SAMI SacomPay dùng Oracle.
