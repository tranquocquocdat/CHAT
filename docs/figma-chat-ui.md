# Giao diện Sami theo Figma — 26/11/2026

## Hoàn tất luồng nghiệp vụ demo — 27/11/2026

- `DraftRequirements` hiển thị đầy đủ ô thiếu theo snapshot server, cho cả hai
  nghiệp vụ. Lỗi tra tên/nhà mạng yêu cầu kiểm tra STK/ngân hàng/SĐT, không tự
  cho khách nhập tên chính thức hoặc nhà mạng suy đoán.
- `business-flow.canConfirm` yêu cầu PENDING_CONFIRM, missing_fields rỗng và dữ
  liệu typed hợp lệ. Phiếu đầy đủ nhưng chưa qua policy vẫn ở lại chat.
- `ChatController` bàn giao kết quả POST mới sang `BusinessConfirmation` một lần
  cho mỗi draft_id/version; history, replay cùng version và kết quả giữ nguyên
  không mở lại. Quay lại chat giữ phiên và lịch sử; có nút mở xác nhận thủ công.
- Màn xác nhận theo frame Figma9023:63228, nội dung động từ phiếu. Bố cục chuyển
  tiền và nạp điện thoại riêng, có tài khoản nguồn, STK/tên/ngân hàng hoặc
  SĐT/nhà mạng/phí/tổng. Không có API thực thi giao dịch ở màn này.
- Xác nhận demo hiện thông báo chưa gửi lệnh/chưa trừ tiền; không tạo trạng thái
  giao dịch thành công giả. Có thể đóng xác nhận/quay lại chat để sửa.
- FE42 tests/build qua. Browser live:4 luồng transfer/topup ở375px/1440px qua,
  kiểm thiếu trường, tự mở màn, quay lại, mở lại và không có POST khi xác nhận
  demo. Ảnh tại `.local/confirmation-*.png`.
- Lần smoke đầu bị404 trong lúc formatter làm HMR App và đóng phiên đang test.
  Source ổn định chạy lại cả4 luồng qua; log `.local/handoff-browser-final.log`.

Nguồn: [màn chat Figma](https://www.figma.com/design/EAPNrzLwFFoyEuvZKk813U/3.-Squad-3?node-id=8238-61618),
bao quanh Body8238:61623 do chủ dự án cung cấp. Đọc bằng MCP design context và
screenshot gốc. Không sửa file Figma.

React dùng ChatPanel, MobileTopupSlip và ChatController. Chuyển tiền không render
phiếu/form trong chat; khi đủ thông tin mở BusinessConfirmation và sửa tại màn đó.
`frontend/src/figma-chat.css` chứa theme riêng: nền nâu/vàng, font Be Vietnam Pro,
tin khách trong suốt, phản hồi trắng, header và ô nhập bo24px với glow gốc.
Asset nằm tại `frontend/public/assets/figma-sami/`; SVG giữ kích thước gốc,
font được lưu local và kèm OFL. Không có URL asset Figma tạm trong runtime.

Điều chỉnh cho web: không dựng thanh trạng thái/điều hướng iOS giả; desktop dùng
popup, mobile toàn màn hình. Ảnh trong tin nhắn là ảnh khách gửi, không dùng ảnh
hội thoại mẫu trong thiết kế. Nút quay lại đóng phiên, nút chuyển tiền trên
header đưa tới phiếu hiện tại; Plus chọn ảnh. Ô nhập có nội dung/ảnh thì nút gửi
hoạt động. Từ28/11, microphone có nhập giọng nói tiếng Việt; xem speech-input.md.
Ảnh mẫu demo thu gọn trong details. Gợi ý bắt đầu chỉ hiện trước tin khách đầu.

Các form, lịch sử, retry và payload giữ theo contract hiện hành. Form nạp điện
thoại giữ cấu trúc hiện có và dùng cùng theme; chưa có frame Figma riêng cho nạp
điện thoại trong link được chỉ định.

Kiểm chứng:

- FE36 tests và TypeScript/Vite production build qua.
- Chrome live:8 ca chuyển tiền/ô thiếu/form ở1440px và390px qua.
- Chrome live:2 ca nạp điện thoại/sửa SĐT/đổi nguồn ở1440px và390px qua.
- `scripts/figma-ui-smoke.mjs`: fixture UI ở375×812 và1440×1000, kiểm font,
  màu chữ, asset load, SVG geometry, tràn ngang và lỗi JS. Ảnh render lưu tại
  `.local/figma-sami-375.png` và `.local/figma-sami-1440.png`.
- BE/schema/API không thay đổi trong đợt giao diện này.

Mở demo đang chạy tại http://127.0.0.1:5173, nhấn mở Sami. Các thay đổi giao diện
chưa commit để chủ dự án xem và duyệt trước.
