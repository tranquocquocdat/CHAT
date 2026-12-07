# Cấu trúc BE theo mẫu SacomPay

```text
sacompay-chat-service/
├── pom.xml
└── src/main/
    ├── java/io/marketplace/services/chat/
    │   ├── ChatApplication.java
    │   ├── api/delegate/       # Implement interface do OpenAPI sinh
    │   ├── service/            # Chat, sửa phiếu, đồng bộ kết quả
    │   ├── orchestrator/       # Gọi AI, resolver, registry và switch 4 action
    │   │   ├── handler/        # Handler chuyển tiền, nạp và giữ/hủy phiếu
    │   │   └── intent/         # Context của một lượt
    │   ├── feature/
    │   │   ├── transfer/       # Processor, Updater, ReplyComposer, State, AiFields
    │   │   │   └── support/    # BeneficiaryOptions
    │   │   └── topup/          # Processor, Updater, ReplyComposer, State, AiFields
    │   ├── client/             # AI, banking, kết quả giao dịch và lưu file
    │   │   ├── banking/        # BankInfoClient, BeneClient, BankingData
    │   │   │   └── response/   # DTO banking, TopupCatalog, TopupLimits
    │   │   └── storage/        # ImageStorageClient, LocalImageStorageClient
    │   ├── repository/        # JPA repository và transaction DB
    │   ├── entity/            # Entity, khóa chính, assigned ID
    │   ├── mapper/            # Response và đọc JSON lịch sử
    │   ├── feature/shared/    # TaskDraft, DraftProgress, ProcessedTurn
    │   ├── config/            # Spring, AI, JWT, JPA/OpenAPI
    │   ├── common/            # Constant, exception, context, filter, i18n
    │   │   ├── exception/     # ErrorCode, ApiExceptionHandler, ErrorResponses và exception
    │   │   └── request/       # StrictMessageBodyAdvice, StrictLifecycleBodyAdvice và inbound context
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
`FundingAccount`, `FundingAccountOption`, `TransferDraftState`.
Model API vẫn giữ `Bank`, `SourceAccount`, `BeneficiaryOption`, `TransferDraft`,
`TopupDraft`. Mapper AI nằm ở `client/ai/mapper`, DTO AI có request/response và
component riêng. Mapper dùng import ngắn; tên field JSON và schema API không đổi.

BankInfo, FundingAccount và FundingAccountOption được gom vào client/banking/response.
BeneficiaryOption dùng trực tiếp model OpenAPI; model gốc chỉ giữ ba kiểu
workflow dùng chung. Việc chuyển package không đổi dữ liệu snapshot đang lưu.

Không tạo package placeholder consumer/specification khi chưa có chức năng.
Constant tên field JSON AI được gom trong AiContract; không có AiJsonField riêng.
Fixture và adapter banking-mock chỉ nằm trong src/test, không đóng gói runtime.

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

Trong IntelliJ, import `sacompay-chat-service/pom.xml`. Debug local bằng
`LocalChatApplication` trong src/test hoặc cấu hình SAMI Local Debug.
`ChatApplication` là entry point production, cần Oracle, JWT và các adapter
nghiệp vụ thực. Sau khi đổi package, Rebuild/clean target khi đã dừng phiên debug
đang dùng target để tránh class cũ; không sửa file sinh tự động trong target.
