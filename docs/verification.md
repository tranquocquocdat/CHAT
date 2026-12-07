# Verification record

## 2026-12-05: gom model theo trách nhiệm

- Chuyển BankInfo, FundingAccount, FundingAccountOption sang model/banking; BeneficiaryChoice sang feature/transfer/support. Model gốc còn TaskDraft, DraftProgress, ProcessedTurn. Giữ tên class, fields, annotations và method bodies; không đổi generated model/api hoặc persistence contract.
- Cập nhật import và tham chiếu trước đây cùng package trong TaskDraft/tests. Test ownership cấu trúc mới đã RED trước sửa, sau sửa 5/5 layout tests đạt. Review độc lập đối chiếu snapshot trước sửa xác nhận đúng 4 file di chuyển, 27 file Java thay đổi logic package/import/format, không có finding.
- Maven fmt/verify cuối BUILD SUCCESS, exit 0: 287 tests, 0 failures/errors/skips; JAR ở .local/model-packages-build. 122 hash contract/FE/AI DTO/Postman/applied migration không đổi; git diff --check đạt. Cập nhật tài liệu kiến trúc/cấu trúc và handoff; không commit, restart hoặc clean target IDE. Log .local/model-packages-work/layout-red.log, layout-green.log và verify-release.log.

## 2026-12-05: đồng nhất cấu trúc hai feature

- Transfer/topup cùng 6 file cốt lõi: Processor, DraftUpdater, ReplyComposer, Form, DraftState, AiFields. Helper đặc thù ở support; không thêm file rỗng để cân tổng số file. Đổi MobileTopupProcessor/Form/Draft thành TopupProcessor/Form/DraftState; giữ riêng model OpenAPI và JSON lưu trữ hiện hành.
- Hai processor cùng thứ tự process/edit/resolve. Updater có applyAi và applyChanges; processor giữ kiểm tra đầu vào, lấy nguồn, copy phiếu, tra cứu, form, policy/status/progress và ưu tiên thông báo nghiệp vụ. Logic ghép QR/ngân hàng, cập nhật null và trường nguồn được giữ.
- Test cấu trúc mới đã thất bại trước sửa; sau sửa 4/4 layout tests đạt. Full fmt/verify BUILD SUCCESS, Maven exit 0: 287 Java tests, 0 failures/errors/skips. JAR trong .local/uniform-features-build. 122 hash contract/FE/AI DTO/Postman/applied migration không đổi; git diff --check đạt.
- Review độc lập đối chiếu snapshot trước sửa không có finding; xác nhận serialization/discriminator, copy phiếu, thứ tự validation/lookup và quy tắc cập nhật giữ nguyên.
- feature-architecture.md có mẫu sáu vai trò và quy trình thêm nghiệp vụ mới; support chỉ tạo khi cần, Q&A không có phiếu không cần form/state rỗng. Cập nhật tài liệu cấu trúc, typed flow và tên class nội bộ ở tài liệu AI/BankInfo. Không commit/restart hoặc clean target IDE. Log .local/uniform-features-work/layout-red.log, layout-green.log và verify.log.

## 2026-12-05: tách cập nhật phiếu AI và soạn câu trả lời

- Di chuyển nguyên thân applyAi sang TransferDraftUpdater; hai question sang TransferReplyComposer/TopupReplyComposer. Ba bean dùng Component/RequiredArgsConstructor. Processor giữ tra cứu, kiểm form, policy, status và progress; không thêm lời gọi AI, interface, DTO hoặc registry.
- Baseline các test processor đạt trước khi sửa. 17 chỗ khởi tạo processor trong test chuyển qua factory TestServices dùng component thật, giữ nguyên BankingData của từng ca. Không thêm constructor tương thích chỉ phục vụ test vào runtime.
- Full fmt/verify BUILD SUCCESS, Maven exit 0: 287 tests, 0 failures/errors/skips; JAR trong .local/feature-components-build. 122 hash contract/FE/AI DTO/Postman/applied migration không đổi; git diff --check đạt. Review độc lập xác nhận ba thân hàm giữ nguyên và không có finding.
- Cập nhật feature-architecture.md, project-structure.md và typed-chat-flow.md. Không commit/restart hoặc thay target của IDE. Log .local/feature-components-work/baseline.log và verify.log.

## 2026-12-05: chuẩn hóa SĐT và đầu số của 5 nhà mạng

- Giữ Viettel, VinaPhone, MobiFone, Vietnamobile và Gmobile. Fixture test có 35 đầu số tham chiếu, bổ sung 052 và 095. Tài liệu mobile-topup.md ghi rõ 095 mới xác nhận quyền trúng đấu giá của Viettel; bảng test không xác minh thuê bao hoạt động hay khả năng nạp thực tế.
- PhoneNumbers dùng pattern biên dịch sẵn, nhận số nội địa/+84/84/0084 và dấu cách Unicode; giữ strip() cho ký tự ngắt dòng ở hai đầu. Từ chối số sai độ dài, số cố định, mã quốc gia khác, chữ/phần mở rộng và số 11 chữ số cũ. Fixture kiểm toàn bộ số trước khi đối chiếu đầu số.
- Không gọi tra nhà mạng khi thiếu SĐT hợp lệ. Processor dùng kết quả BankingData, không ghi đè nhà mạng sau chuyển mạng giữ số bằng bảng đầu số; null xóa provider cũ và giữ phiếu thiếu thông tin. API tra nhà mạng thực tế vẫn cần adapter nghiệp vụ, chưa gọi live trong lần kiểm tra này.
- Các test mới đã RED trước sửa. Review độc lập phát hiện thiếu 095 và mất tương thích strip(); đều có test tái hiện rồi sửa. Ca unsupported cũ đổi từ 095 sang 055 ngoài phạm vi năm mạng, giữ nguyên kiểm tra thiếu provider.
- Maven verify cuối BUILD SUCCESS, exit 0: 287 tests, 0 failures/errors/skips, gồm 61 tests quy tắc/processor topup. Format check đạt; JAR trong .local/mobile-prefix-build. 122 hash contract/FE/AI DTO/Postman/applied migration không đổi; git diff --check đạt. Log .local/mobile-prefix-work/verify-release.log, prefix-095-red.log và unicode-red.log. Không commit, restart hoặc tác động target/IntelliJ.

## 2026-12-05: lập bảng tra strategy theo intent

- ConversationHandlerRegistry vẫn nhận List handler từ Spring lúc khởi động, kiểm intent thiếu/trùng rồi lập bảng tra chỉ đọc Map<String, ConversationHandler> trên LinkedHashMap. find dùng get trực tiếp; danh mục enabledIntents được tính một lần, giữ thứ tự và đúng một unknown. Chi phí lookup trung bình O(1), đăng ký một lần O(n).
- Regression với 500 handler đã RED trên implementation List: 7500 lần đọc metadata sau startup qua các lượt lookup/catalog trong test. Sau thay đổi, cùng ca kiểm thử còn 0 lần đọc metadata sau startup; kết quả routing không đổi. Kiểm null/unregistered, registered unknown, thứ tự catalog và duplicate registration đều đạt.
- Maven fmt/verify đạt 243 tests, không failures/errors/skips, JAR trong .local/handler-index-build. 122 hash contract/FE/AI DTO/Postman/applied migration không đổi; git diff --check đạt. Review độc lập không có lỗi triển khai; đã sửa câu mô tả nơi bổ sung unknown trong tài liệu.
- Không thêm abstraction, thư viện, action registry hoặc thay logic resolver/handler. Chỉ số trên là chi phí chọn handler, không phải benchmark latency toàn bộ lời gọi AI. Không commit, restart hoặc tác động target/IntelliJ. Log .local/handler-index-work/red.log và verify.log.

## 2026-12-05: giảm truy vấn và mapping trong ChatRepository

- Tách kiểm chủ phiên/ACTIVE khỏi đọc phiếu hiện tại. start/finish/startEdit gọi activeDraft tường minh; history/replay/close giữ kiểm quyền/trạng thái nhưng bỏ lần đọc phiếu tại bước kiểm phiên. Khóa của các mutation giữ nguyên.
- TransactionResultService truyền snapshot đã đọc trước HTTP vào commitResult. Bên trong khóa vẫn kiểm owner, version/PENDING_CONFIRM của snapshot, ownership/loại phiếu, dữ liệu giao dịch đã xác minh, trạng thái cuối/PENDING, replay/hash/transaction liên kết và expected version khi cập nhật. Không quét lại lịch sử để tìm snapshot trong transaction ghi.
- Chuyển fromSnapshot và receipt sang ChatResponses; giữ đủ dữ liệu chuyển tiền/nạp điện thoại và UTC. ChatRepository giảm từ 754 còn 699 dòng; không thêm class runtime, DTO, dependency hoặc bảng.
- Hai test đếm Hibernate entity load đã thất bại trước sửa: GET history tải thêm 1 phiếu; commit kết quả mới tải lại 3 tin lịch sử trong ca kiểm thử. Sau sửa, history/replay định dạng hiện hành tải 0 phiếu tại đường đọc này, commit ca kết quả mới tải 0 tin lịch sử sau lookup. Dữ liệu cũ chỉ có tham chiếu vẫn được StoredChatJson đọc phiên bản phiếu để tái dựng; không cam kết zero-query cho đường tương thích đó.
- Thêm case sửa phiếu trong lúc lookup: kết quả giữ amount/executedVersion đã thực thi, ghi đúng version tiếp theo. Các test kết quả đến muộn, phiên đóng, trùng/concurrent callback, lỗi xác minh, lịch sử/cursor và worker muộn vẫn đạt.
- Maven fmt/verify đạt 241 tests, 0 failures/errors/skips; JAR ở .local/chat-repository-build. 122 hash contract/FE/AI DTO/Postman/applied migration không đổi; git diff --check đạt. Review độc lập không có material finding hoặc vấn đề tồn đọng.
- Đây là số đo entity load trên H2 mode Oracle trong test; chưa benchmark latency/SQL execution plan trên Oracle thật. Không commit, restart, clean target IDE hoặc dừng dịch vụ/IntelliJ. Log: .local/chat-repository-work/red.log, session-tests.log, lifecycle-tests.log, verify.log.

## 2026-12-05: gọi AI bằng RestClient và DTO

- AiHttpClient dùng Spring RestClient, gửi UnderstandRequest trực tiếp và nhận UnderstandResponse qua bodyTo. Không thêm dependency, proxy hoặc DTO. Giữ key/header, request ID, mã lỗi, strict parsing và bỏ field ngoài intent tại converter riêng.
- Test body chậm đã thất bại trên client cũ (quá timeout nhưng vẫn nhận thành công), đạt với timeout đọc mới. Timeout đọc tính cho mỗi lần chờ đọc, không phải tổng thời gian gọi; timeout kết nối vẫn 3 giây.
- Review độc lập phát hiện hai lỗi tương thích; test tái hiện đều thất bại trước sửa và đạt sau sửa: URI có %20 phải giữ nguyên, HTTP 429 có Content-Type lỗi vẫn trả AI_RATE_LIMITED. Client dùng URI tuyệt đối và phân loại status trước khi đọc DTO.
- Full Maven fmt/verify cuối đạt 238 tests, không lỗi/bỏ qua, tạo JAR trong .local/ai-restclient-build. Bộ case HTTP kiểm header/key/request ID, UTF-8, JSON lỗi/rỗng/null, intent không bật, kiểu số và field không liên quan. 122 hash contract/FE/AI DTO/Postman/applied migration không đổi; git diff --check đạt.
- Gọi thật Azure bằng client mới: transfer.domestic/new/fill khoảng 4,5 giây; mobile.topup/new/fill khoảng 2,6 giây; prompt understand.v5. Lần đầu trong sandbox không kết nối được, hai case sau chạy với quyền mạng và đạt; credential chỉ đọc từ env/file riêng, không đưa vào source/log.
- Cập nhật typed-chat-flow.md và service-build.md. Không đổi logic nghiệp vụ/DB, không commit/restart hoặc tác động IntelliJ. Log tại .local/ai-restclient-work: red.log, review-red.log, verify-final.log, azure-probe.log.

## 2026-12-05: giảm package nhỏ và placeholder

- Gom 11 class processor/form/draft/DTO/catalog vào feature/transfer và feature/topup, bỏ sáu package con service/model/dto. Test feature được gom theo cùng package, cập nhật import; không đổi logic, class name hoặc JSON annotation.
- Bỏ consumer/specification chỉ có package-info placeholder. Gộp hai constant AiJsonField vào AiContract.JSON_INTENT/JSON_FIELDS, giữ nguyên giá trị protocol và bỏ class cũ. Luồng resolver/registry/handler/switch 4 action giữ nguyên.
- Maven fmt/verify đạt 237 tests, không lỗi/bỏ qua. Script kiểm layout cũ thất bại vì yêu cầu placeholder; đã cập nhật theo cấu trúc được chủ dự án duyệt, bộ script/mock chạy lại 27/27 đạt. 122 hash contract/FE/AI DTO/Postman/applied migration không đổi; git diff --check đạt.
- JAR không còn package feature cũ, AiJsonField hoặc placeholder. Clean/test-compile target mặc định đạt sau khi xác nhận không có Java dùng target. Không dừng/restart IntelliJ hay dịch vụ, không commit.
- Cập nhật docs/project-structure.md và docs/feature-architecture.md. Log `.local/flat-features-verify.log`, `.local/flat-features-script-final.log`, `.local/flat-features-default-clean.log`.

## 2026-12-04: rút gọn constructor và dependency injection

- Rà constructor của bean runtime. Json, AiClient và ChatRepository dùng @RequiredArgsConstructor; AiClient đánh @Autowired trên constructor Lombok vì còn constructor hỗ trợ standalone test, theo mẫu StoredChatJson đã có.
- ClientConfiguration cung cấp UnderstandRequestMapper bean gắn với intents_enabled của ConversationHandlerRegistry. AiClient inject mapper thay vì tự dựng trong constructor runtime. Config test cung cấp registry fixture tường minh.
- Repository inject DraftActions và TransactionTemplate từ Spring Boot; bỏ constructor gán field dài và new DraftActions trong đường xử lý edit. Đã kiểm implementation auto-configuration Boot 4.1.1 trong dependency local: tạo TransactionTemplate từ PlatformTransactionManager. Repository không thay đổi thuộc tính template.
- Giữ constructor có logic/cấu hình @Value của JWT, filter, HTTP client, registry và các constructor dữ liệu entity/record. AiResponseMapper không có dependency nên giữ static, không thêm bean hình thức.
- Maven fmt/verify đạt 237 tests, không lỗi/bỏ qua; target mặc định test-compile đạt khi không có Java sử dụng target. 122 hash contract/FE/AI DTO/Postman/migration không đổi, git diff --check đạt. Review độc lập không có material finding/DI cycle.
- Log `.local/constructor-injection-verify.log`, `.local/constructor-injection-default-compile.log`. Không commit, restart hoặc dừng BE/FE/banking/IntelliJ.

## 2026-12-04: gom phần đọc/chuyển đổi response AI

