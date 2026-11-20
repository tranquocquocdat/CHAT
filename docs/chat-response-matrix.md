# Ma trận câu trả lời Chat → React

## Phản đối thông tin — 17/11/2026

Đã xử lý `objection` ở Chat theo đặc tả AI v6: field bank/account_no/amount/reference, claim và evidence; field lạ bỏ qua, evidence phải thuộc text hiện tại. Adapter Spring AI giữ object thay vì loại bỏ. Với text phản đối rõ “sai số tiền/ngân hàng/STK/người nhận”, Chat có nhận diện cục bộ để hỗ trợ cả AI remote chưa trả object; câu phủ định được kiểm theo từng mệnh đề.

Số tiền sai → bỏ amount/hỏi lại; ngân hàng hoặc STK sai → bỏ ô đó và tên chính thức phụ thuộc; người nhận sai → bỏ cả bank/STK/name. Giữ các ô không bị phản đối và draft ID, cập nhật version qua transaction hiện có. Không lấy lại ảnh cũ. Giá trị AI trích xuất từ phần khách đang phản đối bị loại bỏ; giá trị thay thế vẫn phải qua kiểm chứng bình thường. “Sai rồi” chưa rõ trường → hỏi làm rõ, review_ready=false. Sửa qua EDIT_DRAFT gỡ các cờ hỏi lại tương ứng. Nội dung sai → hỏi nhập reference thay vì tự dùng mặc định ngay.

Phần này thay thế các ghi chú “objection chưa xử lý” trong trạng thái cũ bên dưới. Chưa gán câu TB-05 chính thức vì nguồn chưa chốt đủ nội dung; dùng câu hỏi trường thiếu và DEMO-CLARIFY-CORRECTION/DEMO-ASK-REFERENCE.

## Hiển thị câu hỏi trong khung chat — 17/11/2026

SRS v4 yêu cầu trả lời thông tin còn thiếu để khách bổ sung; SRS FE v3 §3.2 yêu cầu hiển thị phản hồi và phần thiếu. Mapping v16 C06 mô tả chuỗi ngân hàng → STK → số tiền, với text và phiếu trong cùng phản hồi. Đây là hành vi cần có dù một số mã/câu hỏi cụ thể vẫn dùng DEMO-* vì danh mục nguồn chưa chốt đầy đủ.

Đã tái hiện lỗi UI trên Chrome: câu hỏi có trong DOM nhưng bị cuộn lên ngoài vùng nhìn thấy vì khung chat luôn cuộn tới cuối phiếu/form dài. `ChatPanel` hiện giữ đầu phản hồi Sami trong tầm nhìn; cơ chế giữ vị trí khi prepend lịch sử vẫn ưu tiên trước auto-scroll. Ca chỉ thiếu số tiền và không có lỗi/cảnh báo dùng chat + gợi ý tiền, không tự mở cả form. Form vẫn có khi thiếu thông tin khác, sửa phiếu đủ hoặc cần khôi phục dữ liệu lỗi.

Chrome headless với profile tạm đã kiểm chứng 8 ca ở desktop 1440×900 và mobile 390×844: thiếu số tiền, đủ thông tin, thiếu ngân hàng, thiếu STK đều có câu hỏi/thông báo trong vùng hiển thị. Đây là kiểm chứng frontend local; không phải xác nhận bản Azure đã được triển khai lại.

## Cập nhật SRS 16/11/2026 (thay thế trạng thái cũ bên dưới)

- Người dùng đã chọn sửa AI/Spring AI trong mốc phiếu. Form bổ sung/sửa gửi ACTION EDIT_DRAFT có draft/version và changes, không nhờ AI đọc lại form. Nội dung reference tối đa 190 ký tự.
- Thêm CHAT và NEED_EDIT; kiểm fixture K1–K5 sau text, lựa chọn và EDIT_DRAFT. TB-17 cho hạn mức, TB-18 cho số dư; cho đổi nguồn hoặc sửa tiền. DEMO-MIN-AMOUNT dùng ngưỡng demo 2.000 VND có cấu hình, không khẳng định tài liệu đã thống nhất.
- TB-NEW-SAFE đóng phiếu rủi ro; TB-34 đóng phiếu khi text hủy được kiểm chứng. Phiên chat tiếp tục. assistant_message.active_draft=null (và cùng marker trên tin Sami trong lịch sử) khiến mọi action trên thẻ cũ chỉ đọc.
- Thẻ phiếu luôn trả khi đã có/tạo được phiếu chuyển tiền; unknown/lỗi trước khi có phiếu chỉ có thông báo. NEED_SELECTION có thể là người nhận, ngân hàng, STK hoặc amount.
- AI envelope/type/evidence/current-image/relation/change_type/image-error gate đã sửa. Mock hiểu 500k lượt đầu, 1tr2/12tr5/2 củ. history.text, secondary objects và safety.location đã đồng bộ contract. OCR chỉ cho PNG fixture theo hash; đối chiếu tên OCR, objection và intent ngoài phạm vi vẫn chưa đầy đủ.
- Ảnh mặc định 2 MiB PNG/JPEG, text 500 ký tự. Số lần ảnh thất bại liên tiếp giới hạn theo cấu hình; hết lượt ảnh thì nhập chữ. Số dư/hạn mức/rủi ro là dữ liệu fixture giả lập.
- Lỗi HTTP AI có ảnh: 400/401/422 -> TB-94; 413 -> TB-07; 429/503/504/timeout -> TB-12. QR hợp lệ vẫn fallback. Đây là policy demo theo Mapping, vì các nguồn chưa thống nhất.

