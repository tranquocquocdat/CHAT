# Cấu trúc BE theo mẫu SacomPay

```text
sacompay-chat-service/
├── pom.xml
└── src/main/
    ├── java/io/marketplace/services/chat/
    │   ├── ChatApplication.java
    │   ├── api/delegate/       # Implement interface do OpenAPI sinh
    │   ├── controller/         # Xử lý lỗi và advice HTTP
    │   ├── service/            # Điều phối chat, sửa phiếu, kết quả
    │   │   ├── transfer/       # Nghiệp vụ chuyển tiền
    │   │   ├── topup/          # Nghiệp vụ nạp điện thoại
    │   │   ├── client/         # HTTP AI, banking, kết quả giao dịch
    │   │   └── mock/           # Adapter dữ liệu mẫu
    │   ├── consumer/          # Chưa có consumer runtime
    │   ├── repository/        # JPA repository và transaction DB
    │   ├── entity/            # Entity, khóa chính, assigned ID
    │   ├── specification/     # Chưa cần JPA Specification
    │   ├── mapper/            # Map AI, response và đọc JSON lịch sử
    │   ├── model/             # Form, draft, model AI/nghiệp vụ
    │   ├── config/            # Spring, AI, JWT, JPA/OpenAPI
    │   ├── common/            # Constant, exception, context, filter, i18n
    │   └── utils/             # JSON, hash, chuẩn hóa dữ liệu
    └── resources/db/liquibase/changelog/
        ├── liquibase-changelog.xml
        └── 0001-initialize-schema.xml
```

OpenAPI vẫn lấy nguồn từ `src/main/resources/static/api.yaml`. Khi build, Maven
sinh controller/interface vào `io.marketplace.services.chat.api`, model vào
`io.marketplace.services.chat.model.api` trong `target/generated-sources/openapi`.
Không viết controller trùng endpoint; nghiệp vụ nằm trong delegate/service.

Để tránh trùng tên với model OpenAPI, model nội bộ dùng `BankInfo`,
`FundingAccount`, `FundingAccountOption`, `BeneficiaryChoice` và `TransferDraftState`.
Model API vẫn giữ `Bank`, `SourceAccount`, `SourceAccountOption`, `BeneficiaryOption`,
`TransferDraft`. Mapper dùng import ngắn; tên field JSON và schema API không đổi.

`0001-initialize-schema.xml` là toàn bộ changelog lịch sử đã có, được chuyển nguyên
byte; giữ `logicalFilePath="db/changelog/db.changelog-master.xml"`, ID, author và
checksum cũ. Các migration mới sau này tạo `0002-...xml` và include vào master mới.
Không tạo bảng customer audit vì không thuộc nghiệp vụ Chat hiện tại.

Ba lớp dưới `src/main/java/vn/sacompay/chat/persistence/migration` giữ nguyên để
Liquibase vẫn tìm được custom change đã ghi trong changeset. Đây là tương thích
migration, không phải package cho code runtime mới.

Build từ thư mục gốc repo:

```powershell
./scripts/mvn.ps1 clean verify
```

Trong IntelliJ, import lại `sacompay-chat-service/pom.xml` và chạy
`io.marketplace.services.chat.ChatApplication`. DB local, ảnh tạm còn lưu và cấu hình
IntelliJ cũ đã được chuyển sang module mới; đã kiểm tra checksum trước khi xóa dữ liệu cũ.
`target` được sinh lại bằng Maven trong module mới, không dùng bản build ở đường dẫn cũ.
