# Tách kết nối BankInfo và Bene

Trạng thái: đề xuất, chờ xác nhận contract tích hợp. Chưa thay runtime.

## Mục tiêu

Chat gọi hai service ngoài: BankInfo lấy tài khoản nguồn/số dư, Bene lấy
người thụ hưởng đã lưu. Processor làm việc với DTO nội bộ, không phụ thuộc
`demo.Fixtures` hay cấu trúc JSON của nhà cung cấp. Giữ flow chuyển tiền,
nạp điện thoại, API FE và bốn bảng hiện hành.

## Hiện trạng đã kiểm tra

- `TransferProcessor`, `MobileTopupProcessor`, `ConversationOrchestrator` và
  `CandidateValues` đang phụ thuộc trực tiếp `Fixtures`.
- `Fixtures` chọn dữ liệu nội bộ hoặc `BankingClient` theo một base URL.
  `BankingClient` đang dùng contract `/mock/banking/v1`, không phải contract
  BankInfo/Bene thật.
- Tài khoản được truy vấn theo owner; kiểm nguồn tiền qua `ref`. Không gửi số
  dư hay tài khoản nguồn sang AI.
- Chat đã thực hiện HTTP ngoài hai transaction ngắn của lượt chat.

## Phương án đề xuất

Tách hai client có cấu hình riêng, dùng mock hiện có để kiểm thử tích hợp
trước. Không tạo thêm service triển khai, DB, bộ điều phối hay framework adapter.
Một client banking chung với các URL tùy chọn sẽ ít file hơn nhưng tiếp tục
trộn hai contract và hai cơ chế xác thực, nên không chọn cách đó.

| Ranh giới | Dữ liệu nội bộ | Vai trò |
| --- | --- | --- |
| BankInfo | `SourceAccountOption(ref, display, balance)` | Lấy danh sách nguồn thuộc khách hiện tại; kiểm ref và số dư mới khi xử lý phiếu |
| Bene | DTO người thụ hưởng: biệt danh, bank code, STK, tên lưu | Lấy danh sách thuộc khách hiện tại; Chat đối sánh biệt danh |
| Name Inquiry hiện có | DTO tên chính thức theo bank code + STK | Xác minh người nhận; không coi tên lưu trong Bene hoặc tên AI là tên đã xác minh |
| Directory/chính sách hiện có | Danh mục ngân hàng, hạn mức, cấu hình nạp | Giữ mock; chưa gán cho BankInfo/Bene khi chưa có contract |

Tên chính thức và danh mục ngân hàng chỉ chuyển sang một trong hai client
nếu contract thực tế xác nhận service đó cung cấp chức năng tương ứng.

## Luồng

1. Chat lấy owner từ ngữ cảnh xác thực; không lấy customer ID do FE tùy ý gửi.
2. TEXT/IMAGE gọi AI một lần để nhận intent và trường trích xuất.
3. Với chuyển tiền theo biệt danh, gọi Bene cho đúng khách rồi đối sánh cục bộ.
   Một kết quả điền bank/STK; không có hoặc trùng thì hỏi khách nhập rõ hơn.
4. Lấy tài khoản nguồn từ BankInfo; khi sửa form chỉ chấp nhận ref trong danh
   sách của khách. Không tin display/balance từ FE hoặc snapshot phiếu cũ.
5. Tra tên chính thức theo bank/STK; kiểm kiểu, số dư, chính sách và form thiếu.
6. Lưu snapshot và phản hồi ở transaction cuối; HTTP không giữ khóa DB.

API lỗi kỹ thuật phải báo lỗi và giữ phiếu trước đó, không đổi sang dữ liệu
fixture. Danh sách rỗng hợp lệ khác timeout/401/5xx hoặc JSON sai. Retry cùng
client ID tiếp tục theo cơ chế replay hiện tại; không tự gọi lại upstream vô hạn.
Màn xác nhận demo không thực thi tiền; nghiệp vụ thật sau này phải kiểm tra lại
quyền sở hữu, số dư và hạn mức khi xác nhận.

## Cấu hình và mapping

- Hai nhóm YAML riêng `chat.bank-info` và `chat.bene`: URL, timeout và tham
  chiếu credential qua biến môi trường/file ignore.
- Tách DTO response ngoài và DTO dùng trong Chat; mapper đặt cạnh client.
  Dùng record/DTO, không Map không định kiểu. Giữ STK dạng chuỗi và tiền VND
  dạng số nguyên; từ chối dữ liệu sai kiểu/ngoài miền thay vì đổi thành 0.
- Auth BankInfo/Bene độc lập AI. Cơ chế service token, user token, header hoặc
  mapping owner sang customer ID phải theo contract thật; chưa tự forward JWT.
- Không log credential, payload tài khoản hoặc danh bạ. Không gửi chúng sang AI.
- FE request/response và schema DB không cần đổi chỉ để tách client.

## Thông tin còn thiếu để nối API thật

1. Method/path/base URL và JSON response của BankInfo và Bene, gồm phân trang.
2. Cách xác thực, định danh khách và mã lỗi nghiệp vụ.
3. Service cung cấp Name Inquiry và Bank Directory.
4. Ref tài khoản, trạng thái được phép ghi nợ, tiền tệ và ý nghĩa số dư khả dụng.

Nếu chưa có contract, phạm vi triển khai tiếp theo là tách client dùng đúng
contract mock hiện có; không công bố đã tích hợp BankInfo/Bene thật.

## Kiểm tra khi triển khai

- Hai URL/credential độc lập; header AI không xuất hiện ở banking.
- Đúng khách, sai ref, nguồn bị xóa/đổi số dư, danh bạ rỗng/trùng biệt danh.
- Số dư sai kiểu, lookup trả nhầm bank/STK, timeout/401/5xx và response sai schema.
- Giữ phiếu khi upstream lỗi; replay không tạo thêm tin hoặc cập nhật phiếu lần hai.
- Hai happy case chuyển tiền và nạp điện thoại, sửa form và lịch sử vẫn chạy.
