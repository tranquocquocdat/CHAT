# Nhập giọng nói — 28/11/2026

Mở Sami tại http://127.0.0.1:5173, bấm nút mic và cho phép microphone khi trình
duyệt yêu cầu. Nói tiếng Việt; khi trình duyệt kết thúc nhận dạng sau khi bạn
ngừng nói, Sami tự gửi nội dung đã nhận. Có thể bấm nút dừng để kết thúc và gửi
ngay. Nếu không nhận được lời nói hoặc có lỗi, Sami không gửi. Văn bản vẫn có thể
được nhập và gửi thủ công như trước.

`speech-input.ts` bao browser SpeechRecognition/webkitSpeechRecognition bằng
interface typed, đặt vi-VN, một phiên nhận dạng và interim preview. Khi event
`onend` báo hoàn tất, chỉ một transcript không rỗng mới tự gửi; lỗi, hủy và kết
quả vượt giới hạn không tự gửi. Hook quản lý cleanup khi đóng/unmount. Chặn sửa
văn bản trong khi nghe để tránh ghi đè; không cắt âm thầm STK/số tiền khi vượt
giới hạn text.

Web Speech chưa có trên mọi trình duyệt và có thể dùng dịch vụ trực tuyến của
browser để xử lý audio. Không cam kết offline hoặc chất lượng nhận giọng nói.
Nguồn: [MDN SpeechRecognition](https://developer.mozilla.org/en-US/docs/Web/API/SpeechRecognition).
Chat Service không lưu audio; tính năng không thu tiếng từ Meet/chia sẻ màn hình.
Microphone thật và việc đồng thời dùng Meet cần khách tự thử trên máy của mình.

Kiểm chứng tự động dùng browser recognition giả lập; không thu âm người dùng thật
hoặc khẳng định chất lượng nhận dạng tiếng nói thật.

Logs: `.local/speech-tests.log`, `speech-build.log`, `speech-browser.log`,
`speech-business-regression.log`. Browser test: `node scripts/speech-ui-smoke.mjs`.
