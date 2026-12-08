# Ranh giới kiểm tra khi tích hợp SacomPay

Chat tin tưởng dữ liệu typed của AI và các client nghiệp vụ. AI response được bind trực tiếp vào UnderstandResponse; không chạy Bean Validation response, không lọc cây JSON theo intent, không cấu hình bộ coercion riêng và không kiểm lặp lại danh sách intent. Các annotation DTO còn lại mô tả contract, không được chạy lại trên đường nhận response.

Giữ lỗi HTTP/timeout/JSON không đọc được/body rỗng và request_id correlation. Nullable/không tìm thấy, nhiều ứng viên và trạng thái AI vẫn là tín hiệu nghiệp vụ, không phải lỗi schema cần loại bỏ.

Không đổi kiểm tra request Mobile, chủ phiên/customerId, liên kết tài khoản/giao dịch, payload hash, replay, fencing/version, kiểm số dư/hạn mức/mệnh giá/phí. Xóa các phần này sẽ thay đổi nghiệp vụ và cách ly dữ liệu, nên không thuộc việc bỏ validation upstream.

Đã bỏ comment Java runtime viết tay trong package io.marketplace.services.chat. Không sửa code OpenAPI sinh trong target hoặc Java/Liquibase migration đã áp dụng. HTTP status và giá trị dùng chung được đưa về ErrorCode/AiContract. Tên property, SQL/JPQL, annotation mapping và regex chuẩn hóa là khai báo contract, vẫn giữ đúng định nghĩa; không biến mọi literal thành cấu hình tùy ý.

Response không đúng schema upstream không còn được bảo đảm từ chối như trước. Với dữ liệu đúng contract, API Mobile và xử lý phiếu giữ nguyên. Test HTTP/JSON/correlation và luồng nghiệp vụ được giữ; test schema tiêu cực đã cập nhật theo giả định tin tưởng upstream.

Khi đưa vào SacomPay, vẫn cần nối client/core lib thật, cấu hình JWT/Oracle/credential và kiểm thử trên môi trường đích. Build/test local không thay cho xác nhận tích hợp thật.
