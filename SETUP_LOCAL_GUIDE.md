# 🚀 Hướng dẫn Chạy SAMI ChatPay Local

**Ngày**: 08/12/2026  
**Project**: SacomPay SAMI ChatPay Service  
**Phạm vi**: Setup local development environment

---

## 📋 Yêu cầu hệ thống

### Phần cứng
- RAM: Tối thiểu 4GB (khuyến 8GB+)
- Ổ cứng: 2GB free space

### Phần mềm (cần cài đặt)
- ✅ **Java 21** - [Download OpenJDK 21](https://www.microsoft.com/openjdk)
- ✅ **Maven 3.9+** - [Download Maven](https://maven.apache.org/download.cgi)
- ✅ **Node.js 22** - [Download Node.js](https://nodejs.org/)
- ✅ **Git** - [Download Git](https://git-scm.com/)
- ✅ **PowerShell 7+** (or Windows PowerShell)

### Kiểm tra cài đặt
```powershell
java -version
mvn -version
node -version
git --version
```

---

## 📂 Step 1: Clone Repository

```powershell
# Clone từ GitHub
git clone https://github.com/tranquocquocdat/CHAT.git
cd CHAT

# Hoặc nếu đã có local folder
cd e:\IT-project\sami
```

**Xác minh structure:**
```powershell
ls -la
# Nên thấy:
# - sacompay-chat-service/   (Backend Java)
# - frontend/                (React)
# - docs/                    (Documentation)
# - scripts/                 (Setup scripts)
# - postman/                 (API collections)
```

---

## 🔧 Step 2: Cấu hình môi trường

### 2.1 Thiết lập JAVA_HOME

**Windows PowerShell:**
```powershell
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.11.10-hotspot"

# Verify
$env:JAVA_HOME
java -version
```

> ⚠️ **Important**: Điều này cần làm mỗi lần mở PowerShell mới, hoặc thêm vào profile:
```powershell
# Mở $PROFILE
notepad $PROFILE

# Thêm vào cuối file:
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.11.10-hotspot"
```

### 2.2 Setup AI credentials (tùy chọn)

Nếu muốn test với **Azure AI** thực tế:

```powershell
# Tạo file .local/ai-remote.env
# Nội dung:
# AI_BASE_URL=https://ai-service.proudglacier-05bf3bcc.southeastasia.azurecontainerapps.io
# AI_INTERNAL_KEY=<your-key-here>

# File này bị ignore git - không lộ key
```

Nếu không setup, local sẽ dùng **fixture mock** (đủ cho demo).

---

## 🏗️ Step 3: Build Backend

### Option A: Tự động (Recommended)
```powershell
cd e:\IT-project\sami

# Chạy script tự động
powershell -ExecutionPolicy Bypass -File scripts/start-local.ps1
```

Script sẽ:
- ✅ Build Backend (Maven)
- ✅ Install Frontend dependencies (npm)
- ✅ Start Java Chat Service (port 8080, H2 database)
- ✅ Start React frontend (port 5173, Vite dev server)
- ✅ Open http://127.0.0.1:5173

Logs sẽ được lưu tại `.local/chat.log` và `.local/web.log`

### Option B: Thủ công (nếu auto script lỗi)

#### Build Backend
```powershell
cd e:\IT-project\sami
cd sacompay-chat-service

# Clean + compile
mvn clean compile -DskipTests

# Run tests (optional)
mvn test

# Package
mvn package -DskipTests
```

#### Setup Frontend
```powershell
cd e:\IT-project\sami\frontend

# Install dependencies
npm ci

# Run dev server
npm run dev -- --host 127.0.0.1
```

#### Start Java Service
```powershell
# Mở PowerShell window khác
cd e:\IT-project\sami

# Set JAVA_HOME
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.11.10-hotspot"

# Run with local profile + H2 database
java -Dspring.profiles.active=local `
     -Dserver.port=8080 `
     -Dspring.datasource.url="jdbc:h2:file:.local/chat;MODE=Oracle;DATABASE_TO_LOWER=TRUE;DB_CLOSE_ON_EXIT=FALSE" `
     -jar sacompay-chat-service/target/sacompay-chat-service-0.1.0.jar
```

---

## 🌐 Step 4: Truy cập ứng dụng

Mở trình duyệt:
```
http://127.0.0.1:5173
```

**Nếu port khác:**
- Backend: http://127.0.0.1:8080
- Frontend: http://127.0.0.1:5173
- Banking Mock: http://127.0.0.1:8092 (nếu enabled)

---

## 🧪 Step 5: Test chức năng

### Demo Flow 1: Chuyển tiền
```
1. Mở chat Sami
2. Gửi: "Chuyển mẹ tiền chợ"
3. Gửi: "500k"
4. Xem phiếu được cập nhật
5. Sửa thông tin nếu cần
```

### Demo Flow 2: Nạp điện thoại
```
1. Gửi: "Nạp điện thoại cho 0981234567"
2. Gửi: "50k"
3. Xem mệnh giá/hạn mức từ banking mock
```

### Demo Flow 3: Gửi ảnh
```
1. Chụp/chọn ảnh QR hoặc thông tin chuyển tiền
2. Gửi ảnh
3. AI xử lý (fixture + mô phỏng hoặc Azure)
4. Phiếu được điền từ ảnh
```

---

## 🔧 Troubleshooting

### ❌ Port 8080 / 5173 đã được dùng
```powershell
# Dừng các tiến trình cũ
powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1

# Hoặc tìm/kill process
netstat -ano | findstr :8080
taskkill /PID <PID> /F
```

### ❌ Build lỗi "JAVA_HOME not set"
```powershell
# Thiết lập JAVA_HOME trong session hiện tại
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.11.10-hotspot"

# Verify
java -version

# Chạy lại build
mvn clean compile
```

### ❌ Maven not found
```powershell
# Thêm Maven tới PATH
$env:PATH = "C:\apache-maven-3.9.x\bin;$env:PATH"

# Verify
mvn -version
```

### ❌ Node modules lỗi
```powershell
cd frontend

# Clean install
rm -r node_modules
npm ci
npm run dev
```

### ❌ React không tải lên
```
✓ Kiểm tra http://127.0.0.1:5173
✓ Kiểm tra .local/web.log
✓ Kiểm tra network > Backend 8080 responds
```

---

## 📡 Testing bằng Postman

### Import Collection
1. Mở Postman
2. Import file: `postman/SAMI-ChatPay.postman_collection.json`
3. Import environment: `postman/SAMI-Local.postman_environment.json`

### Test API
```
POST /sami/v1/chats
  → Open new chat session

POST /sami/v1/chats/{chatId}/messages
  → Send text/image message

GET /sami/v1/chats/{chatId}/messages?limit=20
  → Load chat history

DELETE /sami/v1/chats/{chatId}
  → Close chat session
```

---

## 🗄️ Database - H2 Local

### Mở H2 Console
```
http://localhost:8080/h2-console

JDBC URL: jdbc:h2:file:.local/chat;MODE=Oracle;DATABASE_TO_LOWER=TRUE
User: sa
Password: (empty)
```

### Xem bảng
```sql
SELECT * FROM chat_session;
SELECT * FROM chat_message;
SELECT * FROM chat_turn;
SELECT * FROM transfer_draft;
```

---

## 📝 Logs & Debugging

### Xem logs
```powershell
# Backend logs
Get-Content .local/chat.log -Tail 50 -Wait

# Frontend logs
Get-Content .local/web.log -Tail 50 -Wait

# System error logs
Get-Content .local/chat.err.log
Get-Content .local/web.err.log
```

### Debug trong IntelliJ

1. **Open Project**: `sacompay-chat-service/pom.xml`
2. **Select Config**: `SAMI Local Debug` (nếu có) hoặc tạo:
   - Main Class: `io.marketplace.services.chat.LocalChatApplication`
   - VM Options: `-Dspring.profiles.active=local,debug`
   - Working Directory: `$ProjectFileDir`
3. **Run/Debug**: F5 hoặc Shift+F9
4. **Frontend**: Vẫn chạy `npm run dev` riêng

---

## 🛑 Dừng Services

### Auto script
```powershell
powershell -ExecutionPolicy Bypass -File scripts/stop-local.ps1
```

### Thủ công
```powershell
# Tìm processes
Get-Process java, node

# Kill nếu cần
Stop-Process -Name java -Force
Stop-Process -Name node -Force

# Hoặc theo PID
taskkill /PID <PID> /F
```

---

## 🚀 Next Steps

Sau khi setup thành công:

1. **Đọc documentation**
   - `docs/feature-architecture.md` - Hiểu design
   - `docs/typed-chat-flow.md` - Request flow
   - `docs/team-contract.md` - API contract

2. **Modify & Deploy**
   - Edit backend code ở `sacompay-chat-service/src/main/java`
   - Edit frontend ở `frontend/src`
   - Rebuild & test local

3. **Push changes**
   ```powershell
   git add .
   git commit -m "Your changes"
   git push origin main
   ```

---

## 📞 Support & FAQ

### Q: Phải setup mỗi lần chạy không?
**A**: Không. Build result được cache, chỉ cần chạy script/commands again.

### Q: Có thể dùng Oracle local không?
**A**: Có, chỉnh profile thành `sacompay` trong script. Cần Oracle instance running.

### Q: AI mô phỏng hay thực?
**A**: Mặc định fixture mock (không gọi Azure). Setup `.local/ai-remote.env` để thực.

### Q: Làm sao để clean slate?
**A**:
```powershell
# Xóa database + logs
rm -r .local/

# Clean build
mvn clean

# Chạy lại
./scripts/start-local.ps1
```

---

## 🎯 Tóm tắt

```powershell
# 1. Clone
git clone https://github.com/tranquocquocdat/CHAT.git
cd CHAT

# 2. Setup Java
$env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-21.0.11.10-hotspot"

# 3. Run all-in-one
powershell -ExecutionPolicy Bypass -File scripts/start-local.ps1

# 4. Open browser
# http://127.0.0.1:5173

# 5. Play with Sami!
```

✅ **Ready to code!** 🚀
