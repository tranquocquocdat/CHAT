# Quy hoạch gọi client song song

## Hiện tại

Client vẫn là API đồng bộ trả DTO, phù hợp để nối trực tiếp service của core lib.
Chưa bật CompletableFuture, @Async hay thêm executor cho banking.

- Processor sở hữu việc gọi account/bene, không có facade chuyển tiếp ở giữa.
- TransferProcessor đọc danh bạ tối đa một lần mỗi lượt khi cần đối sánh hoặc options.
  Cùng snapshot đó dùng cho cả hai bước, không gọi lại BeneClient từ helper.
- BeneficiaryOptions nhận danh bạ đã lấy; chỉ còn dùng BankingData cho đối chiếu
  directory. Các lời gọi directory trong helper này vẫn đồng bộ, chưa phải hàm thuần.
- TopupProcessor đặt đọc catalog/provider trước bước cập nhật dữ liệu phiếu.
- Không chia sẻ dữ liệu giữa các lượt hoặc khách hàng. Không thêm cache chung.
- Snapshot phiếu và ghi DB vẫn chạy trên request thread, giữ fencing/retry hiện tại.

## Nhóm phụ thuộc khi bật song song sau này

| Nghiệp vụ | Có thể chồng thời gian chờ | Phải chờ dữ liệu trước |
|---|---|---|
| Chuyển tiền | Account với lookup ngân hàng hoặc Bene, khi xác định được cần gọi | Name Inquiry cần ngân hàng và STK; Bene chỉ gọi khi thiếu/trùng người nhận hoặc cần options |
| Nạp điện thoại | Account, catalog và provider nếu đã có SĐT hợp lệ | Total cần amount + fee; limits chỉ gọi khi đủ field theo quy tắc hiện hành |
| Ảnh | Upload và AI đã chạy song song theo luồng hiện tại | Lưu URL/SAMI/replay sau join và kiểm fencing |

Không chạy mọi client ở mọi lượt. Giữ các điều kiện tránh gọi provider khi thiếu
SĐT, tránh gọi Bene khi đã đủ người nhận và tránh gọi limits khi thiếu field.

```mermaid
flowchart TD
    A[Nhận lượt - commit transaction đầu] --> B[AI và quyết định nghiệp vụ]
    B --> C[Chọn những client cần gọi]
    C --> D[Nhóm đọc độc lập - khi bật parallel]
    D --> E[Join DTO]
    E --> F[Lookup phụ thuộc và kiểm nghiệp vụ]
    F --> G[Cập nhật DraftState trên một thread]
    G --> H[Transaction cuối - fencing - lưu replay]
```

Đây là hướng mở rộng, không mô tả rằng banking hiện đã chạy song song.

## Điểm thay đổi khi triển khai parallel

1. Giữ chữ ký đồng bộ của BankInfoClient/BeneClient. Processor là nơi submit task
   và join kết quả DTO, không đẩy CompletableFuture xuống contract core lib.
2. Chỉ thêm bean executor do Spring quản lý trong ClientConfiguration lúc có caller
   thực sự; Java 21 có thể dùng virtual threads. Không dùng commonPool mặc định
   cho HTTP blocking và không dùng chung executor upload ảnh một cách ngầm định.
3. Chụp RequestContext bất biến trước khi tạo task: customerId, languageCode,
   traceId và metadata cần thiết. Không kỳ vọng ContextUtils/LocaleContextHolder,
   request-scoped bean hay context của core tự truyền sang worker.
4. Worker chỉ gọi client và trả DTO. Không sửa DraftState, gọi repository hoặc
   mang entity/JPA transaction sang worker. Chỉ apply dữ liệu sau join thành công.
5. Giới hạn thời gian theo ngân sách còn lại của lượt và timeout từng client;
   timeout tổng không chỉ là cộng các timeout riêng. Kiểm thread-safety và giới
   hạn concurrent calls của core client trước khi bật nhiều tác vụ.
6. Giữ mã lỗi và policy hiện hành; unwrap CompletionException, không đổi lỗi
   upstream thành danh sách rỗng hoặc kết quả thành công một phần. Không cho
   task hoàn tất muộn cập nhật DB. Hủy future chỉ là best effort, không cam kết
   hủy được HTTP nếu transport không hỗ trợ.
7. Test bằng latch/barrier: hai lời gọi thực sự cùng chạy, dependency không chạy
   sớm, lỗi/timeout không ghi phiếu dở, customer/context không lẫn giữa request,
   worker muộn không vượt fencing và retry không thêm tin.

Chỉ đo và công bố mức giảm latency sau khi có upstream thật. Không thêm registry,
workflow engine, adapter hoặc model dự phòng chỉ để chuẩn bị cho parallel.