- AiResponseMapper thay AiIntentMapper và CandidateValues. Tập trung control typed (intent/relation/changeType/promptAttack/imageStatus), candidate transfer/topup, QR hợp lệ của lượt hiện tại, bankResolutions, nhận biết người nhận chưa xác định/dữ liệu mới và chọn/chuẩn hóa giá trị candidate.
- Orchestrator/resolver lấy enum qua control(); processor lấy projection, QR, resolution và giá trị qua mapper. Đối chiếu directory/Name Inquiry, ghép phiếu, policy/số dư và quyết định action vẫn ở phần nghiệp vụ. Không thêm xử lý cho field AI trước đó chưa hỗ trợ, không thay cơ chế JSON sang Gson.
- Regression tests mapping control/QR thất bại trước khi có mapper mới; test projection/candidate và các test điều phối/ảnh/ngân hàng cũ giữ kỳ vọng. Maven fmt/verify đạt 237 tests, không lỗi/bỏ qua. 122 hash contract/FE/AI DTO/Postman/migration không đổi; git diff --check đạt.
- JAR chứa AiResponseMapper/Control, không còn AiIntentMapper/CandidateValues. Target mặc định đã clean/test-compile khi không có Java sử dụng; không restart BE/FE/banking/IntelliJ, không commit.
- Log `.local/ai-response-mapper-red.log`, `.local/ai-response-mapper-verify.log`, `.local/ai-response-mapper-default-clean.log`.

## 2026-12-04: đơn giản lại dispatch handler theo yêu cầu chủ dự án

- Giữ resolver tập trung quy tắc CREATE/UPDATE/CANCEL/KEEP. ConversationHandlerRegistry chỉ quản lý business handler theo intent, kiểm intent thiếu/trùng và cung cấp intents_enabled. Bỏ actions(), forAction() và validation chồng phạm vi action.
- DraftLifecycleHandler không tham gia registry, được inject trực tiếp. Orchestrator switch 4 action: CREATE/UPDATE gọi business handler; KEEP/CANCEL gọi lifecycle. Giữ chung thư mục handler, không đổi quyết định nghiệp vụ/DB.
- Điều chỉnh test registry cho cấu trúc đơn giản, các test điều phối/phiếu/replay giữ nguyên. Maven fmt/verify đạt 235 tests không lỗi/bỏ qua; biên dịch target mặc định đạt sau khi kiểm tra không có Java dùng target. 122 hash contract/FE/AI DTO/Postman/migration không đổi; git diff --check đạt.
- Log `.local/simple-routing-final.log`, `.local/simple-routing-default-compile.log`. Không commit hoặc restart dịch vụ/IntelliJ. Các mục registry theo action bên dưới là ghi nhận lịch sử, đã được thay thế bằng cách dispatch đơn giản này.

## 2026-12-04: thống nhất interface và registry của handler

- ConversationHandler thay IntentHandler: khai báo intent (null cho action chung), actions, draftType và handle(IntentContext). Ba implementation cùng interface và đăng ký @Component. ConversationHandlerRegistry thay registry cũ, giữ một danh sách bean Spring cho cả nghiệp vụ và KEEP/CANCEL.
- Registry chọn theo intent + action, loại intent null khỏi intents_enabled; trùng intent nghiệp vụ hoặc chồng action/phạm vi làm startup lỗi. Orchestrator gọi registry.forAction(...).handle(context), bỏ switch action và dependency lifecycle riêng. AI client lấy danh mục từ cùng registry, không thêm intent giả.
- Test registry thất bại trước sửa do chưa có cấu trúc/action lookup. Full Maven fmt/verify sau sửa đạt 235 tests, không lỗi/bỏ qua, gồm tạo/sửa/giữ/hủy qua registry thực trong Spring context và test chống đăng ký trùng. Review độc lập không có material finding hoặc vòng DI.
- 122 hash contract/FE/AI DTO/Postman/migration không đổi; git diff --check đạt. Log `.local/unified-handlers-red.log`, `.local/unified-handlers-verify.log`. Không commit hoặc restart dịch vụ/IntelliJ.

## 2026-12-04: tập trung handler tại orchestrator/handler

- Chuyển DomesticTransferHandler và MobileTopupHandler từ feature sang orchestrator/handler, cạnh DraftLifecycleHandler; cập nhật import và tài liệu. Giữ intent trong orchestrator/intent theo source hiện tại, bổ sung import còn thiếu cho test registry. Không đổi logic.
- Maven fmt/verify đạt 234 tests, không lỗi/bỏ qua; 122 hash contract/FE/AI DTO/Postman/migration không đổi. Clean/biên dịch target mặc định đạt sau khi kiểm tra Java không sử dụng target, không còn handler package cũ.
- Log `.local/handler-package-final.log`, `.local/handler-package-default-final.log`. Không commit hoặc restart dịch vụ/IntelliJ.

## 2026-12-04: gom intent vào orchestrator

- Chuyển IntentContext, IntentHandler, IntentHandlerRegistry cùng test registry từ package intent sang orchestrator. Cập nhật import, giữ nguyên logic registry/decision/handler và intents_enabled.
- Maven fmt/verify output riêng đạt 234 tests, không lỗi/bỏ qua. JAR có ba class trong orchestrator, không còn package intent cũ. 122 hash contract/FE/AI DTO/Postman/migration giữ nguyên; git diff --check đạt.
- Sau khi xác nhận không có Java dùng target, clean/build mặc định và chạy IntentHandlerRegistryTest đạt; tránh class cũ gây trùng bean. Không dừng/restart IntelliJ hoặc BE đang chạy. Log `.local/intent-package-verify.log`, `.local/intent-package-default-clean.log`.

## 2026-12-04: gọi Azure thật kiểm bốn action điều phối

- Gọi 8 lượt độc lập qua UnderstandRequestMapper → AiHttpClient → ConversationDecisionResolver của bản decision-handlers-build đã verify. Dùng phiếu mẫu transfer/topup thiếu tiền và đủ thông tin; taskState theo mapper hiện tại, history rỗng. Không khởi động lại BE hoặc ghi DB/giao dịch.
- Azure prompt understand.v5 trả đúng cả hai intent: tạo mới new/fill → CREATE_DRAFT; bổ sung continue/fill → UPDATE_DRAFT; giữ nguyên continue/none → KEEP_DRAFT; hủy continue/cancel → CANCEL_DRAFT. 8/8 ca khớp mong đợi, quan sát đủ 4 action.
- Câu giữ nguyên nêu rõ không thay đổi phiếu; câu hủy chỉ rõ nghiệp vụ. Đây là kết quả thực nghiệm cho các câu/ngữ cảnh đã thử, không bảo đảm mọi cách diễn đạt đều cho cùng phân loại.
- AI không trả field action của Chat: action được resolver tính từ response và snapshot mẫu. Đây là test AI thật + mapper/resolver, không phải kiểm DB end-to-end. Không thay đổi source/contract.
- Kết quả typed response và request ID ở `.local/ai-four-actions-azure-results.json`; log `.local/ai-four-actions-probe.log`. Script/probe ở `.local`, credential chỉ đọc từ môi trường/file riêng, không ghi vào báo cáo.

## 2026-12-04: tập trung quyết định response AI + phiếu DB

- ConversationDecisionResolver quyết định CREATE/UPDATE/CANCEL/KEEP; IntentContext mang decision nội bộ. DomesticTransferHandler/MobileTopupHandler chỉ truyền phiếu hiện tại hoặc null theo action; DraftLifecycleHandler xử lý giữ/hủy. Không tạo registry action hoặc field wire mới.
- Chỉ PENDING_INPUT/PENDING_CONFIRM được coi là phiếu đang mở. Terminal draft không gửi làm taskState và không bị sửa/hủy lại. NEW_RECIPIENT + CONTINUE tạo ID mới, không mang tiền/nội dung cũ; hủy không có phiếu trả thông báo chưa có phiếu thay vì khẳng định đã hủy.
- Test bảng 15 relation/change rows với 10 context mỗi row (không phiếu, hai trạng thái mở × hai nghiệp vụ, năm trạng thái kết thúc), thêm continuation thiếu dữ liệu, dữ liệu chỉ phone/QR/bank resolution, cancel phạm vi và guard AI/ảnh hiện có.
- Test API kiểm chuyển tiền → hủy → nạp: A CLOSED, session trỏ B, B không mang tiền của A, lịch sử giữ A/B. Replay không tăng lượt AI/message/version. Banking lỗi khi tạo phiếu thay thế giữ nguyên status/version/body/session pointer của A và replay lỗi không gọi lại AI.
- Thêm mock TransactionResultClient tường minh chỉ trong Spring test contexts do production fallback đã được bỏ theo yêu cầu trước đó. Không thêm lại fallback runtime; bản tích hợp vẫn bắt buộc cung cấp adapter.
- Maven fmt/verify đạt 234 tests, không lỗi/bỏ qua; 27 script/mock tests đạt. JAR có resolver/lifecycle handler và không chứa Mockito/H2/fixture/launcher local. 122 hash contract/FE/AI DTO/Postman/migration không đổi; git diff --check đạt. Review độc lập không có material finding; hai gợi ý test đã bổ sung và chạy lại đạt.
- Log `.local/decision-handlers-red.log`, `.local/decision-handlers-unit.log`, `.local/decision-handlers-final.log`, `.local/decision-handlers-script-tests.log`. Kiểm trên H2/HTTP AI stub, chưa kiểm trên Oracle/Azure live trong lần này. Không commit, không dừng/restart BE/FE/banking/IntelliJ.
- Bảng điều phối hiện hành: [conversation-decisions.md](conversation-decisions.md). Guard NOT_A_DOCUMENT/safety.location và tính năng AI mở rộng giữ phạm vi cũ, chưa sửa trong lần này.

## 2026-12-04: enum trạng thái phân tích AI

- Thêm AiRelation, AiChangeType, AiImageStatus cho quyết định điều phối trong orchestrator và hai processor. Bỏ constant chuỗi tương ứng khỏi AiContract. DTO/wire JSON AI, registry intent và contract Mobile giữ nguyên.
- Ảnh thiếu/không nhận diện status tiếp tục bị chặn, không sử dụng candidates; test hiện có với UNREADABLE đã phát hiện khác biệt ở lần đầu chuyển enum, đã sửa và chạy lại đạt.
- 71 tests liên quan AI, enum, orchestrator, hai processor và đồng bộ phiếu đạt, không lỗi/bỏ qua. Maven format đạt; 122 file contract/FE/AI DTO/Postman/migration không đổi, git diff --check đạt. Log `.local/ai-state-enums-final.log`. Không restart BE đang chạy.

## 2026-12-04: gọn thư mục config

- Từ 8 còn 6 class: ClientConfiguration gom khởi tạo AI HTTP client và fallback port kết quả giao dịch; OpenApiConfiguration chứa cả customizer nullable. Giữ điều kiện bean, metadata Swagger, thuật toán schema, kiểm URL/key AI và JWT.
- Locale resolver chỉ lấy RequestContext hoặc mặc định vi; bỏ các setter không được dùng bởi resolveLocale override. Rút gọn comment cấu hình Chat, giữ nguyên property/default và YAML.
- Maven fmt/verify đạt 210 tests, không lỗi/bỏ qua, gồm startup/JWT/locale/Swagger. Clean/test-compile target mặc định đạt và không còn ba configuration class đã bỏ; kiểm trước không có Java dùng target, không dừng IntelliJ.
- 122 file contract/FE/AI DTO/Postman/migration không đổi, git diff --check đạt. Log `.local/config-clean-verify.log`, `.local/config-clean-default-compile.log`. Không restart BE đang chạy.

## 2026-12-04: dùng validation từ model OpenAPI

- Bỏ rule UUID/độ dài text trong MessageValidator; bỏ khoảng amount, độ dài và regex STK trong DraftActions. Model sinh từ OpenAPI cùng @Valid ở controller thực hiện các rule này. Language lấy từ header, không kiểm lại compatibility body field.
- Giữ rule chéo TEXT/IMAGE, giới hạn ảnh cấu hình/nội dung file, phiếu sửa không rỗng, field đúng nghiệp vụ, chuỗi trắng và chuẩn hóa số điện thoại. Strict JSON boundary vẫn chặn sai kiểu/field lạ. ApiErrors ánh xạ lỗi Bean Validation của ảnh rỗng về lỗi 413 hiện có.
- Bổ sung test PATCH với amount ngoài khoảng, STK sai định dạng và chuỗi vượt độ dài: HTTP 400, không cập nhật version/không gọi AI. Test STK nội bộ chuyển sang kiểm annotation trên model sinh.
- Maven fmt/verify đạt 210 tests, không lỗi/bỏ qua. 122 file contract/FE/AI DTO/Postman/migration giữ nguyên; git diff --check đạt. Log `.local/openapi-validation-final.log`. Không restart BE đang chạy trong lần sửa này.

## 2026-12-04: đơn giản hóa lời gọi AI và cách đọc luồng

- Bỏ UnderstandModel cùng các lớp Model/Result/Metadata và dependency Spring AI. AiClient dựng request, AiHttpClient gọi API nghiệp vụ HTTP và trả UnderstandResponse trực tiếp. Giữ header, request_id, timeout, kiểm kiểu/schema và mapping lỗi hiện có; task_state/history không đổi.
- Gọn phần đọc metadata trong RequestContextFilter, bỏ scope dư trong hai processor, constant không dùng và các lệnh builder gán null không cần thiết. Format source và cập nhật tài liệu đường dẫn package/luồng hiện hành.
- Maven fmt/verify với output riêng đạt 209 tests, không lỗi/bỏ qua; FE đạt 68 tests và build; 27 script/mock tests đạt. Đối chiếu SHA-256 của 122 file contract, Postman chia sẻ, FE, AI DTO và migration: không đổi so với trước lần refactor này.
- JAR production có AiHttpClient/AiClientConfiguration; không còn Spring AI, UnderstandModel, cấu hình model cũ, launcher/profile local/debug, fixture hoặc H2. Clean/test-compile target mặc định đạt, không còn class cũ gây xung đột bean.
- Probe riêng cổng 18182 gọi Azure thật và Bene fixture cho “Chuyển mẹ tiền chợ”: đúng người nhận, chỉ thiếu amount. Đóng phiên và dừng probe sau kiểm tra; giữ BE8080 và IntelliJ. Oracle và adapter ngân hàng production chưa được kiểm trên hạ tầng thật.
- Log `.local/clear-flow-verify.log`, `.local/clear-flow-default-compile.log`, `.local/clear-flow-node.log`, `.local/clear-flow-probe-result.log`. Không đổi API/DB/migration, không commit hoặc restart dịch vụ đang chạy.

## 2026-12-04: cấu hình IntelliJ debug local riêng

- Log được gửi dừng ở khởi tạo JwtCustomerAuthenticator và bị cắt trước nguyên nhân sâu nhất. Run ChatApplication dùng đường production; không đổi JWT production sang token giả để né lỗi.
- Thêm LocalChatApplication trong src/test và application-debug.yml: kích hoạt local,debug; cổng mặc định 18080, H2 memory riêng, URL/key Azure từ môi trường hoặc file riêng. Run configuration module: SAMI Local Debug. Chuẩn hóa file credential local sang UTF-8 không BOM, giữ nguyên giá trị; không đưa credential vào source.
- 8 test startup/configuration đạt. Khởi động launcher thật trên cổng kiểm thử 18181, mở chat bằng auth test và gọi Azure+Bene fixture cho mẹ đạt (chỉ thiếu amount). Dừng đúng probe sau kiểm tra; không dừng BE8080 hoặc IntelliJ.
- Package đạt; JAR production không chứa launcher, profile local/debug/demo, fixture authenticator hoặc H2. Log `.local/local-debug-launcher-build.log`, `.local/local-debug-package.log`, `.local/local-debug-probe.log`.

