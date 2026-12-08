# SACOMBANK — ChatGPT đọc handoff từ Codex local

MCP chỉ chia sẻ `shared-context/handoff.md`, không chia sẻ toàn repo hay lịch sử Codex.
`get_handoff()` không nhận tham số, chỉ trả `{content, updatedAt}` và đọc lại file ở
mỗi lần gọi. Server dùng official MCP SDK v2 (`@modelcontextprotocol/server` 2.4.0),
stdio; tunnel chạy outbound qua client chính thức của OpenAI. Không có public port.

## Trạng thái đã kiểm tra ngày 05/12/2026

- Windows x64; PowerShell 5.1; Codex CLI 0.157.1 đã đăng nhập ChatGPT; Node 22.14.0.
- Repo thực tế `E:\IT-project\sami`, branch/HEAD/working tree lấy bằng Git vào handoff.
- MCP local: 7 tests đạt và smoke qua stdio SDK client đạt. Test fresh-read dùng
  fixture riêng, không được tính là ChatGPT end-to-end.
- OpenAI tunnel-client 0.0.22 đã tải từ release chính thức và kiểm SHA-256.
- Người dùng xác nhận: ChatGPT **Personal** có Add custom MCP server → Tunnel;
  personal Platform organization có trang Tunnels/nút tạo. Gói cụ thể, quyền của
  runtime key và association của tunnel thật chưa xác nhận.
- Đã nhận tunnel_id, tạo profile và đọc được runtime key mã hóa trên Windows.
  Doctor kiểm cấu hình local đạt; lần chạy thật nhận **401 Unauthorized** khi lấy
  metadata và polling OpenAI. Đã dừng tiến trình; cần nhập lại secret API key hợp lệ
  của đúng personal organization, có Tunnels Read + Use.
- Health/ready local trả 200 trong khi polling nhận 401; không dùng hai endpoint
  local này làm bằng chứng đã kết nối OpenAI. Tool scan và hai lần đọc ChatGPT
  vẫn chưa xác minh (0/2).

Project **SACOMBANK** là Project trong ChatGPT Personal, không phải workspace riêng.
Giữ Personal khi chọn workspace. Platform organization là đối tượng quyền riêng;
đăng nhập cùng tài khoản không tự xác nhận quyền tunnel hoặc association.

## Hoàn tất phần giao diện / quyền

1. Mở https://platform.openai.com/settings/organization/tunnels và chọn **personal
   organization cùng tài khoản**. Dùng lại tunnel phù hợp hoặc tạo tên
   **SACOMBANK Codex Handoff**; gắn personal organization và ChatGPT Personal đích
   khi UI có trường association. Không chọn workspace công ty. Ghi lại tunnel_id.
2. Quyền tạo/sửa tunnel: **Tunnels Read + Manage**. Tạo runtime API key riêng tại
   https://platform.openai.com/settings/organization/api-keys, chọn Restricted,
   **Tunnels Read + Use**. Không dùng admin key cho runtime; không gửi key vào chat.
3. Trong PowerShell trên máy này, tại repo:

   ```powershell
   cd E:\IT-project\sami
   .\tools\handoff-mcp\Tunnel.ps1 -Action Configure
   ```

   Nhập tunnel_id; nhập runtime key ở prompt ẩn. Key được Export-Clixml thành
   SecureString mã hóa theo tài khoản Windows hiện tại, trong file bị Git ignore
   `.local/handoff-mcp/runtime-key.xml`. YAML chỉ chứa tham chiếu env, không chứa key.
   Khi chạy, wrapper giải mã vào environment của process rồi khôi phục khi thoát.
4. Kiểm tra và chạy (giữ terminal này mở):

   ```powershell
   .\tools\handoff-mcp\Tunnel.ps1 -Action Doctor
   .\tools\handoff-mcp\Tunnel.ps1 -Action Start
   ```

   Doctor không đạt thì xử lý đúng lỗi quyền/key/association; không chuyển sang
   public tunnel. Start tự khởi động stdio MCP. Health/admin chỉ bind
   `127.0.0.1` trên cổng ngẫu nhiên. Terminal khác kiểm tra:

   ```powershell
   .\tools\handoff-mcp\Tunnel.ps1 -Action Status
   ```

   Chỉ tiếp tục khi runtime healthy/ready và polling OpenAI hoạt động. Doctor chỉ
   xác minh cấu hình local; health/ready có thể trả 200 dù OpenAI đang trả 401.
   Nếu metadata/polling trả 401, dừng bằng Ctrl+C và nhập lại secret API key đầy đủ
   bằng Configure; không nhập tên/ID của key. Nếu không còn secret, tạo runtime
   key Restricted mới trong đúng personal organization, có Tunnels Read + Use.
