# Thử nghiệm bỏ sequence

> Tài liệu lịch sử của đợt triển khai. Không dùng các field/schema cũ bên dưới
> làm contract hiện hành; xem [team-contract](../../team-contract.md).

Checkpoint trước thay đổi: `1de55ca` trên main. Thực hiện theo yêu cầu thử nghiệm,
không tạo nhánh/worktree, không áp dụng migration vào DB đang chạy của người dùng.

Thiết kế: bỏ seq/next_seq và sequence khỏi DTO/OpenAPI. Thứ tự là cặp
(createdAt, messageId). Dưới khóa dòng phiên hiện có, thời gian tin mới bằng
max(clock, latest.createdAt + 1ms), đảm bảo thứ tự nhân quả cả khi đồng hồ lùi.
Không thêm counter/session field thay thế. Cursor v2 mang phiên/thời gian/ID,
kiểm tra đúng phiên và đúng mốc trước khi query keyset. Cursor cũ hết hiệu lực.

Liquibase thêm changeset mới, không sửa changeset đã áp dụng. Dữ liệu cũ được
chuẩn hóa created_at theo thứ tự seq trước khi bỏ hai cột và thêm index timeline.
StoredChatJson đọc snapshot/replay cũ mà không phụ thuộc sequence; payload lưu cũ
không bị ghi lại khi đọc. Thời gian từ hàng DB là nguồn chuẩn cho GET/replay.

- Kiểm thử timestamp trùng, clock lùi, retry, cursor sai phiên, history xen tin mới.
- Đổi JPA/query/cursor/DTO/FE/Postman; giữ hai transaction/fencing hiện hành.
- Kiểm thử nâng cấp schema cũ và restart lần hai; giữ nguyên changelog cũ.
- Build/test trên cổng và DB riêng, cập nhật tài liệu; báo giới hạn Oracle chưa chạy.

Đây vẫn là service có trạng thái lưu trong DB; chỉ bỏ bộ đếm thứ tự, không thay
đổi mô hình quản lý phiên, lịch sử, phiếu hoặc chống trùng.
