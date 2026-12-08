# Hai profile chạy: local và sacompay

| Profile | Cấu hình | Database | IntelliJ |
|---|---|---|---|
| local | src/test/resources/application-local.yml | H2 RAM, user sa, mật khẩu trống | SAMI Local |
| sacompay | src/main/resources/application-sacompay.yml | Oracle | SAMI SacomPay |

## Chạy local không cần environment variables

Reload Maven, dùng JDK 21 rồi chọn SAMI Local. Cổng mặc định 8080.
Có thể chạy trực tiếp LocalChatApplication trong src/test; không truyền profile thì
launcher chọn local. H2 tự tạo DB trong RAM; Liquibase tạo schema, dữ liệu mất khi JVM dừng.
Không phải đặt ORACLE_URL, AI_BASE_URL hay AI_INTERNAL_KEY trong Environment variables.

URL/key Azure thật nằm trong `.local/application-local-private.yml` đã được điền trên máy.
application-local.yml tự import file này từ working directory repo hoặc thư mục module.
File chứa cấu hình dạng chat.ai.azure.base-url/key và bị Git ignore; không được đóng vào JAR.
Không có AI mock runtime: test-only-key trong file chung chỉ là fallback cho test tự động;
file private ghi đè URL/key khi chạy trên máy hiện tại. Template ở docs/templates/application-local-private.example.yml.

Nếu tạo cấu hình IntelliJ thủ công:

- Main class: io.marketplace.services.chat.LocalChatApplication.
- Module: sacompay-chat-service, có test classpath.
- Program arguments: --spring.profiles.active=local --server.port=8080.
- Working directory: E:/IT-project/sami hoặc E:/IT-project/sami/sacompay-chat-service.

Không điền cả chuỗi --spring.profiles.active=local vào ô Active profiles; ô đó chỉ nhận local.

## Chạy SacomPay / Oracle

application-sacompay.yml chứa driver Oracle, URL/user/password theo cấu hình triển khai.
Khi debug độc lập chọn SAMI SacomPay (LocalChatApplication với profile sacompay):

```text
ORACLE_URL=jdbc:oracle:thin:@//<host>:1521/<serviceName>
ORACLE_USER=<schemaUser>
ORACLE_PASSWORD=<password>
```

Cấu hình debug vẫn dùng banking fixture, còn DB là Oracle thật. Khi tích hợp đầy đủ,
chạy ChatApplication với profile sacompay và các client nghiệp vụ thật từ dự án.
Không fallback sang H2 nếu Oracle không kết nối được. Chưa kiểm thử kết nối Oracle thật.

Liquibase Oracle dùng root db/liquibase/changelog/oracle/liquibase-changelog.xml;
local dùng root nâng cấp hiện có để tương thích dữ liệu H2. LIQUIBASE_CHANGELOG cho phép
chọn root phù hợp khi triển khai được duyệt.

## Tương thích cấu hình cũ

Profile h2 import local; profile oracle import sacompay. local/debug không được thêm
cùng sacompay nếu muốn tách cấu hình DB: LocalChatApplication chỉ tự thêm debug,
không tự thêm local khi bạn chọn sacompay. Adapter debug không tạo transaction thành công giả.
SAMI Local Debug cũ vẫn có thể chạy local ở cổng 18080. scripts/start-local.ps1 dùng local,
đọc key từ private YAML và đặt DB file riêng theo script.
