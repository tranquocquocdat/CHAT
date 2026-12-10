# Sinh API từ OpenAPI 3.0.3

Nguồn chuẩn: `sacompay-chat-service/src/main/resources/static/api.yaml`.
Snapshot JSON: `contracts/chat-service.openapi.json`; xuất lại bằng
`node scripts/export-chat-openapi.mjs` khi sửa YAML.

Plugin `org.openapitools:openapi-generator-maven-plugin` phiên bản 7.26.0
chạy goal `generate` tại phase `generate-sources`. Phiên bản plugin độc lập
với phiên bản đặc tả OpenAPI 3.0.3.

```powershell
mvn -f sacompay-chat-service/pom.xml clean compile
```

Maven sinh controller, delegate, model request/response và ApiUtil vào
`target/generated-sources/openapi/src/main/java`. Không cần Node.js, template
riêng, DB hoặc Azure để sinh và compile code. Node.js chỉ dùng xuất snapshot JSON.
Không sửa hoặc commit Java sinh tự động. Sau khi build, reload Maven trong IDE.

Giữ generator `spring`, library `spring-boot`, delegatePattern, useSpringBoot4,
useJackson3 và Bean Validation theo runtime hiện tại. Đặt skipValidateSpec=false;
không bỏ qua kiểm tra đặc tả. Dùng `nullable: true` cho dữ liệu có thể null;
không dùng type null hoặc danh sách type của OpenAPI 3.1.

Swagger UI giữ để tra cứu tại `/swagger-ui/index.html`, đọc trực tiếp `/api.yaml`.
Nó không tham gia sinh Java. Đã bỏ customizer chuyển nullable sang null union
dành cho 3.1; cấu hình springdoc dùng OPENAPI_3_0. Các contract upstream AI độc lập,
không đổi theo phiên bản spec Mobile–Chat.
