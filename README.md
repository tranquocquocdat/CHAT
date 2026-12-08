# SAMI ChatPay

Hai profile và cấu hình IntelliJ: [local / sacompay](docs/database-modes.md).

Migration schema Oracle mới: [hướng dẫn bàn giao SacomPay](docs/oracle-migration-handoff.md).

Cache service chuẩn bị sẵn, chưa áp dụng nghiệp vụ: [cách dùng](docs/cache-service.md).

Ranh giới kiểm tra dữ liệu khi tích hợp: [tin tưởng upstream typed](docs/trusted-upstream-cleanup.md).

Ngữ cảnh gọi AI: [luôn gửi đầy đủ có giới hạn](docs/ai-context-modes.md).

**Bản BE bàn giao:** xem [hướng dẫn tích hợp SacomPay](docs/sacompay-source-handoff.md).
Runtime mặc định dùng profile `sacompay` và Oracle. Danh tính lấy qua `ContextUtils`; SacomPay common xử lý xác thực. Bản độc lập dùng context giả tập trung, fixture/H2 nằm trong `src/test`.
React và banking-mock bên dưới là công cụ kiểm thử riêng, không thuộc JAR BE.

BE nằm trong **`sacompay-chat-service`**, package **`io.marketplace.services.chat`**.
Xem [cấu trúc dự án](docs/project-structure.md). IntelliJ import Maven từ
`sacompay-chat-service/pom.xml` và chạy `io.marketplace.services.chat.ChatApplication`.

Demo React → Java 21 / Spring Boot → AI Azure → phiếu kiểm tra cho hai chức năng:
**chuyển tiền** và **nạp điện thoại**. Chat quản lý phiên, phiếu, kiểm chứng,
lịch sử và retry. Chưa có giao dịch thật hoặc MFA.

Khi thiếu dữ liệu, khung chat liệt kê các ô cần bổ sung. Khi phiếu đủ điều kiện,
React tự mở màn xác nhận demo tương ứng. Phiếu chuyển tiền không hiện trong
chat; khách sửa thông tin ngay trên màn chuyển tiền. Nút xác
nhận chỉ xác nhận thông tin trên UI, không gửi lệnh chuyển tiền/nạp điện thoại.

Có thể bấm **mic** trong Sami để nói tiếng Việt, xem/sửa văn bản rồi bấm gửi.
Tính năng phụ thuộc SpeechRecognition của trình duyệt và quyền microphone;
xem [nhập giọng nói](docs/speech-input.md).

## Chạy local

BE dùng Spring Boot 4.1.1 và Java 21, build bằng dependency công khai.
Maven sinh controller, delegate và model từ `src/main/resources/static/api.yaml`;
cấu trúc POM và metadata theo mẫu service.
Xem [build và Swagger](docs/service-build.md).

Cần JDK 21, Maven 3.9+ và Node 22. Tạo file riêng `.local/ai-remote.env`:

```properties
AI_BASE_URL=https://ai-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io
AI_INTERNAL_KEY=<key riêng>
```

File này bị ignore. Trên máy hiện tại đã có cấu hình riêng; không cần điền key
vào source hay React.

```powershell
cd E:\IT-project\sami
cd frontend
npm.cmd ci
cd ..
powershell -ExecutionPolicy Bypass -File scripts/start-banking-demo.ps1
```

