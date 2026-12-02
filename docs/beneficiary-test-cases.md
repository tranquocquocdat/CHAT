# Dữ liệu thử người thụ hưởng

Đây là dữ liệu giả lập, không dùng để chuyển tiền thật.

Chọn hồ sơ **Minh Anh**, mở phiên mới và nhập **Chuyển anh Cường 500k**.
Hai lựa chọn có cùng biệt danh Cường:

| Tên chính thức | Ngân hàng | STK |
|---|---|---|
| NGUYEN VAN CUONG | Vietcombank | 0123456789 |
| TRAN VAN CUONG | Techcombank | 19030000998866 |

Chat giữ số tiền 500000, hỏi chọn người nhận. Bấm một mục sẽ điền câu chứa STK
và ngân hàng vào ô nhập rồi tự gửi TEXT; Chat kiểm chứng và tra tên chính thức.
Danh sách ẩn sau khi chọn. Khách có thể nhập `Chuyển Cường 500k` hoặc
`chuyen cuong 500k` để thử cùng tình huống.

Ca trùng khác đã có: **Chuyển Anh Nam 500k**. Ca một người: **Chuyển mẹ 500k**
trên hồ sơ Minh Anh. Hồ sơ **Trùng biệt danh** có hai người biệt danh mẹ.

Nguồn fixture: `fixtures/sacompay/beneficiaries.json` và `name-inquiry.json` trong
resources của Chat Service. Banking mock đọc cùng hai file khi khởi động.
