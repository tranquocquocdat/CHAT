# Nạp điện thoại đến phiếu kiểm tra

Chat Service hỗ trợ `transfer.domestic` và `mobile.topup`. Mỗi lượt text/ảnh gọi
Azure `/understand` một lần; `ChatTurnProcessor` chọn processor theo intent.
`ACTION` sửa phiếu được kiểm tra cục bộ theo draft ID, version và loại nghiệp vụ.
Không có API thực thi nạp, trừ tiền hay MFA trong mốc này.

Luồng demo: “Nạp cho số 0981234567” → “50k” → “Đổi sang 0912345678”.
Phiếu giữ cùng ID khi bổ sung/sửa. “Hủy nạp tiền” đóng phiếu; yêu cầu chuyển tiền
mới tạo phiếu khác. Một số tiền đứng riêng khi chưa có phiếu sẽ được hỏi lại
nghiệp vụ. Hai nghiệp vụ tiền trong cùng lượt cũng yêu cầu gửi riêng.

## Dữ liệu và kiểm chứng

- Azure trả `phone_number`, `amount` với evidence. Chat kiểm evidence khớp text,
  chuẩn hóa SĐT thành chuỗi có số 0 đầu và kiểm số tiền; không dùng SĐT làm STK.
- Nhà mạng xác định bằng fixture đầu số, chưa phải tra cứu thuê bao thực tế
  hay xác định nhà mạng sau chuyển mạng giữ số.
- Mệnh giá/phí lấy từ banking mock `/setting/data-items` với `TOPUP_SETTING`.
  Loại trùng, sắp xếp tăng; default chỉ hợp lệ khi có trong danh sách và không
  tự điền số tiền. Cấu hình lỗi dùng danh sách dự phòng đã định nghĩa.
- Account/số dư và `/mock/banking/v1/limits?service=mobile.topup` quyết định phiếu
  có đủ điều kiện kiểm tra. Lỗi kỹ thuật không được coi là đủ tiền/đủ hạn mức.
  `demo-bob` còn hạn mức ngày 20.000đ để thử ca chặn 50.000đ.

## API và render

Dùng nguyên API `/sami/v1/chats/{chatId}/messages`. Sáu field ngoài giữ nguyên.
FE append `user_message`, `assistant_message`, render từng block. Block mới:

```json
{"type":"topup_draft","draft":{"draft_id":"...","version":2,"task_type":"mobile.topup","status":"PENDING_CONFIRM","phone_number":"0981234567","provider_code":"VIETTEL","provider_name":"Viettel","amount":50000,"fee":0,"total_amount":50000,"source_account":{"ref":"source-main","display":"Tài khoản demo"},"missing_fields":[]}}
```

`amount_suggestions` mang mệnh giá, draft ID/version và default tùy chọn. FE chỉ
cho thao tác phiếu đang active và đúng version. Form sửa gửi `EDIT_DRAFT`,
`changes` chỉ cho phép `phone_number`, `amount`, `source_account_ref` với topup.
Danh sách tài khoản nguồn đã che số nằm trong API danh mục demo hiện có.

## DB

Vẫn bốn bảng nghiệp vụ. Liquibase changeset `004-draft-task-type` thêm
`transfer_draft.task_type`, default `transfer.domestic` cho dữ liệu cũ; check
constraint chỉ nhận hai intent. Entity/repository tên `TaskDraft` map bảng cũ,
không đổi tên bảng hoặc viết lại snapshot/replay. Một session giữ một phiếu active.
Lưu lượt, chống trùng, fencing attempt/version và hai transaction ngắn giữ nguyên.

## Chạy

```powershell
powershell -ExecutionPolicy Bypass -File scripts/start-banking-demo.ps1
node scripts/topup-smoke.mjs
```

AI dùng cấu hình Azure riêng hiện có; không đưa key vào collection. Import
[collection](../postman/SAMI-ChatPay.postman_collection.json) và
[environment](../postman/SAMI-Local.postman_environment.json), chạy folder 05
theo thứ tự rồi folder 06 để kiểm hạn mức. Chi tiết tại [Postman](../postman/README.md).
