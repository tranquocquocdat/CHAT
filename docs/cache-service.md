# Cache service dùng khi cần

## Annotation theo từng tên cache

Import `io.marketplace.services.chat.common.cache.TwoLevelCacheable` rồi đánh trên method public của Spring service:

```java
@TwoLevelCacheable(
    name = "beneficiaries",
    key = "#customerId",
    l1Ttl = "15s",
    l2Ttl = "60s"
)
public List<Beneficiary> beneficiaries(String customerId) {
    return beneClient.beneficiaries(customerId);
}
```

Ví dụ chỉ minh họa, source chưa đánh annotation lên client/query nghiệp vụ nào. Không cần TypeReference ở method vì aspect lấy generic return type. Optional<DTO> được unwrap/wrap; Optional.empty/null không cache. Chỉ dùng DTO/record với generic type rõ ràng, method đọc đồng bộ; không dùng cho JPA entity, write method hoặc Future/reactive stream.

```yaml
chat:
  cache:
    enabled: false
    policies:
      beneficiaries:
        l1-ttl: 10s
        l2-ttl: 2m
```

Thứ tự ưu tiên riêng từng tầng: YAML theo tên cache → TTL trên annotation → TTL chung chat.cache.l1-ttl/l2-ttl. Để trống TTL trên annotation sẽ dùng cấu hình chung. TTL nhận dạng 15s/2m hoặc ISO-8601; có thể dùng placeholder môi trường trong annotation. TTL phải ít nhất 1ms. Đổi cấu hình cần restart, không cần build lại. Một tên cache phải dùng cùng schema giá trị và TTL; khai báo không nhất quán sẽ bị từ chối trước khi đọc nguồn. Dùng tên khác cho policy khác.

Key hỗ trợ #p0/#a0, tên parameter hoặc danh sách ghép như `{#customerId, #language}`. Phải đưa đủ thông tin cách ly khách hàng và điều kiện query. Key null sẽ báo lỗi khi bật cache; cache tắt sẽ chạy thẳng method, không đánh giá key/TTL. Cache vẫn dùng proxy Spring: self-invocation, private/final method không được intercept; gọi qua bean được inject.

String key #customerId tương thích với `cache.evict("beneficiaries", customerId)`. Composite key truyền đúng object/list/record tương ứng giá trị biểu thức khi gọi evict; không tự stringify trước. Service mã hóa JSON cùng một lần để phân biệt string, số và key phức hợp. Annotation này không phải @Cacheable chuẩn của Spring, chưa có annotation evict/refresh; dùng service evict hiện có sau commit thành công. Không tự động invalidation liên instance.

Nên dùng key là scalar, record hoặc list có thứ tự ổn định, không truyền entity hoặc Map tùy thứ tự duyệt. Khi thay schema hoặc muốn áp TTL mới ngay cho dữ liệu đã lưu, evict/bump namespace; đổi TTL sau restart không viết lại thời hạn của entry Redis cũ.

## Service trực tiếp

Đã tạo core service và annotation, chưa gắn vào client, query hoặc flow Chat. YAML mặc định `chat.cache.enabled=false`; getOrLoad khi tắt gọi thẳng loader, evict không làm gì. Không có API HTTP cache, refresh khi mở chat, distributed lock hoặc thay đổi DB/Mobile.

`TwoLevelCacheService` nằm tại service/cache; Redis adapter nằm tại client/cache. L1 dùng Caffeine với giới hạn tổng số entry; L2 dùng Redis qua StringRedisTemplate. Cấu hình kết nối Redis theo Spring `spring.data.redis` của môi trường, bao gồm TLS/credential/timeout; chưa thử Redis thật trong lượt này.

Ví dụ khi triển khai một case sau này:

```java
cache.getOrLoad("beneficiaries:v1", customerId,
        new TypeReference<List<Beneficiary>>() {},
        () -> beneClient.beneficiaries(customerId));

cache.evict("beneficiaries:v1", customerId);
```

Query cũng truyền loader tương tự `() -> readService.findDto(...)`. Không bọc nguyên Repository/JPA entity. Tên cache phải phân biệt schema DTO; scopeKey phải chứa customerId và toàn bộ điều kiện lọc/phân trang/ngôn ngữ có ảnh hưởng kết quả. Không dùng cache cho ownership, version, replay/lock, số dư/hạn mức đang dùng hoặc trạng thái giao dịch.

Read: L1 → L2 → loader. L2 có expiresAt tuyệt đối, backfill L1 không kéo dài tuổi dữ liệu gốc. L1 giữ JSON snapshot và trả object giải mã mới, không chia sẻ object mutable với caller. Không cache null hay exception. Redis lỗi không gọi lại loader sau khi loader đã chạy. Key dùng namespace cấu hình và hash tên cache/scopeKey; không ghi payload/key nhạy cảm vào log.

TTL mặc định L1 15s/L2 60s, maxEntries 1000 cho toàn service. Bật/tắt, TTL, namespace và số entry cấu hình qua chat.cache trong YAML. Khi chạy nhiều môi trường phải đặt CHAT_CACHE_PREFIX riêng. Đã có policy TTL riêng từng tên cache qua annotation/YAML.

Đồng bộ miss/evict trong một JVM bằng 64 striped locks có giới hạn bộ nhớ. Các key khác có thể cùng stripe và chờ nhau; chưa dùng lock Redis. Chưa triển khai invalidation giữa instance, refresh/background warming hoặc chống stale-write giữa nhiều instance. Evict hiện xóa L1 trên instance gọi và L2; L1 trên instance khác còn đến TTL. Nếu Redis delete lỗi thì L2 có thể còn đến TTL. Cần chọn chính sách nhất quán/timeout/invalidation phù hợp trước khi áp dụng vào case thực tế.

Phần Pub/Sub/CacheManager vẫn hoãn. Annotation custom hiện gọi trực tiếp service hai tầng; không dùng @Cacheable chuẩn. Không bật cache toàn hệ thống như một giải pháp performance chưa đo.