## 2026-12-04: người thụ hưởng đã lưu với no_match rỗng từ AI

- Azure thực cho “Chuyển mẹ tiền chợ” trả transfer.domestic/new/fill, không có bank/account candidate, một bank_resolutions no_match với mã/STK null và evidence rỗng. Bene mock có một biệt danh Mẹ. Metadata ở `.local/saved-mother-diagnostic.json`.
- Sửa điều kiện đối sánh Bene: mục no_match hoàn toàn rỗng không chặn biệt danh và không xóa ngân hàng đã xác định khi chỉ bổ sung tiền. Vẫn chặn ghi đè qua biệt danh khi có bank/account/QR, evidence hoặc nhiều nhóm resolution.
- Regression test thất bại trước sửa; Maven fmt/verify đạt 209 tests không lỗi sau sửa. Có kiểm mẹ duy nhất, lượt 500k cùng phiếu, mẹ trùng tên giữ lựa chọn, ngân hàng nhập rõ không bị thay bằng ngân hàng của mẹ; các ca resolution/QR lỗi cũ vẫn đạt.
- Đã restart BE do script quản lý, sao lưu DB, giữ FE/banking. Live Azure+Bene: mẹ → NGUYEN THI MAI/VietinBank/STK ***1234, chỉ thiếu amount; 500k → cùng phiếu PENDING_CONFIRM, replay nguyên trạng. Phiên kiểm thử đã đóng.
- Log `.local/beneficiary-alias-red.log`, `.local/beneficiary-alias-verify.log`; kết quả `.local/saved-mother-live-result.json`. Không đổi API/DB/migration.

## 2026-12-04: đổi nghiệp vụ khi phiếu nạp còn thiếu SĐT

- Gọi Azure thực với câu “chuyển tiền cho anh NAM”: có task_state nạp đang mở trả transfer.domestic / other / fill; không có phiếu trả transfer.domestic / new / fill. Không log key hoặc toàn bộ payload. Metadata chẩn đoán ở `.local/topup-intent-switch-diagnostic.json`.
- Nguyên nhân: orchestrator chặn toàn bộ relation=other trước handler, nên giữ phiếu nạp. Sửa cho phép đổi sang nghiệp vụ khác đã hỗ trợ khi có thay đổi nghiệp vụ; vẫn giữ phiếu với unknown, change_type=none hoặc relation=other của cùng nghiệp vụ.
- Test regression thất bại trước sửa. Test MVC tái hiện nạp 100k thiếu phone → chuyển anh NAM, kiểm phiếu nạp CLOSED, phiếu chuyển mới không mang số tiền/ô thiếu SĐT, retry cũ không đổi. Kiểm thêm chiều chuyển tiền → nạp, câu không liên quan và một lời gọi AI/lượt.
- Maven fmt/verify đạt: 206 tests, không lỗi; git diff --check sạch. Không đổi API/DB/migration, không khởi động lại/dừng IntelliJ.
- Log `.local/intent-switch-red.log`, `.local/intent-switch-verify.log`.

## 2026-12-03: bỏ annotation replay, gom DTO vào client

- ChatService gọi repository.replay trực tiếp; InboundMessageDeserializer tính hash JSON gốc. Bỏ hai annotation, aspect/port replay, advice fingerprint, cấu hình AOP và dependency AspectJ khai báo trực tiếp. Giữ kiểm tra start/finish cùng transaction DB và thuật toán hash cũ.
- AI request/response/component và mapper chuyển vào client/ai. VerifiedTransactionResult và TransactionDetails chuyển vào client/transaction/response(/component). Không giữ lớp alias hoặc DTO cũ trùng nhau.
- DTO AccountResponse/BeneficiaryResponse/NameInquiryRequest của banking-mock tách vào client/banking/request,response trong test; bỏ bản lồng trong client và helper text dư. Bỏ imageDescription helper không có caller; giữ field contract AI và Spring AI adapter.
- Maven fmt/verify đạt: 202 tests, không lỗi; 27 script/mock tests đạt; git diff --check sạch. JAR executable có DTO mới, không có package DTO cũ hoặc class annotation/AOP đã bỏ, không có H2 runtime. Thư viện framework transitive giữ theo BOM.
- Log `.local/simple-client-verify.log`, `.local/simple-client-node.log`. Không đổi API/DB/migration, không khởi động/dừng IntelliJ.

## 2026-12-03: annotation kiểm tra replay

- Delegate gửi tin dùng @Idempotent(scope="#chat", key="#body.clientMessageId"); annotation bao gồm fingerprint. Aspect đọc qua RequestReplay và tự trả replay trước khi gọi delegate/service.
- ChatService bỏ truy vấn replay đầu luồng; start/finish giữ kiểm tra đồng thời và lưu response cùng transaction DB. Không thêm Redis hoặc thay wire/schema.
- Maven fmt/verify đạt: 209 tests, không lỗi; 27 script/mock tests đạt. Có test replay không gọi nghiệp vụ, request mới đi tiếp, lỗi conflict/owner không đi tiếp, chặn return type không hỗ trợ. Các test MVC retry/hash conflict và kiểm fencing đồng thời vẫn đạt.
- Log `.local/idempotency-verify.log`, `.local/idempotency-node.log`. Phạm vi/giới hạn Redis trong docs/request-fingerprint.md.

## 2026-12-03: annotation fingerprint ở delegate

- Thêm @RequestFingerprint và RequestBodyAdvice dùng chung; deserializer không tự tính hash. API gửi tin đánh annotation trên delegate, controller OpenAPI giữ nguyên.
- Test tái hiện handler Spring giữ bean name đã thất bại trước sửa và đạt sau khi dùng createWithResolvedBean. Có kiểm API không đánh annotation, JSON gốc/null-presence, tương thích hash cũ, retry/conflict qua MVC.
- Maven fmt/verify đạt: 205 tests, không lỗi; 27 script/mock tests đạt. Không đổi schema hoặc wire contract. Chưa tích hợp Redis; xem docs/request-fingerprint.md.
- Log `.local/fingerprint-final.log`, `.local/fingerprint-node.log`.

## 2026-12-03: tập trung HTTP client

- AI HTTP/Spring AI adapter và AiClient chuyển về client/ai; DTO/mapper giữ ở ai/dto và ai/mapper.
- HTTP client banking-mock và test tương ứng chuyển về src/test/.../client/banking. Banking/transaction port production giữ dưới client.
- Maven fmt/verify đạt: 202 tests, không lỗi. 27 script/mock tests đạt, gồm kiểm tra transport HTTP nghiệp vụ chỉ nằm dưới client. Không đổi API/payload/nghiệp vụ.
- Log `.local/centralized-client-final.log`, `.local/centralized-client-node.log`.

## 2026-12-03: dọn code sau khi gộp filter

- Chỉ còn RequestContext; ContextUtils giữ context cho request hiện tại. Bỏ UserContext/timezone, accessor danh tính và wrapper delegate lặp lại.
- TextValues chuyển sang test; bỏ hai exception không có caller (InternalServerErrorException, UnprocessableEntityException).
- Maven fmt tự dọn/sắp xếp import. `verify` đạt, 202 tests không lỗi; 26 script/mock tests đạt; git diff --check sạch.
- Kiểm JAR: không còn các class đã bỏ, TextValues, fixture/token giả hoặc H2. Không đổi API/DB/migration.
- Log `.local/final-cleanup-final.log`, `.local/final-cleanup-script-tests.log`.

## 2026-12-03: tách demo khỏi BE bàn giao

- Maven `fmt:format verify` với Java 21, build directory riêng: 200 tests, không lỗi.
- React: 68 tests và build đạt. Script/Postman/banking-mock: 26 tests đạt.
- Kiểm JAR: không có fixture, token cố định, H2, controller demo hoặc application-local/demo.yml.
- Changelog lịch sử giữ nguyên; kiểm hash bằng project-layout test đạt.
- Đã đối chiếu AI Service API v9 và thêm typed bank_resolutions; kiểm mapping mã NAPAS sang mã ngân hàng nhà cung cấp bằng unit test.
- Chưa chạy kết nối Oracle/JWT/banking/transaction production; cần adapter nội bộ. Chưa chạy Docker test image hoặc launcher local sau khi chuyển sang test classpath.
- Log build: `.local/production-clean-final.log`. React/banking-mock giữ riêng ngoài module BE; dữ liệu giả chỉ trong src/test.

## 2026-12-01: chuyển tiền thiếu cả ba thông tin

BE build/verify: 172 tests đạt; FE: 57 tests và build đạt. Chrome qua Azure thực
kiểm Chuyển tiền giúp tôi → một đoạn hướng dẫn cả ba, không lặp ghi chú/danh bạ
mặc định → bổ sung ngân hàng/STK → 500k → xác nhận cùng draftId. Folder Postman
14 chạy live đạt. Không đổi schema DB. Logs `.local/missing-three-verify.log`,
`.local/missing-three-browser.log`, `.local/missing-three-postman.log`.

## 2026-12-01: đồng bộ mapping Mobile và Postman

Newman chạy live folder 08–13 với BE local và Azure: 33 request, 95 assertion,
0 lỗi. Có ca thiếu bank/account_no với danh bạ trống, hai người tên Cường, thiếu
mệnh giá, thiếu SĐT khi đã có tiền, retry/history, UUID sai. Lưu 33 response mẫu
không có header xác thực; generator gắn vào Examples. ChatPay 13 folder/65 request,
Mobile-Topup 5 folder/22 request. Log `.local/mobile-mapping-postman.log`.
Mapping và bốn cặp request/response thực tế đã cập nhật vào Confluence v24.

## 2026-12-01: một ID công khai cho tin USER

- Java 21 build/fmt/verify: 171 tests, 0 failures/errors; FE: 56 tests và production build đạt.
- OpenAPI-first generated API/model đã sinh lại; Postman UUID checks: 2 tests đạt.
- E2E DB riêng + Azure thực + Chrome: chuyển tiền/nạp ở 375px và 1440px đạt;
  USER.messageId bằng UUID request, không có clientMessageId trong response.
- API local sau nâng DB: POST/replay/history giống nhau, UUID sai trả 400,
  payload khác cùng ID trả 409, cursor và tái sử dụng UUID giữa hai phiên đều đạt.
- Bản sao DB local đã nâng Liquibase 006 và khởi động lại; fingerprint dữ liệu
  cả bốn bảng (bao gồm JSON/CLOB) giống trước migration. DB local thật đã áp dụng
  006 thành công. Bản sao trước nâng: `.local/backups/before-message-identity-20261201/chat.mv.db`.
- Confluence SRS MOBILE phiên bản 23: 8 mẫu USER không còn field ID trùng; giữ 16 ảnh.
- Logs: `.local/identity-verify.log`, `.local/identity-e2e.log`,
  `.local/identity-live-api.log`, `.local/identity-upgrade.log`. Oracle live chưa chạy.

## 2026-11-27: hỏi ô thiếu và bàn giao màn xác nhận demo

- React hiển thị missing_fields thành hướng dẫn khách bổ sung; phiếu approved
  chuyển sang BusinessConfirmation một lần theo draft_id/version. Lịch sử và
  replay không tự mở lại; quay về chat giữ đúng phiên và phiếu để sửa.
- Xác nhận demo chỉ cập nhật UI, không gọi API tài chính và không giả lập
  trạng thái chuyển tiền/nạp điện thoại thành công.
- Maven verify:136 tests,0 failures/errors, JAR/formatter qua
  (`.local/handoff-be-verify.log`). FE42 tests và production build qua
  (`.local/handoff-tests-final.log`, `.local/handoff-build-final.log`).
- Browser live4 luồng chuyển tiền/nạp ở375px và1440px qua: thiếu trường,
  tự bàn giao, xác nhận local, quay lại và mở lại. Các regression8 ca chat ở
 1440/390px và2 ca nạp/sửa phiếu qua. Asset gốc được load và kiểm kích thước;
  screenshot `.local/confirmation-*.png` đã được kiểm tra trực quan.
- Demo restart qua scripts/start-banking-demo.ps1, UI5173/Chat8080/banking8092,
  Azure mặc định; phiên mở/đóng qua UI proxy đã kiểm tra sau restart.
- Không đổi API/DB, chưa gọi giao dịch thật/MFA. Source giao diện chưa commit.

## 2026-11-26: happy case tối giản — bản hiện hành

- Phạm vi đã chốt: chuyển tiền + nạp điện thoại, text/ảnh, bổ sung/sửa form,
  lịch sử và retry cơ bản. POST đổi sang chat_id/messages; Sami có text/draft.
  Bỏ blocks/phase/active_draft, chọn ứng viên, gợi ý tiền, objection engine,
  local QR decoder/fallback và bộ đếm ảnh lỗi. Những mục cũ bên dưới là lịch sử
  kiểm chứng của các thiết kế trước, không mô tả contract hiện hành.
- Java `scripts/mvn.ps1 verify`: **136 tests, 0 failures/errors**, đóng gói JAR
  và format check thành công. Log `.local/simple-final-verify.log`.
  Các kiểm tra giữ ownership, hash/replay, PENDING/FAILED, tiếp quản attempt,
  worker muộn, version form, cursor và tương thích dữ liệu cũ.
- FE **36 tests** và production build qua; Node runtime/banking/key-generator
  **13 tests** qua. Secret scan **305 file**, không có key/JWT/private key.
- Demo kiểm thử dùng cổng riêng Chat18080, banking18092, Vite15173 và DB tạm;
  không dừng IntelliJ hoặc sửa DB đang dùng. Local Chat → banking HTTP → Azure
  qua được chuyển mẹ/500k, sửa form, retry, cursor, QR có/thiếu tiền, ảnh chuyển
  tiền và ảnh nạp điện thoại. Mọi ảnh gửi nguyên bản cho AI, không local fallback.
- Chrome headless profile tạm: **8 ca câu hỏi/phiếu** trên desktop1440/mobile390
  và **2 ca nạp điện thoại** với sửa SĐT/nguồn; không lỗi JS/tràn ngang.
  Screenshot kiểm tra tại `.local/chat-*.png` và `.local/topup-*.png`.
- Newman trực tiếp Azure: **12 request / 49 assertions / 0 failures**.
  Newman ChatPay tuần tự: **39 / 119 / 0**; nạp riêng **13 / 43 / 0**.
  Lần chạy đồng thời ban đầu có hai phản hồi draft:null (5 assertion lỗi);
  chạy lại hai folder đạt10/24, rồi toàn bộ39 request tuần tự đạt119 kiểm tra.
  Chưa xác định nguyên nhân hai lượt ban đầu; không tự gán là rate limit.
  Bổ sung log lỗi AI chỉ gồm request_id/code, không ghi payload/credential.
  Chạy lại đồng thời trên JAR cuối: ChatPay39/119 và nạp13/43 đều qua, không
  có log lỗi AI mới; không tái hiện được hai phản hồi null ban đầu.
- JPA/Liquibase và bốn bảng giữ nguyên, dữ liệu cũ không bị ghi lại khi đọc.
  Oracle chưa được chạy ở đợt này; kiểm chứng DB local dùng H2 và các test
  migration/persistence. Ollama transport/schema được test bằng HTTP stub,
  không khẳng định model Ollama thực đã được chạy.