## Ma trận gốc và trạng thái tại lần cập nhật trước

Đối chiếu trực tiếp ngày **16/11/2026**:

- [Mapping App–Chat–AI v16](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2500788329): G1–G6, §2.5, §3.6, C04–C07/C15, danh mục TB §7.
- [Luồng một lượt v6](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2517860397): §6 các cửa kiểm tra, §7 bảng ưu tiên, §8–9 hỏi bổ sung.
- [SRS FE v3](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2480898317): §3.2 form thiếu thông tin, ngân hàng không hỗ trợ và điều kiện dựng form đầy đủ.
- [SRS v4](https://pmo-sacombank.atlassian.net/wiki/spaces/spay/pages/2122383948): toàn cảnh chuyển tiền; mục §3.2 danh mục câu thông báo hiện trống.

Phạm vi theo `AGENTS.md`: demo dừng ở phiếu đủ thông tin để kiểm tra. Lần cập nhật này **không thay đổi AI client/mock hoặc thêm /answer**, và chưa xử lý các lỗi mapping AI đã được review ở lượt trước. G5 của Mapping chốt câu chuyển tiền do Chat chọn theo danh mục, `/answer` dành cho hỏi đáp.

## 1. Danh bạ và tra tên là hai bước khác nhau

| Bước | Đầu vào | Kết quả | Chat làm tiếp | React hiển thị |
| --- | --- | --- | --- | --- |
| Beneficiary: đối sánh danh bạ | Chủ phiên + biệt danh “mẹ” | 1 bản ghi | Lấy bank/STK; tra tên chính thức theo cặp đó | Thẻ phiếu đã có người nhận; hỏi trường còn thiếu |
| Beneficiary | Như trên | Không có bản ghi/danh bạ trống | Giữ số tiền/nội dung đã xác định; không tự gán STK; chuyển sang nhập người nhận mới | Thông báo `DEMO-CONTACT-NOT-FOUND` + câu hỏi đầu tiên còn thiếu + form bổ sung |
| Beneficiary | Như trên | Nhiều bản ghi | Giữ số tiền; chưa chốt người nhận | `NEED_SELECTION`, TB-93, các option có ref gắn đúng phiếu/phiên bản |
| Destination inquiry | Bank code + STK | Có tên chính thức | Ghi tên từ inquiry; kiểm người nhận có trong danh bạ hay không | Tên IN HOA; cảnh báo `TB-NEW-ACC-1` nếu ngoài danh bạ |
| Destination inquiry | Bank code + STK | Không tìm thấy | Không coi danh bạ trống là lỗi inquiry; không tự nhận tên khách gõ/AI | `NEED_INFO`, `DEMO-LOOKUP-NOT-FOUND`; bank/STK/tên có trạng thái lỗi, cho sửa bank/STK hoặc gửi QR |
| Beneficiary/inquiry thật | Request từ xa | Lỗi kỹ thuật | Chưa có adapter thật để phân biệt lỗi HTTP/không có dữ liệu | Phải nối mã lỗi trước khi tích hợp; không được ngầm coi timeout là “không có danh bạ” |

Hiện các bước trên dùng `Fixtures`, không có lời gọi Beneficiary/Core/NAPAS thật. Danh bạ demo nhận biệt danh “mẹ”; không suy diễn rằng đã hỗ trợ toàn bộ tên tự nhiên. Fixture `demo-empty` không có danh bạ nhưng vẫn có thể inquiry được hai tài khoản demo hợp lệ. **Chưa có trong danh bạ không có nghĩa là không được chuyển tới tài khoản mới.**

## 2. Hỏi trường nào, dùng câu nào

Chat điền mọi trường hợp lệ khách đã gửi, rồi hỏi **một câu chính** theo thứ tự dưới đây. Các thông báo/cảnh báo có thể đi kèm.

| Điều kiện | Mã | Nội dung hiện tại | UI / bước tiếp |
| --- | --- | --- | --- |
| Đang chờ chọn người nhận | TB-93 | Quý khách muốn chuyển cho người nào? | Danh sách lựa chọn; chưa ready |
| Có nhiều ứng viên hợp lệ cho bank/STK/amount | DEMO-CHOOSE-VALUE | Có nhiều giá trị phù hợp. Quý khách vui lòng chọn thông tin muốn dùng cho phiếu. | Chỉ hiện ứng viên đã kiểm chứng; chọn bank → STK → amount nếu nhiều ô cùng mơ hồ |
| QR và text khác số tiền | TB-31 | Thông tin trong ảnh và trong tin nhắn khác nhau. Quý khách vui lòng nhập lại số tiền muốn chuyển. | Amount lỗi; không ready |
| Thiếu ngân hàng | TB-08 | Quý khách muốn chuyển tới ngân hàng nào? | Form chọn ngân hàng demo hoặc tiếp tục chat/gửi QR |
| Có bank, thiếu STK | DEMO-ASK-ACCOUNT | Quý khách vui lòng cung cấp số tài khoản người nhận hoặc gửi ảnh VietQR. | Form STK dạng chuỗi, giữ số 0 đầu |
| Có bank/STK nhưng chưa lookup được tên | DEMO-LOOKUP-NOT-FOUND | Sami chưa tra được tên người nhận. Quý khách vui lòng kiểm tra lại ngân hàng và số tài khoản hoặc gửi ảnh VietQR khác. | Tô lỗi bank/STK; cho nhập lại; chưa hỏi số tiền làm câu chính |
| Có người nhận hợp lệ, thiếu số tiền | DEMO-ASK-AMOUNT | Quý khách muốn chuyển bao nhiêu? | Form số tiền + gợi ý 100.000 / 200.000 / 500.000 VND; gửi qua TEXT như khách nhập |
| Thiếu tài khoản nguồn | DEMO-SOURCE-UNAVAILABLE | Sami chưa xác định được tài khoản nguồn. Quý khách vui lòng thử lại sau. | Không hiển thị nguồn giả thay thế; không ready |
| Thiếu nội dung | Không hỏi | Mặc định `Chuyen tien Sami` | Bỏ dấu/lọc ký tự, tối đa 190 ký tự ở bước dựng phiếu |
| Thiếu tên chính thức | Không yêu cầu khách tự điền tên | Phải inquiry được tên | Tên không phải dữ liệu tự xác nhận từ AI/khách |
| Không khớp danh bạ | DEMO-CONTACT-NOT-FOUND | Sami chưa tìm thấy người nhận phù hợp trong danh bạ. Quý khách có thể nhập ngân hàng và số tài khoản hoặc gửi ảnh VietQR. | Notice thông tin; vẫn giữ phiếu và hỏi ô đầu tiên còn thiếu |
| Ngân hàng ứng viên không được demo hỗ trợ | DEMO-UNSUPPORTED-BANK | Ngân hàng này chưa được hỗ trợ trong dữ liệu demo. Quý khách vui lòng nhập Vietcombank (VCB) hoặc MB. | Notice cảnh báo và danh sách bank từ backend |

**Mã chưa thống nhất:** Mapping §7 có dòng TB-08 ghi “gửi nhiều ảnh”, trong khi C06 và luồng một lượt §7 dùng TB-08 cho hỏi ngân hàng. Demo chọn cách dùng của C06/luồng một lượt. Mã chính thức cho câu hỏi STK/số tiền chưa xác định trong các trang đọc được; vì vậy dùng `DEMO-*`, không gán bừa TB mới. Nội dung các mã demo là câu đề xuất của bản triển khai.

Gợi ý số tiền là mặc định UI của demo, không phải hạn mức hoặc đề xuất từ AI. Form bổ sung chỉ gửi trường khách đã nhập về endpoint message dưới dạng TEXT; chưa có EDIT_DRAFT, xác nhận giao dịch hoặc lưu danh bạ. Tài khoản mới vẫn phải inquiry trước khi ready.

## 3. Khi nào dựng phiếu đầy đủ?

**Thẻ phiếu luôn được dựng**, kể cả phiếu rỗng/dở dang. Chỉ đổi sang `phase=ENOUGH_INFO`, `status=PENDING_CONFIRM`, `review_ready=true` khi đồng thời có:

1. Ngân hàng được nhận diện/hỗ trợ.
2. STK dạng chuỗi hợp lệ.
3. Tên chính thức từ inquiry theo đúng bank/STK.
4. Số tiền nguyên VND dương đã kiểm chứng.
5. Tài khoản nguồn demo có ref và display.
6. Nội dung khách đưa hợp lệ hoặc nội dung mặc định.
7. Không có option chưa chọn, amount conflict hoặc trường lỗi còn chặn phiếu.

`ENOUGH_INFO` trong demo chỉ chứng minh **đủ dữ liệu để khách kiểm tra**. Nó không chứng minh đã kiểm tra số dư/hạn mức/rủi ro tại hệ thống thật. `action_button.enabled=false` trong mọi trường hợp; React không thực hiện giao dịch.

| Nguồn của phiếu đủ | Câu chính | Khối kèm |
| --- | --- | --- |
| Text / nhập bank-STK trực tiếp | TB-36: Sami đã ghi nhận đầy đủ thông tin… | Phiếu + TB-30 |
| VietQR | TB-02: Sami đã lấy thông tin từ mã QR… | Phiếu + TB-30 |
| Đối sánh biệt danh danh bạ | TB-03: Sami tìm thấy người nhận trong danh bạ… | Phiếu + TB-30 |
| Lượt sửa được AI đánh dấu correction | Câu chính theo trạng thái mới | Thêm TB-26, phiếu mới nhất |
| Inquiry hợp lệ nhưng ngoài danh bạ | Như các dòng trên | Thêm TB-NEW-ACC-1, badge “Người nhận mới” |

Các câu TB-02/TB-26/TB-30/TB-36 của demo bỏ lời mời bấm xác nhận/Smart OTP, vì chức năng đó nằm ngoài mốc này. Không tự gán “người nhận mới” trước khi lookup thành công.

## 4. Mapping sang React

| Dữ liệu Chat | React |
| --- | --- |
| `text.content`, `tb_code` | Render đúng content; mã TB phục vụ truy vết, không hiện raw code cho khách |
| `notice.level` | Info / warning / danger; người nhận mới có nền vàng |
| `draft.field_states` | Ô thiếu, lỗi và cảnh báo; lookup thất bại tô bank/STK; nguồn thiếu không bịa display |
| `draft.sources` | Nhãn “Từ mã QR”, “Từ danh bạ”, “Từ tin nhắn”, “Đã tra cứu tên chính thức”, “Mặc định” |
| Danh mục ngân hàng riêng | UI tải `GET /sami/v1/demo/catalog`, lọc `banks[].supported`; phiếu không kèm danh mục. Nếu chưa tải được thì nhập mã ngân hàng |
| `option_list` | Chọn đúng ref/draft/version; lựa chọn cũ bị vô hiệu hóa |
| `amount_suggestions` | Quick reply gửi TEXT với VND; ràng buộc phiên bản đang hiển thị |
| Phiếu thiếu/lỗi | Form nhập bank/STK/amount còn thiếu; bấm “Gửi thông tin bổ sung” rồi chờ backend đánh giá lại |
| `review_ready`, status, missing, field_states | Chỉ hiện “Đủ thông tin” khi các gate nhất quán; nút chuyển tiền luôn disabled |
| POST/GET stored blocks | Cùng dữ liệu hiển thị khi retry hoặc prepend lịch sử; không dựng lại câu bằng AI |

## 5. Các lỗi và mã còn lại: có gì / chưa có gì

| Nhánh trong tài liệu | Mã | Trạng thái demo và nội dung xử lý |
| --- | --- | --- |
| Ảnh sai loại/quá 5 MiB | TB-07 trong tài liệu | Đã có kiểm FE/BE và thông báo PNG/JPEG/dung lượng; error wire hiện dùng `UNSUPPORTED_IMAGE` / `IMAGE_TOO_LARGE`, chưa gán TB-07 cho error envelope |
| Không có thông tin chuyển tiền trong ảnh | TB-10 | Câu yêu cầu nhắn bank/STK/amount hoặc gửi VietQR rõ nét |
| AI lỗi kỹ thuật khi có ảnh | TB-12 | Giữ dữ liệu đã kiểm chứng; có VietQR hợp lệ thì vẫn dựng được phiếu |
| AI lỗi kỹ thuật khi chỉ text | TB-94 | Thông báo sự cố, giữ phiếu hiện có |
| Không hiểu yêu cầu | TB-91 | Yêu cầu làm rõ; có phiếu cũ thì vẫn hiện lại phiếu đó |
| Không hiểu lần hai, mời gặp nhân viên | TB-92 | Nội dung nguồn còn trống; handoff ngoài mốc demo, chưa thêm đếm/handoff |
| Text/QR lệch số tiền | TB-31 | Đã có cảnh báo và chặn ready |
| OCR STK khác QR | TB-32 | Chưa hoàn thiện cảnh báo đối chiếu; mock chưa trích OCR |
| OCR tên khác inquiry | TB-06 / TB-19A | Chưa hoàn thiện đối chiếu tên; không dùng tên OCR làm tên chính thức |
| Khách phản đối một ô | TB-05 | Chưa có đủ hợp đồng objection và câu chính thức; giữ ngoài phạm vi lần này |
| Vượt hạn mức | TB-17 | Chưa có adapter/fixture hạn mức; không coi parser cap là hạn mức ngân hàng |
| Thiếu số dư | TB-18 | Chưa có adapter số dư và chọn nguồn khác; không suy diễn từ số dư minh họa UI |
| Tài khoản khóa/tạm ngừng | TB-19 | Fixture inquiry hiện chỉ trả tìm thấy/không tìm thấy, chưa có trạng thái khóa; không gộp “không tìm thấy fixture” vào “tài khoản bị khóa” |
| Tài khoản rủi ro | TB-NEW-SAFE | Chưa có adapter rủi ro/acknowledge_risk; không giả định đã đạt |
| Hủy phiếu | TB-34 | Lifecycle ngoài demo hiện hành; chưa mở thêm action hủy |
| Thành công / thất bại chuyển tiền | TB-24 / TB-25 | Fund Transfer, MFA ngoài mốc demo |
| Lưu danh bạ sau thành công | TB-NEW-ACC-2 / 3 | Ngoài mốc, chưa tự lưu người nhận mới |
| Cập nhật amount/selection/version | TB-NEW-AMT/SEL/VER | Chưa cấp mã chính thức; lần này dùng trạng thái phiếu mới nhất, TB-26 khi correction và stale-option error hiện có |
| FAQ / Number Guardrail | TB-95 / TB-102 | Ngoài mốc, không gọi /answer |

**Điểm tài liệu chưa chốt:** số tiền tối thiểu Mapping nói 1.000 VND, luồng một lượt nói 2.000 VND; ngưỡng hạn mức cũng có mục cần đối chiếu. Lần này không thêm ngưỡng tiền nghiệp vụ giả định. AmountParser hiện giới hạn số dương và cap kỹ thuật; cần cấu hình policy thật trước tích hợp.

**Điểm giữ nguyên theo yêu cầu tạm hoãn AI:** kiểm envelope response chưa đủ chặt; ứng viên image chưa ràng buộc với ảnh đầu vào; merge theo relation/change_type và gate image ERROR chưa hoàn thiện. Không dùng việc bổ sung câu trả lời/React để tuyên bố các vấn đề đó đã được sửa. Nhánh evidence reference cũ nhận tối đa 140 ký tự, trong khi presenter giới hạn nội dung cuối 190; cần thống nhất khi sửa mapper AI.

## 6. Ca thử nhanh

- `demo-alice`: “Chuyển mẹ tiền chợ” → TB-03 chỉ khi đủ, trước đó hỏi số tiền; “500k” → phiếu đủ + TB-03/TB-30.
- `demo-empty`: “Chuyển mẹ tiền chợ” → notice không tìm thấy danh bạ + hỏi bank; “VCB” → hỏi STK; “0123456789” → tên chính thức + cảnh báo người nhận mới + hỏi amount; “500k” → phiếu đủ.
- `demo-duplicate`: “Chuyển mẹ 500k” → TB-93 + 2 lựa chọn + phiếu giữ amount; chọn một → inquiry và phiếu đủ.
- `demo-empty`: “Chuyển VCB STK 0999999999 500k” → không ready; form sửa bank/STK.
- “500k hoặc 600k” trên phiếu → NEED_SELECTION, chỉ hai số tiền đã kiểm chứng; bấm chọn → cập nhật cùng phiếu, option cũ hết hiệu lực.
- QR mẫu có tiền → TB-02 + phiếu đủ; không tiền → hỏi amount; QR hợp lệ + AI lỗi → vẫn giữ dữ liệu QR.

Mock hiện giữ nguyên quy tắc số tiền đứng riêng ở lượt đầu có thể trả unknown; tài liệu mới minh họa “500k” ở lượt đầu tạo phiếu. Đây là lệch mock đã ghi nhận, chưa sửa vì người dùng đang hoãn phần AI.
