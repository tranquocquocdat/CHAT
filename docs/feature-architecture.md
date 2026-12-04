# Kiến trúc theo feature và intent

Base package giữ `io.marketplace.services.chat`. Generated API/model của Mobile, JSON, endpoint, bốn bảng và Liquibase không đổi.

```text
api/delegate/                 API do OpenAPI sinh và delegate nghiệp vụ
service/ChatService           Validation, nhận lượt/replay, ghi kết quả
orchestrator/                 Một lời gọi AI; resolver trả action từ response và phiếu DB
  ConversationHandlerRegistry Đăng ký/chọn business handler theo intent
  handler/                    Hai business handler cùng interface; DraftLifecycleHandler dùng chung
  intent/                     IntentContext của một lượt
client/ai/
  AiClient, AiHttpClient       Dựng request và gọi Azure qua HTTP
  request/                    UnderstandRequest
    component/                Object con của request
  response/                   UnderstandResponse
    component/                Object con của response
  mapper/                     Mapping request và projection theo intent
feature/
  transfer/service/          Processor và chọn người nhận theo ngữ cảnh
  transfer/model/            Form và trạng thái phiếu chuyển tiền
  transfer/dto/              TransferAiFields
  topup/service/              Processor nạp điện thoại
  topup/model/                Form, phiếu, catalog và hạn mức nạp
  topup/dto/                  TopupAiFields
client/banking/               Port BankInfoClient, BeneClient và BankingData
client/transaction/           Port tra cứu; response/ và response/component chứa DTO kết quả
service/validation/           Validation dùng chung, kể cả sửa form
entity/, repository/          Persistence, retry, fencing và khóa DB
mapper/, model/               JSON lưu trữ, response và model dùng chung
common/, config/, utils/      Cấu hình và hạ tầng chung
```

## Luồng một lượt

Dependency của service/handler/delegate/repository dùng field final và
`@RequiredArgsConstructor` khi chỉ cần gán tham số. `UnderstandRequestMapper` là
bean trong ClientConfiguration, lấy intents từ registry và được inject vào
AiClient. Repository inject DraftActions và TransactionTemplate sẵn có từ Spring
Boot, không tự tạo lại trong luồng request. Mapper thuần không có dependency như
AiResponseMapper giữ static. Constructor có kiểm tra cấu hình hoặc giá trị
`@Value` (JWT/filter/HTTP client/registry) được giữ tường minh; không đổi constructor
entity/DTO chỉ để thêm annotation.

`RequestContextFilter` là filter đầu vào duy nhất của Chat: đọc header, xác thực token qua `CustomerAuthenticator`, gắn customerId/ngôn ngữ vào context rồi gọi nghiệp vụ. `JwtCustomerAuthenticator` xác minh JWT ở runtime; authenticator giả chỉ nằm trong test. Context và locale được dọn/khôi phục trong finally, kể cả khi xác thực hoặc nghiệp vụ lỗi.

Service lấy `ContextUtils.customerId()` và `ContextUtils.language()`; MessageService lấy locale qua cùng utility. customerId chỉ lấy từ token đã xác minh, ngôn ngữ từ X-LanguageCode (mặc định vi). Context có hiệu lực trong request đồng bộ; công việc chạy nền phải nhận giá trị cần thiết qua tham số.

ContextUtils giữ một RequestContext cho request hiện tại; không còn UserContext hoặc timezone không dùng. Maven fmt tự sắp xếp và loại import thừa trong source viết tay. Helper TextValues chỉ phục vụ fixture nên nằm trong src/test.

Hash được tính khi đọc JSON gốc. ChatService gọi repository.replay rõ ràng trước khi xử lý; start/finish giữ kiểm tra đồng thời và ghi kết quả cùng transaction DB. Không dùng annotation/AOP idempotency. Xem [hash request và replay](request-fingerprint.md).

Runtime không chứa fixture hoặc adapter của banking-mock. SacomPay cung cấp implementation cho BankingData: tài khoản nguồn, người thụ hưởng, directory NAPAS, Name Inquiry và cấu hình nhà mạng/mệnh giá/phí. Adapter test nằm trong src/test. Xem [hướng dẫn bàn giao](sacompay-source-handoff.md).