## 2026-11-26: làm rõ điều phối Chat → AI → nghiệp vụ

- ChatService tách rõ validate/replay/start/process/finish. ConversationOrchestrator
  tách ACTION, lỗi AI, kết quả hiểu câu, đổi phiếu và dispatch processor.
- UnderstandRequestMapper giữ phần dựng request/ảnh/QR/task_state; AiClient giữ
  lời gọi model và lỗi transport. Request mapping vẫn ngoài try/catch transport.
- Giữ thứ tự kiểm tra, một lời gọi AI, ACTION cục bộ, QR fallback, bảo toàn phiếu,
  routing theo intent AI hiện tại, API JSON và DB/migration.
- Bốn test mới kiểm payload/privacy/phase/QR và ranh giới lỗi. Test API sau hủy
  còn kỳ vọng lexical guard cũ: tái hiện lỗi trên bản gốc trước refactor, rồi đổi
  ca kiểm bảo toàn trạng thái đóng sang intent unknown. Không sửa production
  để khôi phục lexical guard đã bỏ.
- Maven verify: **172 tests, 0 failures/errors**, formatter qua. FE **47 tests**
  và build qua; Node **13 tests** qua. Review độc lập không có vấn đề cần sửa.

## 2026-11-26: form nghiệp vụ và DTO ứng viên theo intent

- Thêm TransferAiFields/TopupAiFields và AiIntentMapper; processor đọc accessor
  có kiểu sau routing, vẫn kiểm evidence trước khi sửa phiếu. Envelope Azure
  tiếp tục dùng intent; không đổi contract thành intent_id.
- TransferForm/MobileTopupForm định nghĩa dữ liệu và missingFields. Presenter
  dùng form để kiểm đủ trường; public draft views dùng cùng snapshot để map dữ
  liệu, giữ nguyên missing_fields đã lưu khi đọc lịch sử.
- Giữ QR, lookup tên chính thức, số dư/hạn mức, correction, ambiguity và retry.
  Không đổi API JSON, entity hoặc migration; không khởi động lại BE của người dùng.
- Maven verify: **168 tests, 0 failures/errors**, formatter qua. FE **47 tests**
  và build qua; Node **13 tests** qua. Bốn test mới kiểm DTO/evidence, STK có 0
  đầu, form thiếu trường, lookup, nội dung đang hỏi lại và dữ liệu suy ra.

## 2026-11-26: tinh gọn environment Postman AI

- Chỉ giữ một environment dùng ngay: `postman/SAMI-AI-Azure.postman_environment.json`,
  tên SAMI AI Azure - Ready, có key và bị Git ignore. Bỏ hai file `.private` trùng.
  Mẫu key trống chuyển riêng vào `postman/templates`, tên có chữ TEMPLATE.
- Generator mặc định tự nạp key; không cần flag. Khi nguồn key không có, giữ
  nguyên environment đã có key thay vì ghi đè bằng rỗng.
- Ba test generator tái hiện lỗi trước sửa và qua sau sửa, kiểm tạo key đúng,
  cập nhật key và giữ key khi mất nguồn. Không in key trong output.
- Kiểm tra Azure bằng file chính: request rỗng qua xác thực rồi trả
  400 AI_BAD_REQUEST đúng kỳ vọng; không chạy model. Secret scan PASS.

## 2026-11-25: collection AI Azure trực tiếp

- Thêm `SAMI-AI-Azure.postman_collection.json` và environment public để trống key;
  script sinh tùy chọn environment riêng có key chỉ trong `.local` bị ignore.
- Newman gọi Azure: **8 requests, 29 assertions, 0 failures**. Bao phủ health,
  understand chuyển tiền/bổ sung/nạp, answer đủ và thiếu dữ liệu, summarize
  history/handoff. Các API nghiệp vụ đều trả 200 cho ví dụ hợp lệ.
- Mỗi Send sinh request/turn ID; task_state/passages/turns là dữ liệu demo tường
  minh. Không mở phiên Chat, không cập nhật DB và không tạo bàn giao thực tế.
- Không đổi runtime Java; answer/summarize mới được đưa vào Postman để kiểm tra.

## 2026-11-25: tách YAML, mặc định local cho IntelliJ

- `application.yml` giữ cấu hình chung và `spring.profiles.default=local`.
  `application-local.yml` giữ H2/Liquibase, tự import file key riêng bị ignore;
  `application-demo.yml` giữ Oracle. Azure vẫn là provider mặc định.
- Test trước sửa tái hiện lỗi không chọn profile; sau sửa kiểm mặc định local,
  override demo/Oracle và chặn profile không được hỗ trợ. Test profile riêng vẫn
  dùng key giả, không import file credential của máy.
- Maven verify: **164 tests, 0 failures/errors**, format qua. Node: **10 tests qua**.
- JAR khởi động thật từ gốc repo và module `chat-service`, không truyền profile/key
  trong môi trường: private key tự nạp, mở/đóng chat thành công. Chỉ các tiến trình
  probe được tắt; không thay đổi tiến trình IntelliJ của người dùng.
- Cần xóa một lần giá trị `--spring.profiles.active=local` nhập nhầm trong ô
  Active profiles; cấu hình mặc định không ghi đè được giá trị profile sai từ IDE.

## 2026-11-25: Postman nạp điện thoại cho debug IntelliJ

- Collection tổng có 56 request / 7 folder. Thêm collection nạp riêng 28 request,
  cùng sinh từ `scripts/generate-postman.mjs`; không duy trì các bản request thủ công.
- Bổ sung thiếu SĐT, bổ sung cùng phiếu, SĐT sai, sửa field khác nghiệp vụ,
  retry action với đúng version gốc, ID khác payload, stale version và lịch sử.
- Newman chạy collection nạp với Java local + Azure AI + banking mock:
  **28 requests, 112 assertions, 0 failures**. Mỗi folder đóng phiên sau khi chạy.
- Hướng dẫn import/thứ tự và cấu hình IntelliJ trong `postman/README.md`.

## 2026-11-25: gom constants, giữ nguyên hành vi

- Gom mã AI/TB/lỗi, tên field phiếu, loại block, giới hạn validation và route/header
  tích hợp vào các lớp constants theo trách nhiệm; React dùng constants tương ứng.
- Tái sử dụng enum trạng thái, giữ tên bảng/cột và migration. Prompt Ollama chuyển
  sang resource; đối chiếu với chuỗi runtime trước refactor cho kết quả giống hệt.
- Maven clean verify: 161 tests qua, không failure/error, kiểm tra format qua.
  FE: 47 tests và production build qua. Node: 10 tests cấu hình/banking qua.
- Review độc lập không phát hiện hồi quy hành vi; sửa hai điểm ghép sai trách nhiệm
  giữa tên bảng và block UI, giữa trạng thái đóng phiếu và trạng thái phiên.
- Không đổi request/response hoặc schema DB. Các kiểm thử dùng dữ liệu/stub hiện có;
  lần refactor này không gọi lại Azure/Oracle thực tế.

## 2026-11-25: bỏ distributed/local lease, điều phối bằng DB

- Xóa SessionLease, dependency/config Redis và service Redis trong Compose.
  ChatService gọi trực tiếp start → AI → finish; không còn khóa ở application.
- Giữ khóa dòng session trong hai transaction ngắn, chat_turn PENDING,
  unique client message ID, payload hash, attempt/deadline và base draft/version.
  Không giữ transaction DB trong thời gian gọi AI.
- Bộ Java 161 tests qua sau khi bỏ lease, gồm request đồng thời, replay,
  tiếp quản lượt hết hạn, hoàn tất đến muộn và khóa session giữa các transaction.
  Node 10 tests qua, trong đó có kiểm tra runtime không phụ thuộc Redis.
- Không sửa bảng hoặc migration. H2 test không thay cho kiểm thử Oracle thực tế.

## 2026-11-25: refactor luồng chat sang DTO/record

- Thay payload map bằng request/response/block DTO, typed AI candidates, typed
  tài khoản nguồn và hai model phiếu. Bỏ wrapper map, whitelist đệ quy, helper
  không còn người gọi và các field chỉ ghi nhưng không dùng cho nghiệp vụ.
- Giữ sáu field response, bốn bảng/JPA/Liquibase, lựa chọn nhiều lượt, ownership,
  cursor, hash request gốc, replay và attempt/base/version fencing.
- Maven clean package: 161 tests qua; FE 47 tests/build và Node 9 tests qua.
  Newman Azure: 45 requests, 175 assertions, zero failure. Chrome desktop/mobile
  qua các ca chuyển tiền/nạp, sửa phiếu, bổ sung và đổi nguồn.
- Codec đọc bản sao DB cũ: 3762 tin, 654 phiếu, 1533 replay, zero failure;
  giữ định danh/version và không viết lại dữ liệu gốc khi đọc.
- Azure live smoke chuyển tiền/VietQR/caption/replay/history qua. Ollama giữ
  adapter/schema, có ca model phân loại sai khi đổi sang nạp; Chat yêu cầu làm rõ
  và giữ phiếu hiện tại. Không coi kiểm thử này là bằng chứng model luôn hiểu đúng.
- Review không có Important/Critical. Minor còn lại: lỗi JSON đầu vào sai kiểu
  có thể trả thông báo tiếng Việt dù body yêu cầu tiếng Anh; nội dung hội thoại
  và các lỗi nghiệp vụ có dịch vẫn giữ kiểm thử locale.
- Chi tiết source: [typed-chat-flow.md](typed-chat-flow.md). Logs trong `.local/typed-*`.

## 2026-11-24: Azure mặc định, Ollama local và merge main

- Cấu hình tập trung tại `application.yml` dưới `chat.ai`: provider mặc định
  `azure`, hai nhóm URL/key Azure và URL/model Ollama riêng biệt. `AiProperties`
  kiểm cấu hình khi khởi động; Azure yêu cầu key, Ollama không nhận key Azure.
  Startup không ghi đè provider/URL/timeout mặc định từ YAML.
- Tiếp nhận phần Ollama trước đây chưa commit, sửa lỗi URL Azure bị dùng khi chọn
  Ollama. Chuẩn hóa lại predicate `ChatConfiguration.isEnabled()` theo nghĩa dương.
- Ollama gửi native `/api/chat` với JSON Schema/temperature0 và `images[]`.
  Giữ toàn bộ candidates/evidence/from; không suy ra amount từ response rỗng,
  không đổi ảnh thành nguồn text. Chuỗi tiền dùng AmountParser thay phép parse
  làm mất dấu thập phân. Mọi dữ liệu vẫn qua kiểm chứng nghiệp vụ Chat.
- Maven clean package: **152 tests**, 0 failures/errors. FE: **47 tests**, build
  thành công. Node: **9 tests**. `docker compose config --quiet` qua; chưa chạy
  Oracle/Redis trong đợt kiểm tra này.
- Azure mặc định: smoke chuyển tiền/VietQR/replay/history và nạp Alice/Bob qua.
  Newman: **45 requests / 175 assertions / 0 failure**.
- Ollama thật `qwen2.5:3b`: Chat riêng trên18081, không có key Azure, URL Azure cố ý
  không dùng. “Chuyển mẹ 500k” tạo phiếu500000 (~6,9s); tiếp theo “Nạp 50k cho số
  0981234567” tạo phiếu nạp50000 với Viettel (~10,7s). Cả hai ENOUGH_INFO.
- `qwen2.5:3b` không hỗ trợ vision; OCR ảnh thường cần model khác có vision.
  Đây là hai ca smoke, không chứng minh mọi cách diễn đạt tiếng Việt. Azure vẫn
  là mặc định. Xem [cấu hình và lệnh chạy](ai-providers.md).
- Review độc lập không có lỗi Important/Critical. Minor còn lại: base URL chứa
  query/fragment chưa bị từ chối, nên dùng URL gốc như ví dụ cấu hình.
- Logs: `.local/ai-provider-final-build.log`, `ai-provider-fe.log`,
  `ai-provider-node-final.log`, `ai-provider-postman.json`, `ollama-chat-final.log`.

## 2026-11-24: mobile topup review

- Checkpoint source trước tính năng: `623ff50`; implementation trên `feat/mobile-topup`.
- Maven clean package: 128 tests, zero failures/errors. Frontend: 47 tests và
  production build qua. Node: 9 tests (7 banking + 2 cấu hình) qua.
- Newman gọi Chat local → Spring AI → Azure và banking HTTP mock: 45 requests,
  175 assertions, zero failures. Banking collection: 9 requests, 17 assertions,
  zero failures. Logs JSON trong `.local/topup-postman-final.json` và
  `.local/topup-banking-postman.json`.
- Azure live smoke Alice/Bob qua: bổ sung cùng phiếu, sửa SĐT, chặn 70k, hạn mức,
  replay và lịch sử. Luồng chuyển tiền/VietQR/danh bạ và risk closure vẫn qua
  `scripts/remote-ai-smoke.mjs`.
- Chrome headless 1440×1000 và 390×844 qua: nhập SĐT, chọn mệnh giá, sửa SĐT,
  đổi nguồn, render và đóng phiên; không lỗi JavaScript/overflow ngang.
- V4 đã thử trên bản sao DB local V3: 645 session, 3355 message, 1355 turn,
  589 draft. Hash SHA-256 và số dòng của bốn bảng giữ nguyên; Hibernate validate
  và startup qua. Backup local `.local/chat-before-topup.mv.db`.
- Whole-change review đã sửa form step mismatch, quick amount thiếu fencing,
  QR fallback khi đang có topup, đổi intent relation=other, evidence SĐT bị cắt,
  sửa số tiền/SĐT sai nhưng giữ phiếu cũ ready. Test tái hiện đã chạy đỏ rồi xanh.
- Quyết định: giữ tên bảng vật lý `transfer_draft` để tránh đổi FK/lịch sử;
  Java dùng TaskDraft. Tên bảng vẫn thiên về transfer, có thể đổi bằng migration
  riêng. Làm trong feature branch tại workspace hiện có để giữ IDE/demo; không
  merge/push. Dùng ledger PowerShell tại `.local` thay helper shell.
- Minor còn lại: phép so sánh map số Integer/Long có thể tăng version khi gửi một
  edit giống dữ liệu cũ. Dữ liệu vẫn đúng, action đã render có thể cần tải lại.
- Các chỉnh sửa Ollama/config enable đang diễn ra của người dùng được giữ riêng.
  Kiểm tra Oracle/Redis thật, tra nhà mạng/chuyển mạng thực tế và độ chính xác mọi
  cách diễn đạt tiếng Việt chưa được chứng minh bởi các phép thử local này.

## Update — 2026-11-16: native remote quick replies

The user supplied quick_reply qr:transfer_text request. Exact request returned200 with stable user/assistant IDs, a guide asking bank/account/amount and drafts=[]. React now normalizes greeting quick_replies into buttons and sends the verified lowercase envelope, preserving client ID/label across retry. Only transfer_text and transfer_image are enabled; handoff remains outside scope. Local API rejects the remote-only type before HTTP.

Fail-first tests reproduced dropped quick_reply_id/type and missing buttons. Final frontend suite **38/38 passes**, production build passes. Actual `REMOTE_CHAT_SMOKE_IMAGE=1 node scripts/remote-chat-smoke.mjs` passes quick_reply+retry, text6000, edit7000, history and multipart VietQR ENOUGH_INFO/amount500000. An independent read-only scoped review found no important quick-reply regression. Browser interaction was not directly tested; wire behavior is verified over real HTTP and rendering/retry in automated tests.