5. Mở https://chatgpt.com/plugins trong **Personal** → **+ → Add custom MCP server**:

   | Trường | Giá trị |
   |---|---|
   | Name | SACOMBANK Local Handoff |
   | Description | Read-only curated progress from Codex local |
   | Connection | Tunnel |
   | Tunnel | Chọn tunnel đã tạo hoặc nhập đúng tunnel_id |
   | Authentication | No authentication cho MCP stdio này; quyền truy cập đi qua Secure MCP Tunnel |

   Tự xem cảnh báo và xác nhận **I understand and want to continue**, rồi
   **Create as a plugin**. Scan phải thấy đúng một tool `get_handoff`, read-only,
   không có tham số. Cài plugin trong Personal. Không publish ra public/workspace khác.
6. Trong Project SACOMBANK, mở chat hỗ trợ plugin, chọn `@SACOMBANK Local Handoff`.
   Nếu UI buộc tạo chat mới để nhận tool, tạo chat mới trong chính Project.
   Nếu Project không cho chọn plugin hoặc tài khoản chặn tool, báo đúng lỗi/mục
   thiếu; không coi lần thử ngoài Project là đã đạt mục tiêu trong Project.

## Xác minh hai lần trong cùng chat

Dán câu này, không thêm mã local:

> Gọi mới tool get_handoff() của SACOMBANK Local Handoff, không truyền tham số.
> Từ kết quả tool, cho tôi updatedAt và nguyên văn dòng “Mã kiểm tra MCP”.
> Không dùng lại kết quả hay mã đã nhớ trong hội thoại. Nếu không gọi được tool,
> nói rõ lỗi thay vì suy đoán mã.

Sau khi ChatGPT trả mã lần đầu, chuyển kết quả lại cho Codex hoặc chạy trên máy:

```powershell
.\tools\handoff-mcp\Verify-ChatGPTRead.ps1
```

Nhập **mã ChatGPT vừa trả**, không lấy mã trực tiếp từ file local. Nếu khớp vòng 1,
script tự đổi sang mã ngẫu nhiên khác và không in mã mới. Trong **cùng chat**, chọn
lại `@SACOMBANK Local Handoff` và dán lại câu trên để buộc gọi mới.
Chuyển mã lần 2 lại cho Codex hoặc chạy Verify-ChatGPTRead lần nữa. Chỉ mã mới
khớp mới chuyển sang E2E_COMPLETE. Đây là xác minh dựa trên kết quả ChatGPT do
người dùng chuyển lại; test local không gọi script xác nhận trên file thật.

## Sau khi tắt máy và dùng hằng ngày

```powershell
cd E:\IT-project\sami
.\tools\handoff-mcp\Tunnel.ps1 -Action Start
```

Giữ terminal mở; Ctrl+C dừng tunnel và stdio MCP. Không cần tạo tunnel/plugin lại
nếu ID và quyền còn hợp lệ. Chỉ chạy một runtime cho tunnel này. Nếu Windows user
hoặc runtime key thay đổi, chạy Configure lại để mã hóa key cho user hiện tại.

Khi cần đồng bộ tiến độ, nói **“cập nhật handoff”** với Codex trong repo này.
Codex chạy `node tools/handoff-mcp/update-handoff.mjs`, cập nhật phần công việc/test
theo bằng chứng, giữ quyết định và mã xác minh đang dùng. ChatGPT không tự đọc Codex
history; yêu cầu nó gọi mới `get_handoff()` để đọc bản vừa cập nhật.

Lệnh kiểm thử / cài lại local (không xác minh ChatGPT):

```powershell
npm.cmd --prefix tools/handoff-mcp ci --ignore-scripts --no-audit --no-fund
npm.cmd --prefix tools/handoff-mcp test
node tools/handoff-mcp/smoke-local.mjs
.\tools\handoff-mcp\Tunnel.ps1 -Action Install
```

Install lấy latest release từ OpenAI GitHub, xác minh SHA-256, chỉ cài dưới
`.local/handoff-mcp`; không cài global hay chạy cloudflared/ngrok.
Folder template-profiles dùng tunnel_id toàn số 0 chỉ để kiểm tra CLI offline;
không dùng template đó để kết nối ChatGPT.

## Nguồn chính thức đã đối chiếu

- https://developers.openai.com/api/docs/guides/secure-mcp-tunnels
- https://help.openai.com/en/articles/12584461-connecting-custom-mcp-servers-in-chatgpt
- https://developers.openai.com/plugins/deploy/connect-chatgpt
- https://github.com/openai/tunnel-client/blob/master/docs/onboarding.md
- https://github.com/openai/tunnel-client/blob/master/docs/permissions.md
- https://github.com/modelcontextprotocol/typescript-sdk