Mở **http://127.0.0.1:5173**. Chat chạy cổng 8080; banking mock chạy cổng 8092.
Account, Beneficiary, Bank Directory và Name Inquiry dùng dữ liệu demo qua HTTP.
`scripts/start-local.ps1` chạy với fixture trong Chat khi không bật banking HTTP.
Log và PID nằm trong `.local/`; dừng các tiến trình do script tạo:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1
```

Nếu debug bằng IntelliJ, Reload Maven và chọn **SAMI Local Debug**, hoặc chạy
main `LocalChatApplication` trong `src/test`. Launcher dùng profile `local,debug`,
cổng 18080 và H2 memory riêng. `ChatApplication` mặc định là production và cần
Oracle và adapter nghiệp vụ; xác thực do SacomPay common cung cấp. Key local được đọc từ file riêng ở root repo.
Chạy React riêng:

```powershell
cd frontend
npm.cmd run dev -- --host 127.0.0.1
```

## Luồng demo

1. Mở Sami, gửi “Chuyển mẹ tiền chợ”, rồi “500k”. Phiếu được bổ sung trong cùng
   phiên; tên chính thức lấy từ Name Inquiry.
2. Sửa ngân hàng, STK, số tiền, nội dung hoặc nguồn tiền trực tiếp trên form.
3. Thử “Nạp điện thoại cho 0981234567”, rồi “50k”; sửa mệnh giá/SĐT bằng form.
4. Gửi ảnh QR hoặc ảnh thông tin chuyển tiền/nạp điện thoại. Chat gửi nguyên ảnh
   cho AI; không giải mã QR hay fallback tại Chat. AI lỗi thì giữ nguyên phiếu.
5. Cuộn lên tải lịch sử; retry giữ nguyên `clientMessageId` và payload.

POST gửi tin trả response thống nhất:

```json
{
  "chatId": "...",
  "messages": [
    {"messageId": "65edf0d2-00a0-4606-87f9-b2bbe8b8edcf", "role": "USER", "text": "500k", "draft": null},
    {"messageId": "...", "role": "SAMI", "text": "Bạn kiểm tra lại phiếu chuyển tiền.", "draft": {"taskType": "transfer.domestic"}}
  ]
}
```

Ví dụ chỉ minh họa cấu trúc; schema đầy đủ ở
[OpenAPI](contracts/chat-service.openapi.json). Mỗi tin còn có createdAt.
Request clientMessageId là UUID chuẩn viết thường; USER.messageId bằng UUID đó,
response bỏ clientMessageId. Xem [định danh tin](docs/user-message-id.md).
Tin Sami chứa **draft object hoặc null**; FE render text và lựa chọn theo taskType,
form sửa nằm trên màn nghiệp vụ. Không có blocks, phase hoặc active_draft.

## Cấu hình và dữ liệu

| File | Mục đích |
| --- | --- |
| `src/main/resources/application.yml` | Cấu hình chung, mặc định profile sacompay và AI Azure |
| `src/main/resources/application-sacompay.yml` | Oracle qua ORACLE_URL/ORACLE_USER/ORACLE_PASSWORD |
| `src/test/resources/application-local.yml` | H2 và fixture dành cho kiểm thử local |
| `src/test/resources/application-debug.yml` | Cổng 18080 và H2 memory riêng cho IntelliJ |

DB nghiệp vụ dùng Spring Data JPA; Liquibase migration, Hibernate chỉ validate.
Bốn bảng là `chat_session`, `chat_message`, `chat_turn`, `transfer_draft`.
Local test dùng H2; runtime bàn giao dùng Oracle. Chưa có kết quả kiểm thử
Oracle của lần refactor này. Không Redis/distributed lock; DB quản lý lượt đang
xử lý và chống ghi trùng.

Azure được gọi qua `AiHttpClient` và API nghiệp vụ `/internal/ai/v1/understand`,
nhận/trả DTO typed trực tiếp, không cần lớp bọc Spring AI.
`main` chỉ dùng Azure. Bản có Ollama được lưu riêng ở nhánh `feature/ollama-support`.
Xem [cấu hình AI](docs/ai-providers.md).

## Postman và kiểm tra

Import [collection chính](postman/SAMI-ChatPay.postman_collection.json) và
environment local trong [thư mục Postman](postman/README.md). Các folder có số thứ
tự; mỗi folder mở phiên riêng. Collection nạp điện thoại và AI Azure direct cũng
đã tách riêng. Environment có key tại máy này nằm trong thư mục postman và bị
ignore; template chia sẻ nằm ở `postman/templates/`.

```powershell
powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 verify
cd frontend
npm.cmd test -- --run
npm.cmd run build
cd ..
node scripts/remote-ai-smoke.mjs
node scripts/topup-smoke.mjs
```

Hai smoke cuối cần demo đang chạy và AI truy cập được. Kết quả thực tế được ghi
trong [verification](docs/verification.md).

Đọc thêm: [luồng source và mapper](docs/typed-chat-flow.md),
[contract FE/BE](docs/team-contract.md), [database](docs/database-liquibase.md),
[banking mock](docs/banking-mock.md), [API/model AI](docs/ai-api-models.md).