## Update — 2026-11-16: remote Chat API adapter

User supplied a deployed Chat endpoint and explicitly requested adding and testing it. Exact supplied POST returned HTTP200: `6000d` -> amount6000, pending bank/account. Published OpenAPI1.0.0 is saved as contracts/remote-chat-service.openapi.json. Credentials were not placed in source/contracts/tests/build assets.

New React remote adapter and Vite server-side auth proxy retain the local profile. Actual adapter/proxy smoke (`node scripts/remote-chat-smoke.mjs`) passed twice: open200, text6000, replay same server message/version, save7000/version increment, history mapping. Lowercase wire/actions and multipart shape were verified from the deployed service/client. Remote has no published DELETE; popup close does not invent one. History paging is local over the server list, not remote Oracle keyset.

Final `npm.cmd test` in frontend: **34 pass**, including3 server-side demo auth tests. `npm.cmd run build`: pass. Independent review found two concrete issues (equal-timestamp server order; unordered drafts metadata), both reproduced RED and fixed. Additional tests cover a null user-message action echo and terminal fallback. No Java/AI-mock implementation was changed in this update; their preceding verification remains historical evidence.

An initial optional image smoke received HTTP401 `Signature has expired`. The user then supplied /demo/v1/access, verified204/no JWT. The deployed public SDK identified the actual identity login API; a call with fake customer_id demo-001 returned200/access_token/expires_in3600, without sending passcode/old token to identity. A server-only auth provider now checks access, obtains/caches JWTs and renews before expiry. Tests cover destination-specific credentials, single-flight, expiry, denied access and static-token failure. Final `REMOTE_CHAT_SMOKE_IMAGE=1 node scripts/remote-chat-smoke.mjs` passed: text6000, save7000, stable replay, history, multipart VietQR ENOUGH_INFO/amount500000. Development remote mode remains enabled; production build remains local. See docs/remote-chat-integration.md for capabilities and AI endpoint information still needed.

## Update — 2026-11-16: SRS draft flow, mock and Spring AI

User selected SRS alignment through the reviewable draft, AI mock fixes and Spring AI. Source versions checked again: Mapping v16, one-turn v6, AI v6, SRS v4, SRS FE v3; no newly published version detected. This implementation does not execute transfers or MFA.

| Command actually executed | Result |
| --- | --- |
| `powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 verify -q` | exit 0; **56 Java tests**, 0 failures/errors; executable JAR |
| `npm.cmd test` in ai-mock | **14 pass**, actual ephemeral HTTP server, 12 published JSON fixture responses checked |
| `npm.cmd test` in frontend | **20 pass**, including typed edits, null active marker/history, image capability and late-response tests |
| `npm.cmd run build` in frontend | TypeScript + Vite production build pass |
| `node scripts/generate-contracts.mjs` | regenerated both OpenAPI contracts and 12 understand fixtures |
| `java scripts/GenerateOcrFixture.java contracts/fixtures/images frontend/public/fixtures` | generated deterministic synthetic OCR PNG |
| `scripts/mvn.ps1 dependency:resolve -U -q` outside sandbox | Spring AI 1.1.5 BOM/model + dependencies resolved from Maven Central; initial sandbox network attempt was denied |
| `scripts/start-local.ps1 -SkipBuild -AiTimeoutMs 500` | separate mock + packaged Java + Vite started; 500ms deadline used only for fast timeout smoke |
| `CHAT_BASE_URL=http://127.0.0.1:5173 node scripts/smoke.mjs` | **13 groups pass** through Vite → Chat → configured Spring AI Model adapter → separate HTTP mock |
| recursive `.local/images` scan after smoke | zero `.aes` artifacts |
| CUA surface inventory and opening in-app browser | no browsers/apps connected; `Browser is not available: iab`; no live browser QA claimed |

After smoke, the owned processes were restarted with default `AI_TIMEOUT_MS=17000`. A fresh Vite-proxied `Chuyển mẹ tiền chợ` -> `1tr2` probe returned ENOUGH_INFO, 1,200,000 VND and the same draft ID. Runtime open capabilities returned text_limit=500/image_limit_bytes=2097152/image_enabled=true. Local Flyway reports schema version 2. Demo is left running at http://127.0.0.1:5173.

Baseline before changes: mock8/frontend12 passed; Java42 had four existing i18n failures. These now pass through locale-aware copy/header/body handling; replay still returns original stored text.

Fail-first evidence: whole shorthand amounts and first-turn 500k; mock none/cancel/history wire; numeric schema_version coercion; processor other/none/cancel/new_recipient/current-image/error/safety; typed edit policy; frontend typed form/marker/config; persisted failed-image cap. The independent final review found three P2 bugs (negated cancellation/person Huy, stale beneficiary options after partial recipient entry, invalid bank evidence clearing a verified bank). All three reproduced RED and passed after fixes. A named unsupported recipient now starts a fresh incomplete draft rather than inheriting the previous recipient.

Functional coverage includes 500k/1tr2/12tr5/2 củ, local actions without AI, K1–K5 fake balance/limit/risk, source change, closed draft persistence and historical markers, image failure cap/replay/text fallback, QR fallback/conflict, synthetic OCR by hash, privacy headers/payload and technical AI errors.

Limits: H2 + process-local lease was used. V2 image-counter migration ran under H2; Oracle V2 and Redis across multiple instances were not run. The browser was unavailable. General-purpose OCR and real AI integration require later contract/infrastructure verification. Minimum 2,000 VND and 2 MiB image limit are explicit configurable demo choices resolving conflicting sources, not bank policy claims.

## Update — 2026-11-16: documented response mapping

Live-read Mapping v16, one-turn v6, SRS FE v3 and SRS v4; decisions and scope gaps are in [chat-response-matrix.md](chat-response-matrix.md). The AI client/mock integration was deliberately left unchanged as requested.

- `powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 verify -q`: exit 0; **37 Java tests** (prior 28 + 9 response-mapping tests), executable JAR produced.
- `npm.cmd test` in frontend: **12 tests pass**, including 6 state/retry tests and 6 SSR/response-input tests.
- `npm.cmd run build` in frontend: TypeScript and Vite production build pass.
- `npm.cmd test` in ai-mock: **8 tests pass**; no mock behavior edits in this update.
- `node scripts/generate-contracts.mjs`: Chat schema adds TB metadata, severity, field/source state, bank options, review gate and amount suggestions. AI schema unchanged.
- `CHAT_BASE_URL=http://127.0.0.1:5173 node scripts/smoke.mjs`: all 10 groups pass through Vite → Java → separate mock. New assertions verify question TB codes, new-recipient warning, QR source, failed inquiry field errors, amount suggestion version and verified amount selection ACTION.
- Local demo restarted with new packaged backend. A 500ms AI deadline was used for fast timeout smoke; normal local runtime uses the default 17s deadline afterward.

Response tests cover all 7 incomplete bank/account/amount combinations, missing source, default content, contact-not-found guidance, ready gating/safety/new-recipient copy, QR/contact message selection, generic amount choices, beneficiary choice interrupting/resuming amount choice, and explicit recipient corrections changing the origin message.

Fail-first review regressions: stale amount option type on beneficiary selection and stale contact origin after explicit correction. Both fixed and covered in the final suite. Oracle/Redis multi-instance and actual browser interaction/layout remain unverified; SSR tests are not browser QA. Deferred AI validation/evidence/state-transition findings remain documented and unresolved, not hidden by the presentation update.

## Original run

Environment: Windows 11 PowerShell, Microsoft OpenJDK **21.0.11**, Maven **3.9.9**, Node **22.14.0**, npm **10.9.2**. Maven's initial `JAVA_HOME` pointed to Java 17; `scripts/mvn.ps1` selects the Java executable from PATH and places downloaded dependencies in `.cache/m2`.

## Executed checks

| Actual command | Result |
| --- | --- |
| `powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 verify -q` | Passed; 28 Java tests, no failures/errors, executable JAR produced |
| `npm.cmd test` in `ai-mock/` | Passed; 8 tests against an actual ephemeral HTTP server |
| `npm.cmd test` in `frontend/` | Passed; 6 controller behavior tests |
| `npm.cmd run build` in `frontend/` | Passed; TypeScript and Vite 6.4.6 production build |
| `java -cp .cache/m2/com/google/zxing/core/3.5.3/core-3.5.3.jar scripts/GenerateVietQr.java contracts/fixtures/vietqr frontend/public/fixtures` | Produced actual QR PNGs and matching TLV payloads |
| `node scripts/generate-contracts.mjs` | Generated both demo OpenAPI files and 5 understand fixtures |
| `powershell -ExecutionPolicy Bypass -File scripts/start-local.ps1 -SkipBuild -AiTimeoutMs 500` | Started separate Node mock, packaged Java Chat and Vite on loopback |
| `node scripts/smoke.mjs`, with `CHAT_BASE_URL=http://127.0.0.1:5173` | Passed all 10 groups through Vite proxy → Java → separate HTTP mock |
| HTTP GET `http://127.0.0.1:5173/` and `/fixtures/vietqr-amount.png` | Both 200 |
| Recursive inspection of `.local/images` after smoke | No `.aes` temporary image files left |
| `powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1` outside sandbox | Verified process identities and stopped the three owned demo processes; rerun startup script to use the demo |
| `docker compose config --quiet` outside sandbox | Passed; validates Compose syntax/configuration only |
| `docker version` outside sandbox | Docker client available, daemon pipe `dockerDesktopLinuxEngine` absent; no Oracle/Redis runtime available |
| Browser runtime selection plus documented troubleshooting discovery | No connected browser available (`[]`); visual/DOM interaction QA unavailable |

Java suite: API 12, HTTP AI client 2, amount parser 1, VietQR 6, encrypted image store 7. Expected JDK/Mockito ByteBuddy dynamic-agent and CDS warnings do not indicate test failures. The final API regression also verifies that `last_question.asked_fields` names only the field currently being requested, while `missing` retains all missing fields.

## Exercised behavior

- Two-turn `Chuyển mẹ tiền chợ` → `500k` updates the same draft ID, increments the version, preserves the official destination name and renders a complete reviewable draft.
- Lost-response retry returns the committed response, including the same server IDs/version; changed payload under the same client ID conflicts.
- Concurrent retry receives `409 TURN_IN_PROGRESS`, keeps its immutable payload and replays the completed technical-error result afterward.
- Expired attempt takeover reuses the original user message, fences late completion and permits only one final result; close fences a slow in-flight worker.
- All Chat endpoints isolate fake owners. Invalid auth, malformed and foreign cursors are rejected. History `limit=2` remains chronological and duplicate-free across a concurrent insert.
- Empty contacts support separate bank → account → amount turns and direct bank/account/amount entry. Unknown lookup pairs stay incomplete. Duplicate alias selection is scoped to chat/draft/version.
- Explicit destination entry resolves old alias choices. Explicit MB recipient correction takes precedence over a saved alias. Differing verified amounts invalidate a previously complete draft.
- Actual VietQR PNGs cover amount, no amount, no amount plus caption, follow-up amount, conflicting amount, HTTP error and timeout fallback, bad CRC and unrelated image rejection.
- AES-GCM ciphertext only, nonce uniqueness, tamper detection, error/success cleanup and lock-protected stale cleanup are covered by helper tests. Image validation/decoding uses memory-only ImageIO streams.
- Frontend tests cover immutable retries, pending 409, POST/history merge, late responses, session changes and ACTION presentation-label separation.

## Limits and deliberate defaults

**Oracle migration execution, Redis leases across multiple instances and browser layout/scroll behavior were not verified.** H2 in Oracle compatibility mode and a process-local lease are explicitly selected only by `local`. `demo` selects real Oracle/Redis and cannot silently fall back to H2. Compose is provided for the required infrastructure verification.

No upstream source/contracts or Git repository existed initially. OpenAPI is a locally authored demo subset derived from readable Confluence, not a copy of the absent generated upstream AI contract. OCR extraction for non-QR images, transfer execution, MFA, reopening closed chats and image recovery from history remain outside scope.

Recovery requires retry with the original `client_msg_id` and payload after the turn deadline; new IDs cannot skip a crashed PROCESSING turn. Draft versions increase monotonically within a chat, including new draft IDs. Orphan encrypted images from process death are eligible for lock-protected cleanup after 24 hours.

During development, failure-first regressions exposed and fixed amount ambiguity, account numbers misread as amounts, stale beneficiary options, explicit recipient corrections overwritten by aliases, and ACTION UI labels leaking into wire payloads. Windows startup argument grouping was also corrected. Startup copies the JAR to `.local` so subsequent packaging does not collide with Windows file locks. Shutdown refuses to discard its process record when process identity cannot be verified.

## Remote AI verification — 2026-11-17

- User supplied AI origin and internal key; stored only in ignored `.local/ai-remote.env` (excluded from Docker context too).
- Direct `POST /internal/ai/v1/understand` with `X-Internal-Key` returned 200, schema_version 1, prompt_version `understand.v3`. Public `/openapi.json` returned 404; a published remote schema remains unavailable.
- `scripts/start-local.ps1 -SkipBuild -RemoteAi` launched only Java and Vite, without AI mock. Vite serves local Chat mode despite the separate remote-Chat frontend env configuration.
- `node scripts/remote-ai-smoke.mjs` PASS: proxy -> Java Spring AI -> remote AI, two-turn same-draft completion to 500000 VND, exact replay, history limit=2 and real QR PNG. The first invocation raced Java startup and got a proxy connection-refused response; rerun after the startup log reported ready passed.
- PowerShell parser and Node syntax checks passed for the changed startup/smoke scripts. Java adapter code and its DTOs did not require changes; no new full unit-suite run for this configuration-only integration.
- Live Oracle/Redis, browser visual QA, full remote field/intent/image/error coverage and production deployment remain unverified. VietQR success alone does not prove remote OCR coverage.

## SacomPay mock catalog integration — 2026-11-17

- `node scripts/refresh-demo-fixtures.mjs` obtained a fresh demo token in memory, then captured all23 banks,8 saved beneficiaries and63 inquiry accounts as UTF-8 classpath resources. Pagination totals match captured lists; no bearer is persisted. Bank aliases/provider codes map to Napas BINs;22 banks are transferable, EWDEMO is unsupported.
- New default dataset `sacompay`: Mẹ is VietinBank/107870001234/NGUYEN THI MAI; VCB0123456789 is NGUYEN VAN CUONG. Anh Nam yields two choices (MBB/BIDV). `legacy` remains an explicit dataset for the original regressions. Source accounts, balances and daily limits remain artificial fixtures.
- Failure-first catalog tests caught old mother/name data, missing aliases/banks and rejected virtual accounts. QR, frontend and AI mock regressions were also observed red before implementation. Text/edit validation now preserves6–34 alphanumeric characters with at least one digit; QR structural validation preserves1–34. Genuine CAKE QR is covered by the decoder regression.
- Actual remote AI returned500000 with full-sentence evidence “Chuyển Anh Nam500k”; Chat previously rejected it as a non-token. Added independent sentence-evidence parsing and a pipeline regression. Review caught mixed-unit/bare alternatives; observed the new rejection test fail, then masked verified monetary tokens, excluded labelled account IDs and rejected unexplained residual digits. Numeric bank codes without sufficient context conservatively require clarification.
- Final `scripts/mvn.ps1 verify`:64 Java tests, zero failures/errors, packaged JAR. `npm test` in frontend:39 passing; production build passed. `npm test` in ai-mock:15 passing. PowerShell/Node syntax checks passed. UTF-8 nickname check and scan for JWTs/key-variable exposure in fixtures/build passed.
- Expanded `node scripts/remote-ai-smoke.mjs` passed through Vite -> Java/Spring AI with both AI mock and remote AI: same-draft mother completion500000, replay, history limit2, genuine VCB QR with updated official name,22 bank options, duplicate Anh Nam selection, TCB name lookup, CAKE virtual account, unknown pair stays incomplete and risk account closes draft. Final restart leaves only Java/Vite running with sacompay data and remote AI at http://127.0.0.1:5173.
- One early remote smoke returned CHAT before diagnostic output was added; later reproductions identified the sentence-evidence issue and final full runs passed. This is functional verification, not a remote availability or latency guarantee. Oracle/Redis and browser rendering/scroll QA remain unverified. BLOCKED/RISK_WARNING both close unsafe drafts; SLOW_INQUIRY remains static, TRANSFER_FAILED is outside the draft-stage scope.
- Read-only review's important findings (default smoke mismatch and mixed numeric evidence) were fixed; follow-up review found no further important issue. No commit/merge was possible because this workspace has no Git repository.