Mọi lời gọi HTTP nghiệp vụ ra ngoài nằm dưới client theo dịch vụ. Request/response và mapper nằm trong client của dịch vụ tương ứng, không giữ bản sao ở ai/dto hoặc model/transaction. Các HTTP adapter banking-mock cũng nằm trong src/test/.../client/banking; service/mock chỉ giữ dữ liệu giả và facade fixture. Cấu hình bean/JWT vẫn ở config.

Delegate gọi ChatService. ChatService kiểm đầu vào và quyền, đọc replay hoặc ghi nhận lượt trong transaction ngắn. ConversationOrchestrator gọi AI một lần, giữ các nhánh lỗi/ảnh/an toàn, tìm handler theo intent. Handler chuyển tiền/nạp gọi processor hiện có. ChatService lưu kết quả trong transaction ngắn thứ hai; không giữ transaction qua HTTP.

Khi đang có phiếu và AI trả intent nghiệp vụ khác đã hỗ trợ, một thay đổi nghiệp vụ có thể mang relation=other vì không thuộc phiếu cũ. Orchestrator cho phép handler tạo phiếu mới và đóng phiếu trước; không mang số tiền/trường của phiếu cũ sang nghiệp vụ khác. Unknown, change_type=none và relation=other của cùng nghiệp vụ vẫn giữ phiếu hiện tại. Không suy intent bằng từ khóa hoặc gọi AI lại để đổi luồng.

PATCH sửa phiếu và POST result tiếp tục dùng service riêng, không đi AI. Các lựa chọn người nhận/mệnh giá vẫn dùng PATCH. Phiếu/lịch sử nằm ở DB, IntentContext chỉ tồn tại trong một lần gọi.

## Thêm intent

1. Dùng đúng intent ID trong catalog upstream; tạo handler dưới `orchestrator/handler` implement ConversationHandler và đăng ký `@Component`.
2. Viết processor/service, model và mapper cần thiết trong feature. `handle(IntentContext)` trả ProcessedTurn hiện có. Registry lỗi ngay nếu hai handler trùng intent.
3. AiClient lấy intent từ registry và bổ sung `unknown`. Chỉ đăng ký business handler khi tính năng đã triển khai đầy đủ; đây cũng là thao tác bật intent phía AI. Handler KEEP/CANCEL được inject trực tiếp, không tham gia registry. Switch 4 action trong orchestrator giữ cố định khi thêm intent nghiệp vụ.
4. Với tính năng có phiếu: khai báo draftType và mở rộng TaskType, schema OpenAPI, model/persistence tương ứng khi cần. Không coi việc thêm handler là đã tự hỗ trợ một loại phiếu mới trong Mobile/DB.

`draftType()` mặc định null dành cho intent không lập phiếu. Những intent này không bị chặn bởi relation=other/change_type=none của luồng bổ sung phiếu. Handler trả lời xen ngang phải giữ previousDraft và không đặt closeDraft nếu không có yêu cầu nghiệp vụ đóng phiếu.

## Điểm mở rộng Q&A

Hiện runtime chỉ đăng ký transfer.domestic và mobile.topup, cộng fallback unknown. Chưa bật faq.answer/account.inquiry, chưa thêm API hoặc câu trả lời giả.

Khi triển khai Q&A: thêm model typed cho faq_query/needs và các phần response thực sự dùng; thêm AnswerClient cùng request/response của `/internal/ai/v1/answer`; lấy passages từ nguồn được phép; kiểm grounding/citations và dữ liệu trước khi trả text. Sau đó mới đăng ký handler Q&A. Không gửi tự động tài khoản, danh bạ hay lịch sử tài chính sang AI chỉ vì có registry.

Intent không có phiếu chỉ cần kết quả text và snapshot phiếu đang mở hiện có. Nếu cần card/trích dẫn hoặc field mới cho Mobile, cập nhật OpenAPI, FE, Postman và SRS như một thay đổi contract riêng.

Không tạo tool engine, bộ context lưu RAM, provider mới hoặc thư mục nghiệp vụ rỗng. Cấu hình Azure, xác thực customerId, quyền sở hữu phiên và schema lỗi hiện tại được giữ nguyên.
