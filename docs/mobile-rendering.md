# Mapping Chat → Mobile

Tài liệu tích hợp trên Confluence: [SRS MOBILE](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2552037508/SRS+MOBILE).

Mở rộng màn xác nhận: [thiết kế sửa form và đồng bộ kết quả](draft-lifecycle-design.md)
dùng hai API chung cho chuyển/nạp đã được triển khai trong OpenAPI runtime.

Nút chọn người nhận/mệnh giá gửi PATCH typed; không điền composer, không gửi TEXT
qua AI và không tạo tin USER. Chỉ nội dung khách nhập/ảnh dùng POST messages.

## Ai tạo câu hỏi và ai render UI?

**BE Chat Service tạo câu hỏi nghiệp vụ trong `messages[].text`. Mobile hiển thị
nguyên nội dung này, không tự ghép hoặc thay thế câu hỏi dựa trên `missingFields`.**

| Thành phần | Trách nhiệm |
|---|---|
| AI | Nhận diện intent và trích xuất dữ liệu từ text/ảnh; không tự phê duyệt dữ liệu nghiệp vụ |
| BE Chat | Kiểm chứng, tra cứu ngân hàng/tên chính thức, xác định `missingFields` và `status`, dựng câu hỏi `text` |
| Mobile | Render `text`; dùng dữ liệu typed để hiện/ẩn lựa chọn, hướng dẫn và điều hướng; không suy luận nghiệp vụ từ câu chữ |

Ví dụ dưới đây chỉ trích các trường liên quan từ một tin SAMI, không phải response
đầy đủ. Câu hỏi đã được BE ghép từ STK/ngân hàng đã kiểm chứng:

```json
{
  "text": "Quý khách cung cấp số tiền cần chuyển cho 107870001234 tại VietinBank nhé.",
  "draft": {
    "taskType": "transfer.domestic",
    "status": "PENDING_INPUT",
    "targetAccount": "107870001234",
    "targetBank": {"code": "970415", "name": "VietinBank"},
    "amount": null,
    "missingFields": ["amount"]
  }
}
```

Với ca này, Mobile chỉ hiển thị `text`, không tự tạo thêm câu “Bạn muốn chuyển bao
nhiêu?” và không render lại danh sách thiếu số tiền. Các nhãn/hướng dẫn tĩnh từ
`missingFields` ở những ca khác là phần UI bổ trợ, không phải tin SAMI mới và
không được ghi thêm vào lịch sử như câu trả lời của Chat.

Khi **khách bấm lựa chọn**, Mobile gửi giá trị typed bằng PATCH và merge một tin
SAMI trả về. Xem [quy tắc lựa chọn](draft-options.md).

## Đồng bộ giao diện Figma ngày 01/12/2026

