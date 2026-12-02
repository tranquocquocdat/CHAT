# Lựa chọn người nhận và mệnh giá cho Mobile

Nút chọn gửi PATCH /sami/v1/chats/{chatId}/drafts/{draftId} với requestId UUID,
version hiện tại và changes.bankCode/accountNo hoặc changes.amount. Không gọi AI,
không điền composer và không tạo USER. Xem [vòng đời phiếu](draft-lifecycle-design.md).

Chat trả lựa chọn bên trong `messages[].draft`, dùng camelCase và DTO theo từng
nghiệp vụ. Không thêm endpoint, loại tin nhắn hoặc bảng DB.

| Phiếu | Field | Quy tắc |
|---|---|---|
| Chuyển tiền | `beneficiaryOptions` | Tối đa 10 người nhận của chủ phiên, chỉ khi thiếu người nhận hoặc trùng tên. Đủ ngân hàng và STK thì trả `[]`. |
| Nạp điện thoại | `amountOptions` | Danh sách mệnh giá từ cấu hình nghiệp vụ. |
| Nạp điện thoại | `defaultAmount` | Mệnh giá được đánh dấu gợi ý; `null` nếu cấu hình không hợp lệ. Không tự điền `amount`. |

Ví dụ phần lựa chọn người nhận:

```json
{
  "beneficiaryOptions": [
    {
      "displayName": "Mẹ",
      "bankCode": "970436",
      "bankName": "Vietcombank",
      "accountNo": "0012345678"
    }
  ]
}
```

`displayName` là tên lưu trong danh bạ, không phải tên chính thức. Khi khách chọn,
Chat kiểm ngân hàng/STK và gọi Name Inquiry để lấy tên chính thức. Danh sách chỉ
lấy từ Bene theo chủ phiên, không gửi danh bạ sang AI.

Ví dụ phần lựa chọn mệnh giá (giá trị thực tế lấy từ catalog):

```json
{
  "amount": null,
  "amountOptions": [50000, 100000, 200000],
  "defaultAmount": 100000
}
```

Mobile hiển thị `100000` là gợi ý, không tự chọn và không tự gửi. Khi khách bấm,
gửi PATCH với dữ liệu dưới đây. Không sửa nội dung ô nhập:

```json
{
  "requestId": "8a3002c0-818b-4fba-b4c1-e88d0bc052f0",
  "version": 2,
  "changes": { "amount": 100000 }
}
```

Chọn người nhận gửi PATCH changes.bankCode/accountNo; không gửi displayName làm tên
chính thức. Chat kiểm chứng và tra tên qua banking. Cả nút chọn và form nghiệp vụ
dùng cùng API PATCH. Retry giữ nguyên requestId, version, URL và changes.

FE chỉ hiển thị lựa chọn của tin Sami mới nhất khi phiếu `PENDING_INPUT` và không
có request đang chờ. Bấm chọn thì ẩn ngay danh sách; tin lịch sử không hiển thị
lại nút lựa chọn. Riêng mệnh giá nạp, chỉ hiện khi đã có phoneNumber/providerCode
và amount=null: hỏi SĐT trước nếu còn thiếu cả hai. defaultAmount chỉ đánh dấu
“gợi ý”, không hiển thị dấu tick coi như khách đã chọn.
Phiếu đã có mệnh giá không hiện danh sách mệnh giá, dù vẫn thiếu
SĐT hoặc trường khác. Nếu dữ liệu chưa được chấp nhận, tin Sami mới có thể yêu cầu
chọn lại. Phiếu đủ thông tin chuyển sang màn xác nhận như luồng hiện
tại. Không thêm form vào chat. Khách vẫn có thể nhập text hoặc gửi ảnh.

Options lưu cùng snapshot JSON hiện có. Lịch sử/retry giữ danh sách đã trả, không
gọi lại upstream khi đọc. Snapshot cũ thiếu danh sách được đọc thành `[]`, thiếu
`defaultAmount` thành `null`. Không thêm migration cho chức năng này.
