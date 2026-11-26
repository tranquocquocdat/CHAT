# Nạp điện thoại đến phiếu kiểm tra

Demo hỗ trợ “Nạp 50k cho số 0981234567” trong một lượt, hoặc “Nạp cho số
0981234567” → “50k” trong cùng phiên. Ảnh in SĐT/mệnh giá cũng đi qua Azure AI.
Chat kiểm ứng viên và dữ liệu nghiệp vụ rồi trả phiếu; không thực thi nạp hoặc MFA.

Azure trả phone_number/amount kèm evidence từ text hoặc image. Chat kiểm evidence,
chuẩn hóa SĐT giữ số 0 đầu, kiểm số tiền VND nguyên và mệnh giá hỗ trợ. Ảnh chỉ dùng
candidate khi image OK; không OCR hoặc fallback cục bộ.

Nhà mạng được xác định bằng fixture đầu số, chưa phải tra cứu thuê bao thực tế hoặc
nhà mạng sau chuyển mạng giữ số. Banking mock cung cấp cấu hình mệnh giá/phí qua
`/setting/data-items` với TOPUP_SETTING và hạn mức qua
`/mock/banking/v1/limits?service=mobile.topup`. Account/số dư, phí và hạn mức được
Chat kiểm trước khi đưa phiếu về PENDING_CONFIRM. Lỗi kỹ thuật không coi là đạt
kiểm tra số dư/hạn mức.

POST dùng cùng API chat; response là `{chat_id,messages:[USER,SAMI]}`. Tin Sami
chứa text và draft:

```json
{"draft_id":"...","version":2,"task_type":"mobile.topup","status":"PENDING_CONFIRM","phone_number":"0981234567","provider_code":"VIETTEL","provider_name":"Viettel","amount":50000,"fee":0,"total_amount":50000,"source_account":{"ref":"source-main","display":"Tài khoản demo"},"missing_fields":[]}
```

Form sửa gửi ACTION `{draft_id,version,changes:{phone_number?,amount?,source_account_ref?}}`;
type tùy chọn `EDIT_DRAFT`. Chat kiểm phiên bản hiện tại, sửa cùng ID phiếu và tăng
version khi có thay đổi. Không có gợi ý mệnh giá, option selection hoặc diễn giải
sửa sai phức tạp qua chat. Phiếu lịch sử chỉ đọc. Retry giữ nguyên toàn bộ ID/payload.

DB giữ bốn bảng. `transfer_draft.task_type` phân biệt topup/transfer, mặc định
transfer cho dữ liệu cũ. Không đổi migration, xóa snapshot hoặc thêm bảng trong
đợt đơn giản hóa response. Hai transaction ngắn và điều kiện attempt/version
giữ nguyên.

Chạy sau khi Azure key và các service đã sẵn sàng:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/start-banking-demo.ps1
node scripts/topup-smoke.mjs
```

[Collection topup](../postman/SAMI-Mobile-Topup.postman_collection.json) có
13 request trong ba folder: bổ sung/retry/edit/history, một lượt, ảnh chữ.
Dùng [environment local](../postman/SAMI-Local.postman_environment.json).
Fixture ảnh: `contracts/fixtures/vietqr/topup-details.png`; Azure probe trực tiếp
ngày 26/11/2026 trả mobile.topup/new/fill, phone 0981234567, amount 50000,
image OK. Probe riêng này chưa thay thế kiểm thử toàn luồng Chat.