Tham chiếu [luồng chuyển tiền Figma](https://www.figma.com/design/EAPNrzLwFFoyEuvZKk813U/3.-Squad-3?node-id=8238-43317).
Phần cập nhật UI không thay đổi request/response hoặc schema DB. Nguồn contract
vẫn là `sacompay-chat-service/src/main/resources/static/api.yaml`.

| Màn / tình huống | Cách hiển thị và thao tác hiện tại | Source FE |
|---|---|---|
| Chat text/ảnh | Tin USER dạng bubble; tin SAMI là text trên nền. Ảnh chọn hoặc dán vào ô chat có preview và nút bỏ ảnh trước khi gửi | ChatPanel, SamiBackground, SamiText |
| Thiếu cả ngân hàng, STK, số tiền | Hiển thị đoạn text đầy đủ từ Chat thành đoạn văn/danh sách; không thêm hướng dẫn lặp hoặc form | SamiText, DraftRequirements |
| Chỉ thiếu số tiền chuyển | Hiển thị câu hỏi có STK/ngân hàng do Chat trả; không thêm danh sách thiếu lặp | DraftRequirements |
| Các trường hợp thiếu khác | Hiển thị text của Chat và nhãn/hướng dẫn từ missingFields; không suy luận trường thiếu từ câu chữ | DraftRequirements, business-flow |
| Chọn người nhận | Thẻ “Chọn người thụ hưởng” với tên lưu, STK và ngân hàng; dữ liệu từ beneficiaryOptions. Bấm chọn gửi PATCH changes.bankCode/accountNo, sau đó ẩn lựa chọn | DraftChoices, ChatPanel |
| Chọn mệnh giá nạp | Chỉ hiện khi amount=null, có amountOptions và đã xác định SĐT/nhà mạng; defaultAmount chỉ là gợi ý. Bấm chọn gửi PATCH changes.amount | DraftChoices |
| Đủ điều kiện bàn giao | PENDING_CONFIRM, missingFields=[] và dữ liệu typed hợp lệ thì mở màn kiểm tra theo taskType; không hiển thị phiếu/form trong chat | business-flow, chat-state |
| Màn chuyển tiền | Hiện số tiền, người nhận, nguồn tiền/số dư và nội dung; form sửa đóng mặc định. Bấm các dòng thông tin hoặc nút sửa để mở form | BusinessConfirmation |
| Sửa thông tin | Gửi PATCH sửa phiếu với draftId/version/changes; chờ kiểm tra lại. Giữ hướng dẫn lỗi và retry trên màn nghiệp vụ | BusinessConfirmation, response-model |
| Lịch sử | Merge theo messageId, prepend tin cũ; không mở lại nghiệp vụ từ snapshot lịch sử, không hiện lại lựa chọn cũ | ChatPanel, chat-state |

`SamiText` chỉ định dạng danh sách và nhấn mạnh hướng dẫn ảnh, không đọc text để
quyết định nghiệp vụ và không render HTML từ server. Nền/icon/font dùng asset
local từ Figma. Biểu tượng ngân hàng dùng chữ viết tắt khi API chưa cung cấp logo;
không gán logo mẫu cho ngân hàng khác. Thanh trạng thái và bàn phím do hệ điều hành
hoặc trình duyệt cung cấp.

Màn kiểm tra trong React chưa gửi lệnh tài chính. Lưu người thụ hưởng mới, MFA,
thực thi và kết quả giao dịch trong thiết kế cần contract nghiệp vụ riêng.
Các nhãn xác nhận thử nghiệm chỉ thuộc ứng dụng React để kiểm tra tích hợp.

Kiểm chứng và ảnh chụp: [ghi nhận triển khai UI](superpowers/plans/2026-12-01-figma-transfer-ui.md).

Nếu chuyển tiền chỉ thiếu amount, Chat trả câu có ngữ cảnh: “Quý khách cung cấp
số tiền cần chuyển cho {targetAccount} tại {targetBank.name} nhé.” Mobile hiển thị
text này, không thêm đoạn DraftRequirements lặp lại. Nạp điện thoại cũng không
lặp DraftRequirements khi chỉ thiếu amount hoặc thiếu đúng phone_number/amount;
Chat đã trả đoạn hướng dẫn đầy đủ cho hai ca đó. Xem [luồng nạp](mobile-topup.md).

Trường hợp chuyển tiền thiếu cả bank/account_no/amount: Chat trả nguyên đoạn
“Sami cần thêm thông tin” với ba dòng theo thứ tự số tiền, STK, ngân hàng và hướng
dẫn chụp/gửi ảnh hoặc dán thông tin. Mobile chỉ hiển thị text, không render thêm
DraftRequirements cho ca này. Không có danh bạ mặc định khi khách chưa chỉ định
người nhận; vẫn có thể trả các ứng viên khớp tên nếu khách đã nêu người nhận.
Không thêm form trong chat. Case Postman 14 kiểm luồng bổ sung cùng phiếu.

## Lịch sử và cursor — dùng khi trao đổi với Mobile

- Trang đầu: GET /sami/v1/chats/{chatId}/messages?limit=2, không gửi before.
- Limit đếm từng tin USER/SAMI, không phải cặp hỏi–đáp; một trang có thể cắt giữa hai tin cùng lượt. Phạm vi hợp lệ 1–100.
- Server query limit + 1 dòng theo created_at giảm dần, message_id giảm dần. Với limit=2, lấy tối đa 3 dòng.
- Ví dụ thứ tự mới nhất là m6, m5, m4: server chỉ trả items=[m5,m6] (cũ → mới), hasMore=true, cursor lấy mốc m5, không lấy m4. Lần tiếp theo mới lấy m4 và các tin cũ hơn.
- Nếu chỉ lấy được 0–2 dòng: trả tất cả theo cũ → mới, hasMore=false, nextCursor=null. Trang cuối có thể vẫn có tin, không nhất thiết items=[].
- Mobile giữ nextCursor, cuộn lên thì GET cùng chatId với before=encodeURIComponent(nextCursor). Prepend các items, merge theo messageId và giữ vị trí cuộn.
- Chỉ cập nhật cursor tải cũ từ response GET; POST tin mới không trả nextCursor và không thay cursor đang tải cũ. Tránh gọi song song nhiều trang lịch sử.
- Khi refresh bỏ before để tải lại trang đầu; dùng cursor mới server cấp. Không dùng cursor của phiên khác. INVALID_CURSOR (400): bỏ cursor sai, tải lại trang đầu, merge chống trùng.
- Định dạng nội bộ hiện tại: Base64 URL-safe không padding của v2:{chatId}:{createdAtMillis}:{messageId}. Đây là định dạng nội bộ, không phải cơ chế xác thực; server vẫn kiểm chủ phiên và mốc DB. Mobile không tự dựng/giải mã cursor.
- Lịch sử cũ dùng ID dòng DB gốc để dựng cursor; ID công khai của USER có thể đã được chuẩn hóa sang UUID client. Mobile luôn gửi nguyên cursor thay vì dựng từ items.

Ví dụ envelope minh họa; items ở đây chỉ liệt kê ID để thấy thứ tự, không phải schema message đầy đủ:

```json
{
  "items": [{"messageId": "m5"}, {"messageId": "m6"}],
  "nextCursor": "<cursor-do-server-cap>",
  "hasMore": true
}
```

POST/GET đều dùng messageId ổn định để chống trùng. Lịch sử không hiển thị lại
option cũ và không ghi đè draft hiện tại bằng snapshot cũ.

Phần hiển thị hiện tại có hai lớp ở các ca thiếu thông tin thông thường: text
câu hỏi do Chat trả và nhãn/hướng dẫn từ missingFields do FE render. Riêng chuyển
tiền thiếu cả ba trường hoặc chỉ thiếu số tiền, Chat đã trả đủ hướng dẫn nên FE
không render thêm DraftRequirements. Nạp điện thoại thiếu đúng phone_number/amount
hoặc chỉ thiếu amount cũng dùng text đầy đủ từ Chat. Đây là ngoại lệ đã triển khai;
không áp dụng quy tắc “chỉ text” cho mọi intent hoặc mọi trường hợp.

Chat Service xác định câu trả lời `text`, thông tin thiếu và lựa chọn từ kết quả
AI cùng dữ liệu nghiệp vụ đã kiểm chứng. Mobile hiển thị nguyên `text`; không
phân tích câu chữ hoặc tự suy luận trường thiếu.

Chỉ lấy `draft` của tin SAMI mới nhất làm trạng thái hiện tại. POST trả hai tin
của lượt mới; Mobile merge theo messageId. USER.messageId bằng UUID viết thường
clientMessageId trong request; response không trả clientMessageId.

| Dữ liệu | Mobile xử lý |
|---|---|
| draft = null | Hiển thị tin nhắn; không hiện lựa chọn hoặc điều hướng |
| status = PENDING_INPUT | Hiện text/hướng dẫn bổ sung, kiểm điều kiện lựa chọn bên dưới |
| beneficiaryOptions có dữ liệu, thiếu targetBank hoặc targetAccount | Hiện người nhận theo displayName, bankName và accountNo |
| amountOptions có dữ liệu, taskType = mobile.topup, amount = null, có phoneNumber/providerCode | Hiện nút mệnh giá dạng 3 cột |
| defaultAmount thuộc amountOptions | Đánh dấu gợi ý; không tự điền/gửi |
| status = PENDING_CONFIRM, missingFields = [] và dữ liệu bàn giao hợp lệ | Sang màn xác nhận nghiệp vụ theo taskType |

Chỉ render lựa chọn trên tin SAMI mới nhất khi PENDING_INPUT và không chờ request.
Ngay khi bấm: ẩn lựa chọn và gửi PATCH với requestId UUID mới, version hiện tại.
Tin cũ không hiện lại nút. Nếu Chat chưa chấp nhận giá trị, tin SAMI tiếp theo có
thể yêu cầu chọn lại. Mệnh giá đã có thì không hiện lưới dù vẫn thiếu SĐT.

`missingFields = []` chưa đủ để điều hướng: số dư/hạn mức có thể khiến status
vẫn là PENDING_INPUT. PENDING_CONFIRM chỉ là đủ điều kiện bàn giao, chưa thực thi.

## Mã trường thiếu

Tên property là camelCase; các mã trong missingFields giữ nguyên quy ước sau:

| Mã | Ý nghĩa |
|---|---|
| bank | Thiếu ngân hàng nhận |
| account_no | Thiếu STK nhận |
| beneficiary_name | Đã có ngân hàng/STK nhưng chưa tra được tên chính thức |
| amount | Thiếu/sai số tiền chuyển hoặc mệnh giá nạp |
| phone_number | Thiếu/sai SĐT nạp |
| provider_code | Có SĐT nhưng chưa xác định nhà mạng |
| source_account | Thiếu nguồn tiền phù hợp |

Không hỏi khách tự nhập tên chính thức. Khi có ngân hàng và STK, Chat gọi Name
Inquiry. Lookup không thành công thì Chat hỏi kiểm tra lại hai thông tin đó.

## Chuyển tiền

| Đầu vào / tình huống | Kết quả để render | Postman |
|---|---|---|
| Chuyển mẹ tiền chợ; một mẹ | Có người nhận, amount=null, thiếu amount; không hiện người nhận nữa | 01 |
| Chuyển mẹ 500k; hai mẹ | Thiếu bank/account_no, có beneficiaryOptions | 09, hồ sơ Trùng biệt danh |
| Chuyển anh Cường 500k | Hai Cường khác STK/ngân hàng; có beneficiaryOptions | 12, hồ sơ Minh Anh |
| Chuyển 500k; danh bạ trống | Thiếu bank/account_no, beneficiaryOptions=[]; hỏi bằng text | 11, hồ sơ Danh bạ trống |
| Bổ sung ngân hàng/STK | Chat tra tên, giữ số tiền và phiếu hiện tại; đủ thì bàn giao | 11/12 |

Khi thiếu cả ngân hàng và STK, code hiện ưu tiên câu “Bạn muốn chuyển đến ngân
hàng nào?”. Câu “Bạn muốn chuyển cho người thụ hưởng nào?” trong trao đổi trước
là minh họa, không phải enum hoặc điều kiện render. Mobile luôn hiển thị text
thực tế từ Chat và kiểm danh sách typed. Nếu thiếu người nhận và có danh bạ,
Chat có thể trả tối đa 10 lựa chọn theo ngữ cảnh; không chỉ riêng ca trùng tên.

Ví dụ PATCH /sami/v1/chats/{chatId}/drafts/{draftId} khi chọn người nhận:

```json
{
  "requestId": "65edf0d2-00a0-4606-87f9-b2bbe8b8edcf",
  "version": 1,
  "changes": { "bankCode": "970407", "accountNo": "19030000998866" }
}
```

displayName là tên lưu trong Bene, có thể là biệt danh; beneficiaryName chính
thức trong phiếu luôn lấy từ lookup, không lấy trực tiếp từ nút hoặc AI.

## Nạp điện thoại

| Đầu vào | Kết quả để render | Postman |
|---|---|---|
| Nạp cho số 0981234567 | amount=null, missingFields có amount; hiện amountOptions, đánh dấu defaultAmount | 10 |
| Bấm 100000 | PATCH changes.amount=100000; cập nhật cùng phiếu; đủ thì bàn giao | 10 |
| Nạp 100k | amount=100000, thiếu phone_number; không hiện lưới mệnh giá | 13 |
| Bổ sung Số điện thoại 0981234567 | Giữ mệnh giá, Chat xác định nhà mạng/phí/tổng tiền; đủ thì bàn giao | 13 |

## Chi tiết từng màn: text từ BE và phần Mobile render

Các bảng dưới mô tả **code hiện tại**, không yêu cầu Mobile tự sinh câu trả lời.
Nội dung trong cột “Text BE” là `messages[].text` của tin SAMI. Những câu trong
cột “Mobile thêm trên UI” là nhãn/gợi ý giao diện, không tạo thêm messageId hoặc
ghi thêm tin SAMI. Nếu nhiều trường thiếu, BE chọn câu hỏi theo thứ tự ưu tiên
trong processor; Mobile vẫn hiển thị các nhãn tương ứng với toàn bộ missingFields.

### Mở phiên và gửi tin

| Màn / trạng thái | API / dữ liệu nhận | Text BE | Mobile thêm trên UI / thao tác |
|---|---|---|---|
| Đang mở phiên | POST `/sami/v1/chats`, chưa có response | Chưa có | Trạng thái “Đang mở cuộc trò chuyện...”; không tự tạo lời chào |
| Mở phiên tiếng Việt | Header X-LanguageCode=vi hoặc vi-VN; messages có tin SAMI, draft=null | “Xin chào! Sami giúp bạn lập phiếu chuyển tiền hoặc nạp điện thoại. Hãy nhập yêu cầu hoặc gửi ảnh thông tin.” | Render text; bật nhập text/ảnh theo config; không có phiếu hoặc lựa chọn |
| Mở phiên tiếng Anh | Header X-LanguageCode=en hoặc en-US | “Hello! Sami helps you prepare a transfer or phone topup draft. Enter a request or send an image with the details.” | Render nguyên text tiếng Anh; UI tĩnh React hiện vẫn tiếng Việt, chưa phải toàn bộ UI đa ngôn ngữ |
| Đang gửi | POST `/sami/v1/chats/{chatId}/messages` đang chờ | Chưa có câu trả lời mới | Append tin USER với UUID đã tạo, trạng thái đang gửi; “SAMI đang suy nghĩ...”; tạm ẩn lựa chọn |
| Nhận kết quả | `{chatId,messages:[USER,SAMI]}` | Render text từ tin SAMI vừa nhận | Merge theo messageId, không append trùng tin USER; áp dụng draft của tin SAMI mới nhất |

Lời chào được lưu theo ngôn ngữ lúc mở phiên. Đọc lịch sử với header khác không
dịch lại tin cũ. Khi thiếu header, môi trường hiện không bắt metadata mặc định
tiếng Việt; bật require-metadata thì thiếu header bị từ chối theo cấu hình.

### Chuyển tiền — ở lại khung chat khi thiếu thông tin

| Trường hợp / trạng thái draft | Text BE chính xác | Mobile thêm trên UI | Khi khách thao tác |
|---|---|---|---|
| Thiếu cả bank/account_no/amount | Đoạn chuyển tiền đầy đủ bên dưới | Chỉ định dạng text thành danh sách; **không** thêm DraftRequirements hoặc form. Chỉ hiện người nhận nếu beneficiaryOptions thực sự có dữ liệu | Nhập text hoặc gửi ảnh qua POST messages |
| Thiếu bank, không thuộc ca đủ cả ba trường thiếu | “Bạn muốn chuyển đến ngân hàng nào?” | Tiêu đề/hướng dẫn bổ sung và nhãn từ missingFields; có thể kèm thẻ người nhận. Không có bankOptions hoặc danh sách ngân hàng trong response chat | Khách nhập ngân hàng, gửi ảnh hoặc chọn người nhận có sẵn |
| Đã có bank, thiếu account_no | “Bạn cho biết số tài khoản người nhận nhé.” | Nhãn “Số tài khoản thụ hưởng” và các trường thiếu khác; lựa chọn nếu đủ điều kiện | Nhập STK bằng text; giữ STK dạng chuỗi |
| Chưa tra được tên chính thức | “Chưa tra được tên người nhận. Bạn hãy kiểm tra ngân hàng và số tài khoản.” | Nhãn yêu cầu kiểm tra ngân hàng/STK; không yêu cầu khách tự khai tên chính thức | Khách cung cấp lại bank/STK để BE tra cứu |
| **Chỉ thiếu amount** | “Quý khách cung cấp số tiền cần chuyển cho {targetAccount} tại {targetBank.name} nhé.” | **Không** thêm tiêu đề/danh sách/hướng dẫn thiếu tiền; không có gợi ý số tiền chuyển | Nhập “500k” hoặc gửi ảnh; POST mới, UUID mới |
| Thiếu amount cùng trường khác sau các ưu tiên trên | Cũng dùng câu hỏi số tiền có STK/ngân hàng | Vẫn có DraftRequirements cho các trường thiếu; khác với ca chỉ thiếu amount | Bổ sung thông tin theo text hoặc ảnh |
| Thiếu source_account sau các ưu tiên trên | “Bạn hãy chọn tài khoản nguồn.” | Nhãn “Tài khoản nguồn”; code chat hiện **chưa có** danh sách/nút chọn nguồn, không suy ra từ beneficiaryOptions | Mobile tích hợp nguồn bằng API BankInfo riêng; React chưa có bộ chọn nguồn trong chat |
| Thiếu/trùng người nhận và beneficiaryOptions không rỗng | Câu hỏi vẫn theo thứ tự bank → STK → tên lookup → tiền → nguồn; không mặc định đổi thành “Bạn muốn chuyển cho người thụ hưởng nào?” | Thẻ “Chọn người thụ hưởng”; mỗi dòng displayName, accountNo, bankName; không hiện khi đã có cả targetBank và targetAccount | Bấm dòng → PATCH changes.bankCode/accountNo với requestId UUID mới và version hiện tại; ẩn thẻ trong lúc chờ |

Đoạn text BE trả khi thiếu cả ba thông tin chuyển tiền (giữ đúng xuống dòng):

```text
Sami cần thêm thông tin:
- Số tiền cần chuyển
- Số tài khoản thụ hưởng
- Tên ngân hàng thụ hưởng

Quý khách có thể chụp ảnh, gửi ảnh hoặc dán thông tin chuyển tiền vào khung chat để bổ sung.
```

Ví dụ chỉ thiếu amount, text thực tế là “Quý khách cung cấp số tiền cần chuyển
cho 107870001234 tại VietinBank nhé.”. Mobile không tự thay bằng câu hỏi khác.

### Nạp điện thoại — ở lại khung chat khi thiếu thông tin

| Trường hợp / trạng thái draft | Text BE chính xác | Mobile thêm trên UI | Khi khách thao tác |
|---|---|---|---|
| Thiếu **đúng** phone_number và amount | Đoạn nạp đầy đủ bên dưới | Không lặp DraftRequirements; chưa hiện lưới mệnh giá vì chưa có phoneNumber/providerCode | Khách nhập SĐT trước hoặc gửi đủ SĐT/mệnh giá trong một tin/ảnh |
| Chỉ thiếu phone_number | “Bạn muốn nạp cho số điện thoại nào?” | Tiêu đề/hướng dẫn bổ sung, nhãn “Số điện thoại cần nạp”; không hiện mệnh giá đã có | Nhập SĐT; BE giữ amount đã xác định |
| Có SĐT nhưng provider_code chưa xác định | “Đầu số này chưa được hỗ trợ. Bạn hãy nhập số khác.” | Nhãn “Vui lòng kiểm tra số điện thoại để xác định nhà mạng”; không hiện mệnh giá khi chưa có providerCode | Nhập số khác; không cho khách tự đặt nhà mạng |
| **Chỉ thiếu amount** | Đoạn xác nhận đã nhận SĐT bên dưới | Không thêm DraftRequirements. Hiện thẻ “Mệnh giá (VND)” nếu có amountOptions và phoneNumber/providerCode; 3 cột; defaultAmount chỉ có nhãn “gợi ý” | Bấm mệnh giá → PATCH changes.amount, requestId UUID mới và version hiện tại |
| Thiếu amount cùng trường khác sau các ưu tiên trên | “Bạn muốn nạp mệnh giá nào?” | Có nhãn “Mệnh giá nạp điện thoại” cùng các trường thiếu khác; lưới chỉ hiện nếu đủ điều kiện typed | Nhập mệnh giá hoặc chọn nút đang được hiển thị |
| Thiếu source_account sau các ưu tiên trên | “Bạn hãy chọn tài khoản nguồn.” | Nhãn “Tài khoản nguồn”; chưa có bộ chọn nguồn trong React chat | Mobile cần API nguồn riêng; không tự tạo lựa chọn nguồn từ text |

Nếu khách nhập mệnh giá ngoài catalog, BE xóa amount không hợp lệ. Với SĐT/nhà
mạng đã đúng và chỉ còn thiếu amount, BE dùng cùng đoạn hỏi mệnh giá bên dưới,
không có câu lỗi riêng cho “mệnh giá không hợp lệ”. Mobile hiện lại amountOptions,
không thêm mệnh giá khách vừa nhập vào catalog.

Đoạn text BE khi thiếu đúng SĐT và mệnh giá:

```text
Sami cần thêm thông tin:

- Số điện thoại
- Mệnh giá (VND)

Quý khách có thể chụp ảnh, gửi ảnh hoặc dán thông tin nạp điện thoại vào khung chat để bổ sung.
```

Đoạn text BE khi chỉ thiếu mệnh giá:

```text
Sami đã nhận thông tin số điện thoại.

Quý khách vui lòng cung cấp mệnh giá (VND) mong muốn nạp nhé.
```

Mệnh giá trên nút là amountOptions do BE trả, định dạng theo VND, không hardcode
danh sách trong Mobile. defaultAmount không phải giá trị đã điền. Có amount rồi
thì không hiện lại lưới, kể cả còn thiếu SĐT hoặc nguồn tiền.

### Phần hướng dẫn Mobile tự render ở các ca thông thường

Nếu không thuộc các ca được miễn DraftRequirements ở trên và missingFields
không rỗng, React render đúng phần UI tĩnh sau, ngoài text BE:

```text
Sami cần thêm thông tin:
- {nhãn của từng mã trong missingFields}

Quý khách có thể nhắn lại hoặc gửi ảnh để bổ sung thông tin, hoặc chọn lựa chọn được cung cấp.
```

Nhãn theo bảng “Mã trường thiếu” của tài liệu này; amount của chuyển tiền là
“Số tiền cần chuyển”, amount của topup là “Mệnh giá nạp điện thoại”. beneficiary_name
là hướng dẫn kiểm tra bank/STK, provider_code là hướng dẫn kiểm tra SĐT. Nhãn này
không phải trường khách luôn phải nhập tay. Không append hoặc POST đoạn UI tĩnh
này thành một tin nhắn mới. Snapshot lịch sử có thể hiển thị hướng dẫn của thời
điểm cũ, nhưng không được hiện lại nút lựa chọn hoặc thay phiếu hiện tại.

### Đủ thông tin — chuyển sang màn kiểm tra nghiệp vụ

| Màn | Text BE | Mobile render từ draft | Hành vi hiện tại |
|---|---|---|---|
| Kiểm tra chuyển tiền | “Bạn kiểm tra thông tin trên phiếu chuyển tiền nhé.” | amount; beneficiaryName; targetAccount; targetBank.name; sourceAccount.display; transferContent. React lấy số dư từ catalog nguồn riêng nếu có, không có field balance trong draft | Không show phiếu trong chat. Tự mở màn kiểm tra khi POST mới được duyệt. Form sửa đóng mặc định; bấm dòng thông tin hoặc nút sửa để mở |
| Kiểm tra nạp điện thoại | “Bạn kiểm tra thông tin trên phiếu nạp điện thoại nhé.” | amount; sourceAccount.display; phoneNumber; providerName; fee; totalAmount | Tự mở màn kiểm tra; React hiện không có form sửa topup. Quay lại chat để bổ sung/sửa bằng text hoặc ảnh. Có nút “Tiếp tục xác nhận nạp điện thoại” trên tin hiện tại để mở lại |
| Đang kiểm tra sửa chuyển tiền | Chưa có kết quả PATCH mới | “Sami đang kiểm tra thay đổi...”; khóa thao tác xác nhận trong lúc chờ | PATCH sửa phiếu gửi draftId/version/changes; không gọi AI. Kết quả cập nhật cùng draftId, version tăng khi có thay đổi |
| Xác nhận trên React thử nghiệm | Không gọi API thực thi | Nút “Xác nhận thông tin (demo)” và kết quả “Đã xác nhận thông tin demo.” | Chỉ ghi nhận trên UI; chưa chuyển/nạp tiền, chưa MFA |

Chỉ bàn giao khi status=PENDING_CONFIRM, missingFields=[] và dữ liệu typed hợp lệ.
Chuyển tiền cần amount dương, nguồn có ref/display, bank/STK/tên chính thức; topup
cần thêm SĐT 10 chữ số bắt đầu 0, providerCode/providerName, fee nguyên không âm,
totalAmount=amount+fee. draftId phải có, version nguyên >=1; amount là số nguyên
an toàn và dương. Không điều hướng chỉ vì amount đã có hoặc missingFields rỗng.

Mỗi draftId/version chỉ tự mở một lần khi POST hoàn tất và trạng thái mới hợp lệ.
Open/history không tự mở nghiệp vụ; retry bị mất response có thể mở lần đầu khi
khôi phục được kết quả. Quay lại chat không gọi API thực thi. Trên React, câu mời
kiểm tra vẫn nằm trong lịch sử chat; màn kiểm tra không lặp lại câu mời thành banner.

### Lỗi nghiệp vụ, ảnh và retry

| Tình huống | Text BE / dữ liệu lỗi | Mobile render / xử lý |
|---|---|---|
| Chuyển dưới tối thiểu | “Số tiền thấp hơn mức tối thiểu. Bạn hãy sửa số tiền.” | Render text; ở lại chat, không điều hướng |
| Chuyển vượt hạn mức | “Số tiền vượt hạn mức. Bạn hãy sửa số tiền.” | Như trên; không tự mở gợi ý số tiền |
| Chuyển thiếu số dư | “Tài khoản không đủ số dư. Bạn hãy sửa số tiền hoặc nguồn tiền.” | Render text; status=PENDING_INPUT dù các ô có thể đã đủ |
| Chuyển: nguồn không khả dụng trong nhánh kiểm tra policy | “Tài khoản nguồn không khả dụng. Bạn hãy chọn tài khoản khác.” | Render text; không tự chọn nguồn khác hoặc điều hướng |
| Nạp thiếu số dư | “Tài khoản không đủ số dư. Bạn hãy sửa mệnh giá hoặc nguồn tiền.” | Render text; không tự xóa amount để mở lại lưới. Khách nhắn mệnh giá khác |
| Nạp vượt hạn mức | “Mệnh giá vượt hạn mức nạp. Bạn hãy chọn mệnh giá nhỏ hơn.” | Render text; nếu amount vẫn có, React không hiện lưới. Khách nhắn mệnh giá nhỏ hơn |
| AI lỗi kỹ thuật | “Chưa phân tích được yêu cầu. Bạn hãy thử lại bằng tin nhắn mới.” | Hiện text; BE giữ draft trước. Retry cùng UUID replay kết quả lỗi đã lưu; muốn AI xử lý lại thì gửi tin mới |
| Ảnh AI chưa đọc được | “Chưa đọc được ảnh. Bạn hãy gửi ảnh rõ hơn hoặc nhập thông tin bằng tin nhắn.” | Giữ draft trước; cho gửi ảnh/text mới. Không có QR/OCR fallback cục bộ |
| Lỗi xử lý ngoài nhánh AI | “Chưa xử lý được yêu cầu. Bạn hãy thử lại bằng tin nhắn mới.” | Hiện text, giữ draft trước theo kết quả BE |
| Intent chưa hỗ trợ | “Bạn muốn chuyển tiền hay nạp điện thoại?” | Hiện text; không tự tạo phiếu hoặc option từ câu chữ |
| AI đánh dấu promptAttack | “Bạn hãy nhập lại yêu cầu chuyển tiền hoặc nạp điện thoại.” | Render text, giữ draft trước |
| AI không xác định thay đổi cần áp dụng | “Bạn hãy nhập thông tin cần bổ sung.” | Render text, giữ draft trước; Mobile không tự suy luận giá trị thay thế |
| Hủy khác loại phiếu hiện tại | “Bạn hãy nêu rõ phiếu muốn hủy.” | Render text, giữ draft trước |
| Hủy phiếu được AI nhận diện | “Đã hủy phiếu. Bạn có thể nhập yêu cầu mới.”, draft=null | Hiện text, bỏ phiếu hiện tại/lựa chọn; lịch sử cũ vẫn giữ |
| HTTP lỗi / mất response / TURN_IN_PROGRESS | Error response hoặc chưa có messages của lượt | UI trạng thái “Chưa nhận được kết quả”/“Sami vẫn đang xử lý lượt này”, nút retry; không giả lập tin trả lời SAMI. Retry giữ UUID/body |

Khi giữ draft cũ sau lỗi, Mobile tiếp tục dùng quy tắc typed và chống mở lại
draftId/version; không coi câu lỗi là một phiếu mới. Nhãn loading/retry và lỗi
đường truyền là UI trạng thái, không được ghi thành tin lịch sử thay BE.

### Ảnh đính kèm, lịch sử và đóng phiên

| Màn / thao tác | Dữ liệu / API | Mobile render |
|---|---|---|
| Chọn/dán ảnh trước gửi | Ảnh local, chưa có messageId server | Preview và nút bỏ ảnh; có thể kèm text. Gửi IMAGE với mediaType/dataBase64, không gửi ảnh qua trường text |
| Tin USER có ảnh trong phiên | Ảnh local gắn với messageId | Thumbnail cùng text nếu có; khi response về merge tin USER theo ID, không nhân đôi ảnh/tin |
| Ảnh trong lịch sử không còn preview local | attachment metadata | “Ảnh đính kèm · Không lưu bản xem trước”; không dựng URL tải lại ảnh từ draft hoặc AI |
| Cuộn tải tin cũ | GET messages với limit/before → items/nextCursor/hasMore | Prepend, merge theo messageId, giữ vị trí cuộn; render text/snapshot cũ, không mở nghiệp vụ hay nút lựa chọn cũ |
| Đóng phiên | DELETE `/sami/v1/chats/{chatId}` → 204 | Đóng UI, bỏ state/preview/cursor phiên hiện tại; bỏ qua response muộn. Mở lại tạo phiên mới |

## Thử và đối chiếu

Import lại collection ChatPay/Mobile-Topup và chọn SAMI Local, chạy từ bước mở
phiên của từng folder. Postman không render UI; các assertion kiểm dữ liệu để
Mobile render. PATCH sửa phiếu vẫn dùng sửa trên màn nghiệp vụ, không dùng cho
nút lựa chọn trong chat. Ảnh PNG/JPEG có thể dán Ctrl+V vào ô nhập, xem trước rồi
bấm Gửi như đính kèm ảnh; Chat chuyển ảnh gốc cho AI.

Xem [OpenAPI](../contracts/chat-service.openapi.json), [ID tin](user-message-id.md),
[quy tắc lựa chọn](draft-options.md), [dữ liệu người nhận](beneficiary-test-cases.md).

Request/response đầy đủ lấy từ API thật của bộ dữ liệu giả lập đã lưu tại
[Postman examples](../postman/examples/mobile-mapping.responses.json), đồng thời
được gắn vào Examples của từng request trong collection.
