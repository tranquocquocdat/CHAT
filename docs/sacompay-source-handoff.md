# Bàn giao source vào SacomPay

Module: `sacompay-chat-service`, base package `io.marketplace.services.chat`, Java 21/Spring Boot 4.1.1. OpenAPI là `src/main/resources/static/api.yaml`; generated source không commit. Giữ JPA, Liquibase và schema lỗi chuẩn.

Client AI dùng `client/ai/request`, `response`, `mapper`; component nằm trong request/response tương ứng. DTO kết quả giao dịch ở `client/transaction/response` và `response/component`. Không giữ bản sao DTO ở package cũ. Replay gọi trực tiếp trong ChatService, không dùng annotation/AOP; xem [luồng hash/replay](request-fingerprint.md).

## Thành phần production

- `src/main`: Chat, intent registry, AI Azure, transfer/topup, persistence, xác thực JWT và các port tích hợp.
- `src/test`: dữ liệu giả, HTTP adapter của banking-mock, H2, token cố định và catalog test. Không đưa các phần này vào JAR runtime.
- React và `banking-mock` giữ riêng ngoài module BE để kiểm thử. API `/sami/v1/demo/catalog` chỉ có ở test controller, không nằm trong OpenAPI production.
- Không còn nhánh `DEMO-*` tự tạo kết quả thành công hoặc field `simulated` trong response mới. Lịch sử cũ vẫn đọc được, không ghi lại DB khi đọc.
- Không dùng mệnh giá/phí/số dư/tài khoản nguồn giả làm fallback. Thiếu cấu hình hoặc adapter phải báo thiếu dịch vụ/cấu hình.

## Những adapter cần nối vào nền tảng

| Port/bean | Dữ liệu và trách nhiệm |
|---|---|
| `BankInfoClient` | Tài khoản nguồn của customerId đã xác thực, ref/display và số dư khả dụng. Interface nội bộ, không giả định endpoint private. |
| `BeneClient` | Danh sách người thụ hưởng của đúng customerId. |
| `BankingData` | Facade cho nguồn tiền/Bene, đối chiếu ngân hàng chính xác, Name Inquiry, hạn mức, cấu hình nạp và nhà mạng. Cần cung cấp bean từ adapter SacomPay. Không có fixture runtime thay thế khi bean thiếu. |
| `BankingData.bankByNapasCode` | Tìm chính xác `bankNapasCode` trong danh mục SacomPay. Trả `BankInfo.code` là mã nhà cung cấp dùng cho Name Inquiry/luồng nghiệp vụ, cùng tên ngân hàng. Không suy từ tên/alias. Không thấy/hết hỗ trợ thì null. |
| `BankingData.lookup` | Tra tên chính thức bằng mã ngân hàng nhà cung cấp + STK, không dùng tên AI làm tên chính thức. |
| `BankingData.mobileProvider` | Xác định nhà mạng qua dịch vụ nạp, có hỗ trợ chuyển mạng giữ số nếu nền tảng cung cấp. Không suy từ bảng đầu số giả lập. |
| `TransactionResultClient` | Tra cứu giao dịch bằng taskType và transactionId, trả chủ giao dịch, chi tiết đã thực thi, status và thời gian chính thức để Chat đối chiếu. Bắt buộc đăng ký bean adapter; thiếu adapter thì BE không khởi động. |
| `JwtDecoder` | Có thể dùng bean từ starter SacomPay; nếu không, cấu hình issuer/JWK tin cậy. Owner là claim customerId mặc định, không nhận từ body/header client. |

Endpoint/header/chữ ký của dịch vụ private chưa được cung cấp, nên source giữ port typed để bạn nối client có sẵn, không dùng đường dẫn `/mock/banking/v1` làm API thật. Không thể khẳng định kết nối production đã chạy trước khi nối các adapter này.

## Ngân hàng từ AI

Căn cứ [AI Service API phiên bản 9](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2524020838): `bank_resolutions[].bankCode` là NAPAS sáu chữ số hoặc null. Code đã có DTO resolution/evidence, giữ số 0 đầu, chỉ chấp nhận một nhóm `resolved` gắn đúng tài khoản. Không dùng `fields.bank`/`qr_transfer.bank_bin` làm fallback khi phân giải thất bại. Nhiều nhóm, mơ hồ hoặc không khớp tài khoản thì yêu cầu bổ sung; không ghép chéo ngân hàng/STK.

AI chỉ phân giải mã NAPAS; adapter SacomPay vẫn phải map sang mã nhà cung cấp và Name Inquiry theo contract. Việc này không phải suy luận tên ngân hàng của Chat.

## Cấu hình và build

Mặc định profile `sacompay`, Oracle. Cung cấp `ORACLE_URL`, `ORACLE_USER`, `ORACLE_PASSWORD`, `AI_BASE_URL`, `AI_INTERNAL_KEY`, `JWT_ISSUER_URI` và `JWT_JWK_SET_URI`/decoder của nền tảng. Không hardcode credential hoặc dùng token test ở runtime.

```powershell
mvn -f sacompay-chat-service/pom.xml clean verify
```

Để chạy production, phải có adapter `BankingData` và các phụ thuộc thật; thiếu chúng thì ứng dụng không được âm thầm chạy với fixture. Chữ ký request, timestamp/nonce và trusted proxy cần nối theo starter/gateway SacomPay. Chat không tự thực thi tiền hoặc MFA.

Harness kiểm thử chỉ chạy với test classpath:

`scripts/start-local.ps1` build và chạy test classpath cùng React; `compose.yaml` dùng `Dockerfile.test` riêng. Không triển khai image test vào production. Dockerfile mặc định chỉ đóng gói JAR production. Kết quả giao dịch trong harness cũng cần TransactionResultClient phù hợp; Chat không tự tạo kết quả thành công.

```powershell
mvn -f sacompay-chat-service/pom.xml test-compile spring-boot:run "-Dspring-boot.run.useTestClasspath=true" "-Dspring-boot.run.profiles=local"
```

Maven-generated controller/model được sinh lại khi compile. Không sửa các changelog đã áp dụng hoặc xóa class migration lịch sử `vn.sacompay...`; chúng còn cần để mở dữ liệu cũ. Sao lưu DB và đối chiếu Oracle thực trước khi triển khai.
