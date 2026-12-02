# Draft options Implementation Plan

> **For agentic workers:** Use superpowers:executing-plans to implement this plan inline, task by task. No sub-agent or new branch is requested.

**Goal:** Trả lựa chọn người thụ hưởng và mệnh giá nạp có gợi ý mặc định cho Mobile.

**Architecture:** Giữ envelope messages và hai DTO phiếu hiện tại. Transfer thêm
beneficiaryOptions (displayName/bankCode/bankName/accountNo); topup thêm amountOptions
và defaultAmount. Không dùng generic blocks/options framework, không thêm action
hoặc endpoint; chọn option gửi EDIT_DRAFT theo draftId/version hiện tại.

**Tech Stack:** Java 21, Spring/JPA, OpenAPI-first, React/TypeScript, Postman.

**Spec / quyết định đã chốt:** Người dùng chọn default chỉ gợi ý, không tự điền;
người thụ hưởng chỉ xuất hiện khi thiếu hoặc trùng người nhận. Options lấy từ
Bene/catalog của Chat, không do AI tự sinh. Giữ chat không có form, chỉ các nút chọn.

## Global Constraints

- main, giữ thay đổi hiện có; không tự commit hoặc thay đổi migration đã áp dụng.
- CamelCase, header chuẩn, UUID tin, không thêm bộ đếm thứ tự.
- Tối đa 10 người thụ hưởng theo ngữ cảnh; còn có thể nhập rõ hơn bằng text.
- Không gọi Name Inquiry cho cả danh sách; khi chọn mới tra tên chính thức.
- Snapshot options lưu cùng phiếu/tin; replay/history không gọi lại upstream.
- Dữ liệu cũ thiếu options được đọc thành danh sách rỗng/default null.

## Review Focus

- Default không thuộc catalog → null, không tự thay amount.
- Phiếu đủ người nhận → danh sách rỗng; trùng tên không tự chọn một người.
- Sai chủ phiên/phiếu cũ → giữ kiểm quyền/version; options không phải dữ liệu đã xác minh.
- Nút trên lịch sử/đang chờ bị vô hiệu; một click dùng cùng API ACTION hiện hành.
- Tên lưu trong Bene chỉ là displayName; beneficiaryName chính thức vẫn từ inquiry.

## Tasks

- [x] Thêm regression tests processor/serialization và UI/action; quan sát thất bại.
- [x] BankingData/Fixtures cung cấp danh bạ theo owner; typed option DTO và snapshot.
- [x] Processor dựng options theo ngữ cảnh/catalog, giữ kiểm nghiệp vụ khi chọn.
- [x] Mở rộng OpenAPI và sinh model; kiểm tương thích snapshot cũ, không thêm bảng.
- [x] React render lựa chọn và highlight default, không tự gửi mặc định.
- [x] Sinh Postman, cập nhật contract và hướng dẫn Mobile.
- [x] Build/test riêng, kiểm UI/AI, kiểm retry/history; ghi kết quả và giới hạn.