## Chat questions visible in the viewport — 2026-11-17

- Re-read SRS2122383948 v4, SRS FE2480898317 v3§3.2 and Mapping2500788329 v16 C06 through the Confluence connector. These require missing-information responses/supplementation; SRS distinguishes amount-only chat input from multi-field forms.
- Chrome is installed locally; optional playwright-core was installed only under ignored `.cache/browser-check`, without changing product dependencies. Headless Chrome used a temporary profile and the local demo, never a personal browser session.
- Reproduced the reported issue: the actual question “Quý khách muốn chuyển bao nhiêu?” existed in DOM but was at y=-575..-552 while the chat viewport was210..705. Auto-scroll to the bottom of a tall draft and always-open form hid the reply. The prior API/SSR checks did not catch viewport visibility; this was a real UI defect.
- RED observed for the new amount-only form test and browser viewport assertion. Fixed `ChatPanel`: align the start of a new Sami reply if scrolling to the end would clip it; preserve the history-prepend anchor priority and send/action follow behavior. Hide the full form only for pending amount-only drafts with no error/warning; error recovery and complete-draft edits retain the form.
- GREEN: all40 frontend tests and production build passed. `node scripts/browser-chat-smoke.mjs` passed8 live browser cases (1440×900 and390×844; missing amount, ready, missing bank, missing account), using the running Java/Spring AI/remote AI flow. No page errors were observed; test sessions were closed. Screenshots under `.local/chat-*.png` were visually inspected before/after for the amount question.
- Read-only review found no important regression. Browser history-prepend behavior was not re-exercised by this new script; its anchor branch is unchanged and existing frontend state/history tests pass. Changes are running in the local Vite demo; Azure web deployment was not modified.

## Banks and saved beneficiaries on the UI — 2026-11-17

- Added `GET /sami/v1/demo/catalog` through a typed local/demo-only controller. Existing demo authentication protects it; responses use `Cache-Control: no-store`. Projection uses the selected fixture/owner, returns only display bank/beneficiary fields, and does not open a chat, mutate DB state or call AI. OpenAPI generation includes the endpoint/schema.
- Added the responsive “Người thụ hưởng & ngân hàng” directory on the local dashboard with a navigation link, accent-insensitive search, name/STK/provider/BIN filtering, exact copy actions, duplicate-name labels and unsupported-bank status. Default data is 8 saved beneficiaries and 23 banks (22 transferable). Empty and duplicate profiles show 0 and 9 saved entries respectively. Profile-keyed remounts and abort signals prevent late old-profile responses from replacing current data. Remote Azure Chat mode does not display this local directory.
- RED observed: authenticated endpoint returned 404 before implementation; browser regression timed out because the directory did not exist. Review found that legacy MBB copy values did not resolve to a bank; a new test reproduced null versus970422 before the alias fix. That regression now checks all supported displayed provider codes in both datasets.
- Final `scripts/mvn.ps1 verify`: 66 Java tests, zero failures/errors, packaged JAR. Frontend `npm test`: 40 tests passing; production build passed. `node scripts/browser-directory-smoke.mjs` passed on real local APIs in temporary-profile Chrome at 1440×1000 and 390×844: load, accentless/name/account/bank search, duplicate entries, no results, clipboard equality including leading zeros, unsupported wallet, profile switching and no horizontal overflow. No page errors were observed.
- Desktop/mobile screenshots were inspected under `.local/directory-*.png`; mobile list height was reduced and focus styling adjusted for readability. Browser test syntax and public-build JWT/key-variable scans passed. A final read-only review found no remaining important issues. API failure/retry and clipboard-denial UI paths exist but were not exercised by this browser script.
- Final restart uses the verified JAR with sacompay data and remote AI. Catalog readiness confirmed 23 banks / 8 beneficiaries at http://127.0.0.1:5173. Oracle/Redis integration and Azure deployment remain outside these checks.

## Rejected draft fields / objection — 2026-11-17

- Read AI specification page2500624558: objection carries field/claim/evidence; supported fields are bank,account_no,amount,reference, and unknown fields are ignored. Added typed preservation/validation in the Spring AI model and a real HTTP client regression proving the object reaches Chat.
- Chat now invalidates rejected values, dependent official recipient names, obsolete choices and provenance. Explicit text objections have a bounded Vietnamese fallback; valid AI objections require evidence from the current text. An unspecified “Sai rồi” asks which field, preserves existing values but sets review_ready=false. Valid form corrections resolve outstanding clarification/reference flags. Replacement candidates still pass existing evidence, amount, bank and lookup verification.
- RED observed for missing invalidation, old-value refill, form-flag persistence, different rejected values and whole-sentence rejected evidence. Review findings were reproduced and fixed. Candidate evidence overlap with explicit rejected clauses is checked; numeric punctuation is preserved. Local negation is scoped by clause/field, so rejecting bank does not clear an amount the user said was correct. Positive “Sai số tiền, sửa thành600k” remains covered.
- Final Maven verify: 70 Java tests, zero failures/errors and packaged JAR. AI mock suite15 tests passed after contract regeneration. No frontend source changed in this task; frontend suite was not rerun.
- After loading the final JAR, `node scripts/objection-smoke.mjs` passed through Vite -> Java/Spring AI -> remote AI: QR-seeded draft, amount objection without replacement, committed replay, verified600k replacement, rejected bank/name cleared, form recovery, unspecified rejection blocks readiness and asks clarification, rejected recipient clears bank/account/name. Same-draft identity and replay were verified; smoke session was closed. Final runtime remains sacompay + remote AI on http://127.0.0.1:5173.
- Follow-up read-only review confirmed the reported whole-sentence evidence case is addressed. This does not claim exhaustive natural-language objection recognition. No old-image reread, real transfer, Oracle/Redis run or Azure deployment was added. Demo question codes are used where the source lacks a complete official TB-05 template.

## Java package refactor — 2026-11-17

- Split the flat `vn.sacompay.chat` namespace into api, application, transfer, persistence, coordination, ai, config, demo, media, message, security and support. ChatApplication remains the component-scan root. Moved all nine test classes, preserving their assertions.
- Extracted the existing top-level ApiErrors and ChatLocaleConfiguration into separate files. Relocated both action-validation methods unchanged from ChatRepository to transfer.DraftActions to avoid a transfer -> persistence cycle. Cross-package visibility and three fixture policy getters are the only other structural accommodations; no business-rule changes were introduced.
- Saved an ignored before-edit snapshot. Normalized source audit passed for 28 existing class bodies, both relocated validation methods and all nine tests. The comparison accounts for package/import/access changes, getter access and validator relocation while preserving literals and SQL tokens. SHA-256 inventory comparison confirmed all main resources and contracts unchanged; project package imports have no cycles.
- Baseline and post-refactor `powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 clean verify` both passed: **70 Java tests**, zero failures/errors/skips, executable JAR produced. Clean packaging contains only ChatApplication in the original root package, with no stale flat-package classes.
- Restarted the rebuilt packaged app with sacompay fixtures and remote AI. `node scripts/remote-ai-smoke.mjs` passed same-draft completion, replay/history, QR, duplicate selection, supported banks, official-name lookup, virtual accounts, unknown lookup and risk handling. `node scripts/objection-smoke.mjs` passed rejected amount/bank/recipient, verified replacement, clarification, form recovery and replay.
- `node scripts/browser-directory-smoke.mjs` passed against local APIs in temporary-profile Chrome at 1440px and 390px: catalog load, search, exact copying, unsupported-bank display and profile isolation. No frontend or AI mock source changed; their unit suites were not rerun for this Java-only refactor.
- Final read-only review found no important issues in component scanning, bean names/profiles, routes, resource references or validator behavior. Updated README source links and package map. Local demo remains at http://127.0.0.1:5173; Oracle/Redis and Azure deployment were not revalidated or changed.

## Document recheck and source formatting — 2026-11-18

- Fetched nine published Confluence pages: SRS v4, SRS FE v3, Mapping v16, AI v6, one-turn v6, SAS v8, API list v3, send-message API v4 and integration v4. Core versions remain unchanged. The legacy API-Chat-03 page returned 404; this limitation is recorded in source-audit.md. The previously agreed milestone remains UI -> reviewable transfer draft.
- Formatted Java main/test and Java fixture-generation scripts with fmt-maven-plugin2.29 / Google Java Format1.28.0, AOSP style. Added a verify-phase format check. Formatted React/TypeScript/CSS, the AI mock and Node development scripts with Prettier3.6.2, pinned in a separate root development-tools package/lockfile. Added editor settings and documented write/check commands. Runtime dependencies and package boundaries are unchanged.
- Before-edit snapshot and comparison passed: all40 Java files have identical code tokens, including string/SQL literals;26 JavaScript/TypeScript files produce equivalent emitted ASTs after normalizing adjacent JSX text chunks/parentheses;2 CSS files differ only in layout and equivalent quote/number/final-semicolon spelling;8 main resources have identical SHA-256 hashes. POM XML comparison passes after excluding the one added formatter plugin. Contracts were not regenerated and no business-rule fix was needed in this document pass.
- Baseline and final `powershell -ExecutionPolicy Bypass -File scripts/mvn.ps1 clean verify`: **70 Java tests**, zero failures/errors/skips, executable JAR; final Java style check processed40 files with0 non-complying. `npm.cmd run format:check` passes. Baseline frontend suite40 passed; final `scripts/check.ps1 -SkipBackend` passed AI mock15, frontend40 and production build.
- Rebuilt packaged runtime, legacy fixtures and separate HTTP AI mock: `node scripts/smoke.mjs` passed all13 groups, covering same-draft completion, replay/conflict/ownership, interleaved cursor history, empty/duplicate contacts, stale choices, recipient/amount corrections, concurrent turns, AI errors, actual PNG QR variants and fallback, policy, cancellation, synthetic OCR, image-attempt cap and closed sessions.
- Restarted with sacompay fixtures and remote AI: remote-ai-smoke and objection-smoke both passed. Verified500000 VND completion, official recipient names, replay/history, QR,22 supported bank choices, duplicate selection, virtual accounts, unknown lookup, risk closure and rejected amount/bank/recipient recovery.
- Temporary-profile Chrome: browser-chat-smoke passed8 cases (1440px and390px, missing amount/bank/account and ready draft), with the actual response question visible in the viewport. Browser-directory-smoke passed both desktop/mobile catalog/search/copy/unsupported-bank/profile-isolation cases.
- Initialized local Git on main using the existing configured author identity. Candidate-file scan found no copies of configured private keys/passcodes/tokens, JWTs or PEM private keys. Local env files, .local, dependency caches, build output and generated IDE hook artifacts remain excluded. No remote repository or push was added.
- Fresh read-only review found no actionable issue in the current task delta. The reviewer independently confirmed40 unchanged Java token streams and8 unchanged resource files, checked formatter/build settings, staged inventory and selected action/replay/history paths, and assessed the change as suitable for the local commit. Confluence/contract checks were performed by the primary agent; Oracle/Redis and production readiness remain unverified.
- Local demo remains at http://127.0.0.1:5173 using Java/Spring AI, sacompay data and remote AI. These checks do not validate live Oracle/Redis or deploy Azure services; confirmation, MFA and actual transfer execution remain outside the agreed draft milestone.

## Typed AI response through business processing — 2026-11-18

- AiClient.Answer now carries UnderstandModel.Understanding directly. TransferProcessor and Objections use record accessors and typed Candidate lists, without converting the response back to a JSON tree. The strict JSON validator remains at the HTTP boundary; request/response wire shapes are unchanged.
- Candidate.value uses ordinary Java Object (the contract permits a number or string). Exact BigDecimal-to-long conversion rejects fractional/overflow values; strings preserve leading-zero account numbers. Objection filtering copies fields into a new record; image exclusion preserves the original response. Missing optional image status retains the previous processing-gate behavior.
- Clean Maven verify passed72 tests with0 failures/errors/skips and41 format-compliant Java files. New regressions cover exact numeric conversion, leading zeros, optional defaults and image-filter copy behavior. Existing AI HTTP validation, objection, QR and replay tests passed. No frontend source changed or frontend suite rerun.
- Restarted the packaged app with sacompay data/remote AI. remote-ai-smoke and objection-smoke both passed, including same-draft completion, official lookup, replay/history, QR, virtual accounts and correction recovery. Independent read-only review found no important actionable regression.
- Gson is not a runtime dependency in this checkout; the boundary codec remains Jackson. The DTO fields no longer contain Jackson JsonNode types, so a Gson integration can use the same records while retaining strict boundary validation and an exact numeric policy. README distinguishes this possibility from an enabled Gson implementation.

## Spring Data JPA project standard — 2026-11-18

- Replaced the JDBC starter with Spring Data JPA under the existing Spring Boot BOM. Mapped all four existing Flyway tables with JPA entities, explicit columns/CLOBs and a composite draft-version key; added four JpaRepository interfaces. ChatRepository remains the application's facade, using derived queries and JPQL updates. Production source contains no JdbcTemplate or native SQL.
- Kept separate TransactionTemplate start/finish transactions, now backed by JpaTransactionManager, and no transaction spanning AI. Session serialization uses PESSIMISTIC_WRITE; JPQL keeps conditional attempt token, deadline, state and draft-version checks. Cursor history still uses sequence keysets, fetching limit+1 rows. Open EntityManager in View is disabled; Hibernate validates and Flyway owns schema. No migration, fixture, contract or frontend file changed.
- New persistence tests first exposed the missing JPA infrastructure. A subsequent duplicate-ID regression failed because default assigned-ID save used merge and could overwrite an existing message. Added Persistable state detection with lifecycle callbacks; inserts now retain duplicate-key protection. Composite draft history uses the same rule.
- Final clean Maven verify: **76 Java tests**, zero failures/errors/skips;51 Java files format-compliant, executable JAR produced. Four new integration tests verify large Unicode CLOB roundtrip, full rollback on sequence conflict, separate-transaction database row-lock blocking, fenced takeover/completion and no duplicate-ID overwrite of messages/draft history. Existing72 tests also pass.
- The rebuilt JAR started against the pre-existing file-backed local database with schema validation and no new migration. Packaged legacy AI mock smoke passed13 groups. Restarted with sacompay/remote AI: remote-ai-smoke and objection-smoke passed; temporary-profile Chrome browser-chat-smoke passed8 desktop/mobile cases.
- Independent read-only review found no important actionable issue. Managed entities can remain stale after bulk JPQL, but current facade code only uses snapshots and never mutates those managed instances afterward. No live Oracle validation, Oracle CLOB binding/locking or multi-instance Redis test was performed. No Azure deployment changed.
- Recorded JPA as the project persistence standard in AGENTS.md and updated the READMEs. An unrelated IDE vcs.xml staged independently during the task is preserved outside this task's commit. Local demo remains at http://127.0.0.1:5173 using JPA and remote AI.

