# Nạp điện thoại: UI và contract Mobile–Chat

Luồng sửa trên màn xác nhận và báo kết quả sau thực thi được bổ sung trong
[hai API dùng chung](draft-lifecycle-design.md); đã tích hợp OpenAPI, React và Postman.

Nguyên văn text và cách render từng trạng thái:
[bảng màn hình Mobile](mobile-rendering.md#nạp-điện-thoại--ở-lại-khung-chat-khi-thiếu-thông-tin).

Cập nhật 01/12/2026. [Figma Topup điện thoại (SAMI)](https://www.figma.com/design/EAPNrzLwFFoyEuvZKk813U/3.-Squad-3?node-id=8319-164864).
Link node 9522:22522 là trang thanh toán hoá đơn điện, không phải topup.
Đã đối chiếu chi tiết màn thiếu thông tin 8329:181848 và thẻ mệnh giá
8650:234041. Màn xác nhận nạp chưa đối chiếu chi tiết do giới hạn lượt MCP;
React giữ màn kiểm tra hiện có. Chức năng kết thúc ở kiểm tra thông tin, chưa nạp/MFA.

## Luồng và điều kiện render

| Khách gửi | Chat trả | Mobile hiển thị / hành động |
|---|---|---|
| Nạp tiền điện thoại | PENDING_INPUT; phoneNumber=null, amount=null; thiếu phone_number, amount | Một đoạn hướng dẫn từ text; không lặp DraftRequirements, chưa hiện mệnh giá |
| Nạp vào số điện thoại 0981234567 | Cùng draftId; có phoneNumber/providerCode/providerName; amount=null; thiếu amount | Hiển thị text và thẻ “Mệnh giá (VND)” dạng 3 cột từ amountOptions |
| Bấm 100.000 | PATCH changes.amount=100000, requestId UUID mới và version hiện tại | Không điền composer, không tạo USER; ẩn lựa chọn khi chờ |
| Nạp 100k trước khi có SĐT | amount=100000; thiếu phone_number | Hỏi SĐT; không hiện lưới mệnh giá |
| Đủ dữ liệu, qua kiểm tra | PENDING_CONFIRM, missingFields=[] | Kiểm tra dữ liệu typed hợp lệ rồi bàn giao sang màn nghiệp vụ |
| Sai SĐT / nhà mạng chưa hỗ trợ | PENDING_INPUT, missingFields tương ứng | Hỏi nhập lại; chưa hiện mệnh giá nếu chưa xác định được SĐT/nhà mạng |
| Số dư/hạn mức không đạt | PENDING_INPUT, text thông báo | Không điều hướng dù missingFields có thể rỗng |

Chỉ render lựa chọn của tin SAMI mới nhất, không chờ request, amount=null và đã
có phoneNumber/providerCode. defaultAmount chỉ gợi ý, không phải lựa chọn đã xác
nhận; UI không tự điền, không đánh dấu tick đã chọn. Tin lịch sử không hiện lại
lựa chọn. Không có form trong chat.

## Request và response

Dùng API Chat hiện tại, không thêm endpoint riêng. JSON Mobile là camelCase;
các mã phone_number/provider_code/source_account trong missingFields là giá trị
nghiệp vụ, không phải tên property. Header theo [chuẩn Mobile–Chat](mobile-headers.md);
ngôn ngữ lấy từ X-LanguageCode, không gửi language trong body mới.

Ví dụ PATCH /sami/v1/chats/{chatId}/drafts/{draftId} khi bấm mệnh giá:

```json
{
  "requestId": "8a3002c0-818b-4fba-b4c1-e88d0bc052f0",
  "version": 2,
  "changes": { "amount": 100000 }
}
```

POST messages trả {chatId,messages:[USER,SAMI]}, PATCH trả {chatId,messages:[SAMI]}.
Không trả toàn bộ hội thoại. USER.messageId
bằng clientMessageId, response không lặp clientMessageId. SAMI có text và draft.
Ví dụ snapshot draft sau khi nhận SĐT; mệnh giá/phí thực tế lấy từ catalog:

```json
{
  "draftId": "70be2b2e-695e-4f23-9370-827eb693cc73",
  "version": 2,
  "taskType": "mobile.topup",
  "status": "PENDING_INPUT",
  "phoneNumber": "0981234567",
  "providerCode": "VIETTEL",
  "providerName": "Viettel",
  "amount": null,
  "sourceAccount": {"ref": "source-main", "display": "SacomPay •• 6789"},
  "fee": 0,
  "totalAmount": null,
  "missingFields": ["amount"],
  "amountOptions": [10000, 20000, 30000, 50000, 100000, 200000, 300000, 500000],
  "defaultAmount": 100000
}
```

Sau khi chọn hợp lệ: amount=100000, totalAmount=amount+fee, status=PENDING_CONFIRM,
missingFields=[]; giữ draftId, version tăng khi dữ liệu thay đổi. amountOptions
có thể còn trong snapshot nhưng Mobile không render khi amount đã có.
API hỗ trợ PATCH sửa phiếu với draftId/version/changes gồm phoneNumber, amount,
sourceAccountRef. React hiện bổ sung/sửa topup qua chat, không dựng thêm form nạp.
Không dùng provider/fee/total do client tự tính để thay dữ liệu đã kiểm chứng.

## AI, nghiệp vụ và lưu trữ

TEXT/IMAGE gọi AI một lần. Azure cung cấp phone_number/amount kèm evidence;
Chat kiểm kiểu và chuẩn hoá SĐT giữ số 0 đầu. Ảnh gốc gửi AI, không OCR/QR fallback
cục bộ. AI không xác định số dư, nguồn tiền, phí hoặc tự phê duyệt nạp.

Chat lấy nguồn/số dư từ BankInfo, mệnh giá/phí và hạn mức từ banking catalog.
`BankingData.mobileProvider` nhận SĐT đã chuẩn hóa, khác null, và trả nhà mạng
được nghiệp vụ hỗ trợ. Chat dùng kết quả adapter, không suy đoán lại theo đầu số.
Chưa có API tra cứu thuê bao thật trong repo; cần nối adapter của dịch vụ nạp
tiền để xác định nhà mạng hiện tại và khả năng nạp sau chuyển mạng giữ số.

Giữ bốn bảng, hai transaction ngắn, không migration mới. Snapshot/replay giữ
dữ liệu từng lượt. Retry giữ nguyên clientMessageId và body; version cũ trả
STALE_DRAFT. GET lịch sử dùng items/nextCursor/hasMore; merge theo messageId.

## SĐT và danh mục đầu số của 5 nhà mạng

Phạm vi đã chốt: Viettel, VinaPhone, MobiFone, Vietnamobile, Gmobile. Bảng sau là
35 đầu số tham chiếu dùng trong `FixturePhoneProviders` ở test/local;
không phải kết quả tra cứu nhà mạng hiện tại của từng thuê bao.

| Nhà mạng / mã fixture | Đầu số |
|---|---|
| Viettel / VIETTEL | 032, 033, 034, 035, 036, 037, 038, 039, 086, 095*, 096, 097, 098 |
| VinaPhone / VINAPHONE | 081, 082, 083, 084, 085, 088, 091, 094 |
| MobiFone / MOBIFONE | 070, 076, 077, 078, 079, 089, 090, 093 |
| Vietnamobile / VIETNAMOBILE | 052, 056, 058, 092 |
| Gmobile / GMOBILE | 059, 099 |

\* `095`: Viettel trúng đấu giá quyền sử dụng mã mạng 95 theo
[Quyết định 3144/QĐ-BKHCN ngày 16/07/2026](https://luatvietnam.vn/thong-tin/quyet-dinh-3144-qd-bkhcn-2026-phe-duyet-ket-qua-dau-gia-quyen-su-dung-ma-so-vien-thong-440653-d1.html).
Kết quả đấu giá chưa xác nhận thuê bao đã hoạt động hoặc dịch vụ nạp tiền đã hỗ trợ;
fixture chỉ mô phỏng nhà mạng. Khi tích hợp thật vẫn dùng kết quả adapter nghiệp vụ.

Đối chiếu nguồn chính thức: [Viettel](https://www.vietteltelecom.vn/tin-tuc/tin-dich-vu/bi-quyet-chon-sim-so-dep-viettel-ban-co-biet/19762220),
[VNPT](https://vnpt.vn/tu-van/dau-so-mang-vinaphone),
[MobiFone](https://hcm.mobifone.vn/mbf-ecommerce/sim-mobifone),
[shop Vietnamobile có đầu 052](https://shop.vietnamobile.com.vn/vn/so-dep),
[quy hoạch chuyển đổi 056/058 và các mạng](https://mst.gov.vn/se-chuyen-doi-ma-mang-thue-bao-di-dong-197137230.htm),
[Gmobile](https://gmobile.vn/hoc-vien-anh-ninh-nhan-dan-phat-dong-su-dung-mang-vien-thong-di-dong-gmobile).

`PhoneNumbers` chỉ kiểm định dạng và chuẩn hóa về 10 chữ số ASCII, bắt đầu bằng 0:

- Nhận dạng `0981234567`, `+84 98 123 4567`, `84 98 123 4567`, `0084 98 123 4567`.
- Bỏ dấu cách thông thường/Unicode, dấu chấm, gạch ngang và ngoặc; không bỏ chữ
  hoặc phần mở rộng để biến một chuỗi sai thành số hợp lệ.
- Giữ số 0 đầu; từ chối số thiếu/thừa chữ số, cố định, sai mã quốc gia và đầu số
  11 chữ số cũ. Không tự chuyển đổi số thuê bao cũ.
- Fixture kiểm toàn bộ số trước khi lấy ba số đầu. Đầu không nằm trong năm mạng
  trả null; chưa bổ sung MVNO. Danh mục fixture không làm whitelist production.

[Chuyển mạng giữ số giữ nguyên đầu số](https://www.vietteltelecom.vn/tin-tuc/chi-tiet/viec-chuyen-mang-giu-so-co-thay-doi-dau-so-khong/17698196).
Gmobile cũng đã công bố [chuyển đổi một số dải thuê bao sang hạ tầng hợp tác MobiFone](https://gmobile.vn/thong-bao-hoan-tat-viec-nang-cap-v%C3%A0-chuyen-doi-he-thong).
Vì vậy không tự đổi mã nạp dựa vào đầu số hoặc mạng cung cấp hạ tầng; mã nhà mạng
khi nạp phải do adapter nghiệp vụ xác định. Service trả null thì xóa provider cũ,
giữ PENDING_INPUT và bổ sung `provider_code` vào missingFields; không fallback sang
bảng đầu số.
Khi thiếu hoặc chưa chuẩn hóa được SĐT, không gọi tra nhà mạng và hỏi lại số.

## Kiểm tra

[Postman Mobile Topup](../postman/SAMI-Mobile-Topup.postman_collection.json) có
6 folder / 29 request. Chọn SAMI Local, bắt đầu bằng Open session trong từng folder:

- 05: bổ sung, retry, sửa qua PATCH và lịch sử.
- 06: đầy đủ trong một lượt.
- 07: ảnh có SĐT/mệnh giá gửi AI.
- 10: SĐT có sẵn → gợi ý mệnh giá → chọn bằng TEXT.
- 13: mệnh giá có sẵn → bổ sung SĐT.
- 15: thiếu cả SĐT/mệnh giá → SĐT → chọn → replay → lịch sử.

scripts/topup-figma-smoke.mjs kiểm UI trên mobile/desktop, thứ tự bổ sung,
kích thước thẻ/asset, gửi PATCH typed, replay và lịch sử.
scripts/topup-smoke.mjs kiểm API text/ảnh, sửa, retry và lịch sử.
Nguồn schema: [OpenAPI YAML](../sacompay-chat-service/src/main/resources/static/api.yaml).
