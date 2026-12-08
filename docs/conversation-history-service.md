# Tải lịch sử cho AI

Luồng: ChatService → ConversationHistoryService.load → ChatRepository.previousMessages → mapper request AI.

Repository kiểm customerId/chủ phiên còn hoạt động, lấy tối đa 20 dòng trước (createdAt,messageId) của tin USER hiện tại. Service chọn tối đa hai lượt USER và các tin SAMI xen giữa, loại transaction/result role, bỏ phần đầu bị cắt không còn USER, trả thứ tự cũ → mới. Tin đang xử lý không lặp lại trong history.

UnderstandRequestMapper vẫn phụ trách projection history.turns/draft_summary, không gửi thẻ kết quả hoặc thông tin người nhận lưu sẵn. task_state lấy từ phiếu riêng, không suy ra từ lịch sử.

Không thêm ChatMemory/Session Memory, cache, bảng hoặc transaction bọc lời gọi AI. Replay COMPLETE vẫn trả trước bước tải lịch sử. API Mobile/AI và giới hạn lịch sử giữ nguyên.