## Lombok and named entity builders — 2026-11-18

- Added provided/optional Lombok1.18.42 from the existing Spring Boot BOM, explicit Maven annotationProcessorPaths and exclusion from the packaged runtime. No Spring Boot/JPA version changed.
- Four entities use @Getter and protected @NoArgsConstructor; @Builder targets their existing creation constructors. ChatRepository uses named builder calls with the same arguments. ACTIVE/PROCESSING/nextSeq2 defaults and assigned-ID lifecycle remain in the original constructors. Composite key keeps explicit equals/hashCode and gains generated getters/noargs/allargs constructors. AI records and existing constructor callers remain compatible.
- `scripts/mvn.ps1 fmt:format clean verify` passed **76 tests**,0 failures/errors/skips;51 Java files comply with formatting. Existing API tests exercise builders, and persistence tests still exercise constructor compatibility, duplicate-ID protection, row locks, CLOB and rollback. No frontend/mock source changed, and their unit suites were not rerun.
- Inspected the executable JAR: four generated entity builder classes, no BOOT-INF/lib/lombok jar. Restarted that artifact and passed remote-ai-smoke and objection-smoke against configured remote AI with sacompay data. Local app remains available at http://127.0.0.1:5173.
- Fresh read-only review found no actionable issue. No schema/contract/business-rule change or Azure deployment was added. The unrelated IDE file remains staged outside this task's commit.

## AI API model inventory and prepared DTOs — 2026-11-18

- Cataloged all three AI APIs described by AI specification page2500624558 v6: POST understand, answer and summarize. Existing understand request/response/Spring AI wrapper records remain unchanged. Added AnswerModels and SummarizeModels request/response/nested records, AiResponseMeta with exact BigDecimal cost, and the shared AiErrorResponse envelope. Added request builders and response extension tolerance.
- docs/ai-api-models.md lists every model and field/type, endpoint purpose, runtime status and current limitations, including understand's remaining Map-based substructures. Answer/summarize DTOs follow the document sections6/7; no published remote OpenAPI was available, so their full validation and transport compatibility are not claimed. They have no HTTP client, Spring AI bean or mock route; only understand is called by the running demo.
- `scripts/mvn.ps1 fmt:format clean verify` passed **79 Java tests**,0 failures/errors/skips,56 Java format checks and executable JAR. Three new serialization tests verify optional-key omission, history/turn shapes, response extensions, common error fields and metadata cost precision. Independent read-only review found no actionable issue.
- No active AI adapter, transfer flow, schema, fixture, local OpenAPI, frontend or mock implementation changed. No frontend/mock unit suite or remote answer/summarize call was run for this DTO-only addition. Gson remains unconfigured and untested here. Unrelated IDE/compiler/vcs and .vscode changes are preserved outside the task commit.
# Liquibase and Swagger — 2026-11-19

- Replaced Flyway dependencies/configuration with Liquibase4.31.1 from the Spring Boot BOM. XML changelog invokes the unchanged H2/Oracle V1/V2 SQL payloads. Hibernate remains validate-only. Fresh schema creation and opt-in adoption of recognizable legacy schemas are guarded separately; partial/unrecognized schemas halt. No destructive rollback is provided.
- Added springdoc2.8.14 Swagger UI, JSON and YAML endpoints. Runtime OpenAPI loads the packaged canonical Chat contract, preserving exact request/response schemas and bearer requirements. The five Chat operations have summaries, examples and integration documentation. Dockerfile includes the contract resource; no Docker image build was claimed.
- `scripts/mvn.ps1 fmt:format clean verify` passed **86 Java tests**, zero failures/errors/skips;60 Java files comply with formatting. New tests cover fresh/repeated migration, legacy V1/V2 preservation and opt-in, malformed/partial schema rejection, default uppercase and lowercase H2, Swagger contract/auth/UI/YAML. Mock15 tests, frontend40 tests and frontend production build also passed. Prettier check passed.
- Stopped the local demo before backing up `.local/chat.mv.db`. Migration on a disposable copy preserved complete row-content fingerprints:1464 messages,284 sessions,590 turns and509 draft versions. Adoption followed by repeat startup with adoption disabled passed. Then the final packaged JAR successfully adopted the original local database and restarted again without recreating schema. Backup location is recorded privately in `.local/liquibase-backup-path.txt`.
- Packaged legacy mock HTTP smoke passed13 groups. Default SacomPay fixture smoke and objection smoke passed using local AI mock. Chrome with a temporary profile loaded all5 Swagger operations, applied demo bearer credentials and executed open-chat with201; no page errors; the created session was closed. Screenshot: ignored `.local/swagger-ui.png`. Local demo remains available at http://127.0.0.1:5173, Swagger at http://127.0.0.1:8080/swagger-ui/index.html.
- Inspected the executable JAR: Liquibase, springdoc, canonical contract, changelog and H2 ServiceLoader extension are present; no Flyway runtime jar. The H2 extension changes identifier normalization only for lowercase JDBC metadata and delegates standard uppercase behavior to core H2. Oracle keeps core Liquibase behavior.
- Read-only review found no current blocker. The documented maintenance constraint is that future rename/drop migrations must update the baseline schema guard. Oracle/Redis integration remains unverified; Docker daemon was unavailable (missing docker_engine pipe). No remote AI, payment/MFA or deployment was added. Unrelated IDE files are excluded from this task's commit.

## Postman collection — 2026-11-19

- Added ordered Postman v2.1 collection and local environment covering all5 Chat OpenAPI operations, with28 requests in4 independent-session folders: main text/retry/edit/history, duplicate beneficiary selection, VietQR/text corrections and expected API errors. No upstream credentials or payment execution were added. PNG fixtures are embedded as base64, so image requests need no file mapping.
- Post-response scripts capture chatId, draftId/version, optionRef and cursor in collection variables; opening each folder creates a new runId and closing clears session state. Retry deliberately reuses the original ID/payload. Script variables are isolated from legacy Postman sandbox globals.
- Newman6.2.1 executed the actual collection against packaged local Chat and AI mock: **28 requests,73 assertions,0 failures**. A final two-iteration run passed **56 requests,146 assertions,0 failures**, verifying repeat-run context reset. Test sessions were closed by the collection. Integration guide and postman/README.md explain import, environment, exact order, expected errors and variable scope. Application behavior/source was unchanged; no Java/frontend suites rerun for this artifact-only addition.
# Separate bank catalog — 2026-11-20

- Removed the inline bank directory from draft presentation, frontend Draft type and generated Chat OpenAPI. React reuses the existing GET /sami/v1/demo/catalog request, passes supported banks separately into the slip form and falls back to code entry if the catalog is unavailable. Chat still validates bank codes and resolves beneficiary names.
- Existing stored draft state is cleaned when presented again. Legacy message/replay JSON is projected on read so old bank_options fields are not returned by history, replay or completed-turn recovery; persisted message/replay content remains unchanged. No migration or database rewrite was introduced.
- Regression tests first failed for the old inline field, legacy history/replay and UI without an external bank list. `scripts/mvn.ps1 package` then passed **88 Java tests**,0 failures/errors/skips; frontend **41 tests** and production build passed. An initial clean attempt could not delete target; package completed without deleting it. Unrelated formatter changes were verified against google-java-format output with matching flags and safely restored using SHA-256 guards. Full-repository fmt verification is not claimed for the pre-existing unformatted files.
- Restarted the packaged local demo with SacomPay fixtures and HTTP AI mock. Updated fixture smoke passed; Newman ran **28 requests,88 assertions,0 failures**, including absence of inline catalogs in POST/retry/history. Temporary-profile Chrome passed all **8 desktop/mobile cases**, including selecting a bank loaded from the separate catalog API. No real AI/payment/Oracle/Redis validation or deployment was added.
## Simplified Chat response — 2026-11-20

- Completed POST turns now have only chat_id,turn_id,phase,image_enabled,user_message,assistant_message. Blocks and active_draft live only inside the assistant message; draft status lives inside the transfer_draft block. Stored history keeps the same message shape, IDs and sequences. Existing replay responses are projected to the current envelope on read, preserving any nested marker (including null) and leaving stored JSON unchanged.
- Updated the frontend model, delivery controller and Azure adapter normalization; the controller merges the two returned messages directly. Prepared v2 DTO/converter, generated local OpenAPI, local Postman scripts, adapter/mock smokes and integration documentation follow the same layout. Raw Azure/AI service contracts were not changed.
- The new six-field API regression failed before implementation; frontend adapter assertions also failed on the previous layout. Final `scripts/mvn.ps1 package` passed **89 Java tests**,0 failures/errors/skips, and frontend **41 tests** plus production build passed. Persistence coverage includes legacy replay normalization without rewriting DB; API coverage verifies the returned assistant message equals its history item.
- The packaged JAR passed legacy mock **13 groups** with a500ms AI deadline, then SacomPay fixture/objection smokes with the default local mock. Newman passed **28 requests,101 assertions,0 failures**. Temporary-profile Chrome passed **8 desktop/mobile cases**; Swagger displayed5 operations and successfully authorized/executed open-chat. Final local app uses SacomPay fixtures and HTTP AI mock. Fresh read-only review found no important introduced defects. No live Azure/Oracle/Redis deployment or real payment was performed; existing v2 conversion limitations outside the changed envelope were not addressed.
## Minimal four-table database — 2026-11-20

- Implemented the requested Confluence2542272525 minimal schema: session current_draft_id; one mutable transfer_draft row per draft_id; immutable message snapshots and completed-turn replay. Removed runtime draft_json/draft_version on session and the DraftVersion entity/repository. Each new draft starts version1; changes update the same row with chat ownership and expected version predicates.
- Turn state is PENDING/COMPLETE/FAILED. Completion and takeover check both base_draft_id/base_version and attempt ownership. An obsolete pending turn cannot be reclaimed against another draft with the same version. Close marks pending turns FAILED under the session lock; FAILED retry cannot restart work. Two short JPA transactions remain; no transaction spans AI HTTP.
- Liquibase V3 preflights legacy data before DDL, preserves latest full draft JSON per ID and all message/replay bytes, backfills pointers and base identities, then removes the obsolete storage. Nonlatest public business snapshots must already exist in history/replay or migration halts before destructive work. Private transient fields on old nonlatest drafts are not a separate audit store after this simplification. Added document constraints and removed the redundant descending history index. Oracle uses a row trigger for the COMPLETE/replay CLOB invariant and needs CREATE TRIGGER privileges; live Oracle remains unverified.
- Migration tests were RED before V3. Final Java package passed **96 tests**,0 failures/errors/skips. New coverage includes constraints, repeat startup, preservation/halt guards, mutable current row, immutable historical message, different-ID same-version fencing, FAILED/close and per-draft version reset. Review identified stale takeover and Oracle CLOB CHECK issues; both were fixed and source rereview approved. Only changed Java files were formatted.
- Stopped local services and backed up `.local/chat.mv.db` (path recorded privately in `.local/minimal-db-backup-path.txt`). A disposable copy migrated twice: SHA-256 of **2307 complete messages and927 replay values** unchanged; **397 latest draft JSON values** exactly unchanged. Then the original local database migrated and Hibernate validated successfully. Backup retained; no database reset performed.
- Packaged SacomPay/objection smokes passed; Newman **28 requests/101 assertions** and **8 Chrome desktop/mobile cases** passed. Legacy mock smoke passed **13 groups**, including QR, timeout, concurrency and retry. Final demo restarted with SacomPay fixtures and HTTP AI mock. No real transfer, live Oracle/Redis or SIT deployment was performed.
## Basic client draft payload — 2026-11-21

- Added BasicChatPayload as an immutable client-view projection. Drafts expose only draft_id, version, status, source_account, target_bank, target_account, beneficiary_name, amount, transfer_content and missing_fields. Sources, field decoration, review_ready, new-recipient flag, source lists/balances and action button configuration stay in internal state and are omitted from the public draft. Existing envelope, text/notices, options, amount suggestions and version fencing remain.
- New messages are stored/rendered using the basic view; legacy history/replay is projected when read without rewriting saved JSON. Internal transfer_draft validation/policy state remains complete. No schema migration or business-rule removal was introduced. Frontend retains compatibility with optional decorations from the separate remote adapter; its basic view needs none of them.
- API regression first failed on old metadata. Final Java package passed **97 tests**,0 failures/errors/skips; frontend **42 tests** and production build passed, including a minimal-draft render/edit regression. Full legacy mock smoke passed13 groups; SacomPay/objection smokes, Newman **28 requests/101 assertions** and Chrome **8 desktop/mobile cases** passed. A first smoke call raced Java startup and was rerun after readiness; final runs passed. Source contract, integration/design docs and Postman were aligned. Final demo runs SacomPay + HTTP AI mock.
## Remove retired ready-draft notice — 2026-11-21

- Removed the TB-30 producer from DraftPresenter and both Vietnamese/English copy entries. Other notices and transfer validation remain unchanged. BasicChatPayload filters only notice blocks carrying TB-30 in tb_code or code, including legacy history/replay; persisted JSON and user text are not rewritten.
- Regressions first failed for both ready-draft generation and legacy projection. Java package passed **98 tests**,0 failures/errors/skips. Legacy HTTP mock smoke passed **13 groups**, including the new assertion that a complete draft has no TB-30. Prettier check passed. No frontend, schema or OpenAPI shape change; those suites were not repeated. Demo restarted with SacomPay fixtures and HTTP AI mock.

## 2026-11-23 — image AI routing and transfer simplification

- Every accepted IMAGE, including QR-only, now calls AI understand. QR validation
  stays in Chat and fallback runs only after the AI attempt. Ordinary images and
  QR+text follow the same call path; completed retries still replay without AI.
- UnderstandResponse is shared directly. TransferDraft provides typed business
  access over the existing JSON document, preserving workflow metadata and using
  in-memory copies instead of JSON roundtrips. Action handling, candidate
  verification and image orchestration have separate methods/responsibilities.
- Removed duplicate messages/v2 endpoints and their DTO converter. Canonical
  POST/GET /messages and the existing six-field response remain unchanged.
- `scripts/mvn.ps1 clean package`: BUILD SUCCESS, 104 tests, zero failures/errors.
  Log: .local/image-ai-package.log.
- AI mock: 15 tests passed. Frontend: 42 tests passed and production build passed.
  Logs: .local/image-ai-mock-tests.log and .local/image-ai-web-tests.log.
- Packaged HTTP smoke with legacy fixtures: all 13 groups passed, including QR
  PNGs, AI HTTP/timeout fallback, replay, concurrency, history and image cleanup.
  Log: .local/image-ai-smoke.log.
- Newman with default SacomPay fixtures: 28 requests, 101 assertions, zero failures.
  Report: .local/image-ai-postman.json. Postman regenerated and demo restarted in
  default SacomPay fixture mode using the HTTP AI mock.
- No schema migration or live Oracle/remote AI validation was needed for this
  change. Public v2 clients must use the documented /messages contract.
## 2026-11-24 — Azure AI is the only runtime

- Deleted ai-mock runtime server/package/Dockerfile and its standalone tests, and
  removed the obsolete mock-control smoke script. No mock process, port 8091 or
  RemoteAi selector remains in startup/Compose. Java HTTP stubs are test-only.
- Java defaults to Azure AI and requires AI_INTERNAL_KEY. Startup loads the key
  from process environment or ignored .local/ai-remote.env; Compose requires the
  variable and can use that file with --env-file. No real key is committed.
- Live investigation found Azure HTTP 400 for message.text=null on QR uploads.
  Fixed AiClient to send an empty string when a caption is absent. Added an HTTP
  regression test that failed before the fix and passed afterward.
- Clean Maven package: BUILD SUCCESS, 105 tests, no failures/errors, recorded in
  .local/azure-only-final-package.log. Runtime configuration tests: 2 passed;
  frontend: 42 passed plus production build; Prettier check passed.
- Live Azure smoke passed through React proxy -> Java Spring AI -> Azure, covering
  text, same-draft fill, replay, history, QR-only, QR+caption, duplicate recipient,
  account edits, unknown lookup and risk closure. Smoke rejects AI error notices
  so a QR fallback cannot masquerade as remote success. Actual Azure response used
  prompt_version understand.v5. Log: .local/azure-only-live-smoke.log.
- Postman/Newman against the running Azure-backed app: 28 requests, 101 assertions,
  zero failures. Report: .local/azure-only-postman.json.
- The running local demo now has only chat and web processes. Business catalogs
  and destination lookup remain SacomPay fixtures; AI inference is remote Azure.
## 2026-11-24 — four banking HTTP mocks

- Added independent banking-mock on localhost:8092, with accounts, beneficiaries,
  banks and name inquiry. Internal demo key is separate from AI credentials.
  SacomPay snapshots supply 23 banks (22 supported), saved recipients and official
  destination names. Source accounts/balances are fake demo values.
- Fixtures delegates to BankingClient when BANKING_BASE_URL is set. Bank directory
  is cached; sources/beneficiaries/inquiry use HTTP. Unknown pairs return null only
  for HTTP 404; technical upstream errors throw rather than falling back locally.
- Added start-banking-demo.ps1 to orchestrate banking + existing Chat/React startup
  without replacing the user's in-progress AI/startup edits. Compose also wires
  the banking service. AI credentials never enter banking requests.
- Maven clean package: BUILD SUCCESS, 106 tests, zero failures/errors. Node mock
  tests 6/6 and runtime configuration tests 2/2 passed; Prettier check passed.
  Logs: .local/banking-package.log, banking-node-tests.log, banking-format-check.log.
- A pre-existing AiClient constructor change broke legacy test callers. An additive
  compatibility overload was left with the user's uncommitted AI work; that file
  and the other pre-existing AI/config/startup edits are excluded from this commit.
- Live Chat smoke passed with Azure AI and banking HTTP mock, including same-draft
  fill, QR/caption, history/replay, duplicate selection, virtual accounts, unknown
  inquiry and risk closure. Log: .local/banking-chat-live.log.
- Banking Postman collection: 7 requests, 13 assertions, zero failures. OpenAPI and
  standalone collection are generated by scripts/generate-banking-mock.mjs.
- The local demo runs chat, web and banking; use scripts/stop-local.ps1 to stop all.
- Chat Postman with banking HTTP mock: 28 requests, 101 assertions, zero failures
  (.local/banking-chat-postman.json). The default start-banking-demo command also
  rebuilt successfully with all 106 tests while BANKING_BASE_URL was set; test
  profile explicitly disables the banking URL to isolate legacy fixture tests.

## BankInfo/Bene ? 29/11/2026

- Split mock-backed HTTP clients with independent URL/key/timeout and typed response mapping. Processors now depend on BankingData; FE contract and DB migrations unchanged.
- Maven verify: 149 tests passed (`.local/banking-split-verify.log`). Banking mock: 7 tests passed.
- Standalone Spring application with an isolated in-memory DB and two mock servers using different keys: catalog calls passed for demo-alice, demo-empty and demo-duplicate. Temporary processes stopped (`.local/bankinfo-bene-smoke-result.log`). AI was not invoked by this catalog smoke.
- Read-only review: no actionable findings. Secret scan353 files PASS; git diff --check PASS. Production endpoint/auth/schema integration remains pending actual BankInfo/Bene contracts.

## Public build / generated OpenAPI ?30/11/2026

- Boot4.1.1, SpringAI2.0.3, springdoc3.1.1 and Jackson3 compile/run with public Maven dependencies. H2 local pinned2.3.232 after reproducing2.4.240 closed-session constraint errors in migration tests. Applied Liquibase files unchanged.
- Full Maven verify:149 tests passed (`.local/public-build-final-verify.log`); final Swagger-only verify after adding413/415 documentation:3 tests passed (`.local/public-build-release-verify.log`). Executable/source jars produced.
- Isolated application smoke: Swagger UI/JSON/YAML/grouped docs and exported spec, open/history/close chat and two independent BankInfo/Bene mock endpoints passed for three owners (`.local/public-build-final-smoke-result.log`). Temporary processes stopped. AI inference was not called by this application smoke; adapter/API test suites passed.
- Final exported OpenAPI validated with Ajv2020 against9 greeting/pending/ready/invalid draft cases. Review found and verified fixes for nullable refs and recursive polymorphic schema. No schema validator added to runtime dependencies.
- YAML placeholders preserved; secret scan358 files PASS; git diff --check PASS. Existing IntelliJ/demo processes and unrelated user changes preserved. Oracle integration remains unverified on live Oracle.

## OpenAPI-first and transfer chat handoff ?30/11/2026

- Maven reads src/main/resources/static/api.yaml, generates and compiles20 wire models, Chat/Demo APIs, controllers, delegates and ApiUtil. Handwritten delegate implementations call existing services. Full clean verify passed155 tests (.local/openapi-first-full-verify.log). Final Swagger-only verify passed3 tests (.local/openapi-first-release.log). Default target clean compile also passed.
- Typed generated response mapping preserves old JSON, including explicit draft:null, subtype fields and omitted optional null keys. Regression tests cover raw JSON presence/hash for retry and415 unsupported/413 empty-image handling before generated binding.
- FE51 tests and production build passed (.local/transfer-chat-release-tests.log and build log). Transfer cards/forms removed from chat; missing-field questions remain; ready drafts hand off to the existing confirmation view; editing/retry stays there. Topup card remains.
- Real Chrome + Azure + generated BE + independent BankInfo/Bene mock URLs passed4 flows: transfer/topup at375/1440. Transfer editing to600000 stayed on the business screen; returning to chat and reopening worked; demo confirmation sent no payment command. Swagger/source YAML and generated open/history/close/catalog routes passed (.local/openapi-first-e2e-verified.log). Test app/mock/browser/Vite processes were stopped; user IntelliJ untouched.
- JSON snapshot now comes directly from source YAML using a dev-only parser;9 JSON Schema positive/negative cases passed. It is not exported through the OpenAPI3.0 documentation generator. No runtime parser dependency was added to React/Java.
- Private credentials remain outside source/artifact filtering; secret scan and git diff --check passed. Oracle remains untested live; applied migrations and schema were unchanged.

## CamelCase Mobile?Chat ? 30/11/2026

- BE: 157 tests passed (0 failures/errors), isolated build at .local/camel-build; format check and package passed after formatting. Default generate-sources passed.
- FE: build passed, 50 tests passed.
- Postman: ChatPay 17 message bodies / 49 scripts and Topup 6 bodies / 17 scripts validated against current YAML snapshot / JavaScript compilation. Collections contain 39 and 13 total requests, including lifecycle/history.
- Chrome + real Azure + independent banking mock URLs on isolated ports/DB: transfer and topup passed at 375/1440 px, no chat form, missing hints, handoff, edit, demo confirmation, return/reopen. Temporary processes cleaned up.
- Restarted only recorded demo processes; confirmed camelCase open/close and banking catalog through FE proxy. Existing DB retained.
- Confluence SRS MOBILE version 15 updated; all 16 existing images retained.
- missingFields entries remain stable domain codes; upstream AI/banking/remote wire contracts remain separate.

## Standard Mobile headers — 30/11/2026

- BE: 161 tests passed, format/package verified in `.local/headers-build`.
- Header-specific replay regression: 15 targeted tests passed; changed trace/nonce/language headers preserve the original completed response for the same UUID/body.
- FE: production build and 51 tests passed. Postman UUID/transport tests passed for both collections.
- Chrome with real Azure: transfer/topup passed at 375/1440 px using isolated ports and in-memory DB; processes cleaned up.
- Header locale reaches AI; sensitive transport metadata is excluded. Required metadata mode and unsupported language errors tested.
- OpenAPI/generated sources and SRS MOBILE version 17 updated; 16 existing images retained.
- Signature cryptography, nonce replay protection, trusted proxy handling and production token validation remain integration work; demo presence checks are not security verification.

## Message timeline experiment — 30/11/2026

- Baseline committed on main as `1de55ca`; experimental changes remain uncommitted for review.
- BE: 164 tests passed, package/format checks passed in `.local/timeline-build`.
- Additional epoch-zero cursor and legacy snapshot regression checks passed after the final boundary fix.
- FE build and 52 tests passed; Postman UUID/transport tests passed.
- Chrome + real Azure + isolated ports/in-memory DB: transfer/topup passed at 375/1440 px; temporary processes cleaned up.
- Migration tests cover timestamp ties/backward clocks, removal of both ordering columns, unchanged stored payloads, repeat startup and legacy schema adoption. Existing changesets were preserved.
- Cursor v2 uses chat/timestamp/message ID. Old cursors must be discarded; no mixed deployment with the old schema writers.
- No migration was applied to the running file database. Oracle execution is not verified; test on a copy and back up before adopting the schema change.
- The service still owns durable session/draft/history/replay state in DB. This experiment removes counters, not persistence or concurrency controls.

### Local restart after user requested it

Rebuilt BE/FE, stopped only recorded demo processes, made and hash-verified the
cold DB backup `.local/backups/before-timeline-20261130-162556/chat.mv.db`, then
started the new build. Liquibase 005 completed successfully on the existing local
H2 database. Live UI proxy checks passed: no sequence, real Azure topup ready,
strictly ordered timestamps, identical replay and cursor history. Swagger returned
HTTP 200. The temporary verification chat was closed; other data was retained.

## Lựa chọn Mobile — 01/12/2026

Chỉnh sửa UX tiếp theo: nút chọn điền câu vào ô nhập và tự gửi TEXT qua AI. 55 test FE và production build đạt; Chrome ở 375/1440px xác nhận nội dung trong composer trùng tin USER, cùng draft được bổ sung rồi chuyển màn xác nhận. Bốn ca đều PASS, log `.local/options-text-smoke.log`. Postman folder 09/10 đã đổi sang TEXT. EDIT_DRAFT chỉ còn dùng sửa trên màn nghiệp vụ; kết quả ACTION bên dưới là kiểm thử phiên bản trước chỉnh sửa này.

Bản chạy local đã restart và kiểm lại bốn ca Chrome (hai nghiệp vụ × hai kích thước), đều PASS. Confluence SRS MOBILE đã đồng bộ phiên bản 21, giữ 16 hình minh họa. Kiểm cú pháp 68 request và 116 script Postman thành công; log UI local: `.local/options-live-smoke.log`.

Build Java biệt lập `.local/options-build`: 168 tests, 0 lỗi; frontend: 55 tests và production build thành công. Chrome headless kiểm chuyển tiền/nạp ở 375px và 1440px: lựa chọn → EDIT_DRAFT đúng version → màn xác nhận; nút tin cũ bị khóa, không có form trong chat. E2E dùng Azure thực, BankInfo/Bene độc lập và DB in-memory riêng; không dùng DB/IntelliJ của người dùng. Log: `.local/options-verify.log`, `.local/options-fe-tests.log`, `.local/options-fe-build.log`, `.local/options-e2e.log`. Postman đã sinh lại; không tuyên bố toàn bộ collection đã chạy live.

## 2026-12-05: lưu ảnh local trước khi gửi AI

- Thêm ImageStorageClient/LocalImageStorageClient trong client/storage. ChatService lưu bytes đã kiểm ảnh sau khi nhận lượt, ngoài transaction DB, rồi gửi nguyên Base64/text qua AI. PNG/JPEG được atomic write tại thư mục cấu hình; DB chỉ giữ metadata.
- Test IMAGE đã RED vì file không tồn tại trước triển khai. Sau sửa, 29 kiểm tra storage/API đạt: bytes gốc, hai chat cùng UUID, repeat write/replay, metadata-only DB, request sai chủ/ảnh lỗi, giữ ảnh khi AI lỗi và giữ phiếu khi đĩa lỗi.
- Full clean verify đầu đạt 298 tests; review độc lập phát hiện alias thư mục chat có thể trỏ sang chat khác trong cùng root. Test tái hiện bằng Windows junction đã RED; kiểm đường dẫn thực phải đúng chính thư mục chat đã sửa lỗi này.
- Full fmt/verify cuối BUILD SUCCESS, Maven exit 0: 299 tests, 0 failures/errors/skips; format check đạt. JAR tại .local/image-storage-build/sacompay-chat-service-0.1.0.jar; log .local/image-storage-work/verify-release.log. Layout 5/5 đạt; 121 hash OpenAPI/AI DTO/FE/Postman/migration không đổi; git diff --check đạt.
- Không thêm endpoint tải ảnh hoặc thay UI/lịch sử, không migration và không gọi Azure live trong lần này; API test dùng HTTP server kiểm bytes/Base64 thật. Không commit/restart hay tác động target/IntelliJ. Hướng dẫn cấu hình tại local-image-storage.md.
## 2026-12-05: IMAGE song song upload và AI

- Chỉ IMAGE submit lưu ảnh vào virtual-thread executor, AI giữ request thread để không mất customerId/ngôn ngữ. TEXT không submit lưu ảnh. Join trước transaction cuối; USER attachment.url/history/replay được ghi atomically sau fencing, không đổi bảng/migration.
- Thêm GET ảnh private no-store qua generated OpenAPI delegate, kiểm phiên/chủ/message và path containment. Giữ nguyên request gửi AI, bổ sung optional url và snapshot OpenAPI; Postman ChatPay có 4 bước GET ảnh, Mobile Topup có 1 bước.
- URL test đã RED trước sửa. 31 focused storage/API test đạt. Review phát hiện timeout upload dùng cả turn deadline sẽ không còn thời gian finish; test treo upload đã RED, sửa thành budget riêng mặc định 5s/tối đa nửa turn. Test upload muộn giữ nguyên DB/replay và một lần AI đạt.
- Full fmt/verify cuối BUILD SUCCESS, exit 0: 301 tests, 0 failures/errors/skips, format đạt; .local/image-storage-work/parallel-release.log. Layout 5/5 và frontend TypeScript/Vite build đạt. Không gọi Azure/Oracle live, không commit/restart hoặc tác động IntelliJ/MCP.
