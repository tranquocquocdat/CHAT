import { execFileSync } from 'node:child_process';
import { mkdir, readFile, writeFile, rename, lstat } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { randomBytes } from 'node:crypto';

export const REPO = resolve(dirname(fileURLToPath(import.meta.url)), '../..');
export const HANDOFF = resolve(REPO, 'shared-context/handoff.md');
const begin = '<!-- BEGIN GIT FACTS -->', end = '<!-- END GIT FACTS -->';

function git(args) { return execFileSync('git', args, { cwd: REPO, encoding: 'utf8', windowsHide: true }).trim(); }
function optional(command, args) { try { return execFileSync(command, args, { cwd: REPO, encoding: 'utf8', windowsHide: true, stdio: ['ignore', 'pipe', 'ignore'] }).trim(); } catch { return 'chưa xác nhận'; } }
function publicRemote() {
  const raw = optional('git', ['config', '--get', 'remote.origin.url']);
  if (raw === 'chưa xác nhận') return raw;
  if (/^https?:\/\//i.test(raw)) { const url = new URL(raw); return `${url.protocol}//${url.host}${url.pathname}`; }
  if (/^[\w.-]+@[\w.-]+:[\w./-]+$/.test(raw)) return raw;
  return 'chưa xác nhận (không công bố remote không chuẩn)';
}

export async function writeHandoff(content) {
  await mkdir(dirname(HANDOFF), { recursive: true });
  const existing = await lstat(HANDOFF).catch(e => { if (e.code !== 'ENOENT') throw e; return null; });
  if (existing?.isSymbolicLink()) throw Error('Refusing to replace a linked handoff');
  const temporary = `${HANDOFF}.${randomBytes(6).toString('hex')}.tmp`;
  await writeFile(temporary, content, { encoding: 'utf8', mode: 0o600 });
  await rename(temporary, HANDOFF);
}

export async function updateHandoff() {
  const status = git(['status', '--short', '--untracked-files=all']).split(/\r?\n/).filter(Boolean);
  const safe = status.filter(line => !/(?:^|[/\\])\.env(?:[.\s]|$)|\.private\.|(?:token|credential|customer-log|runtime-key)/i.test(line));
  const block = `${begin}\n## Thông tin Git lấy từ repo thực tế\n\n- Cập nhật: ${new Date().toISOString()} (UTC; múi giờ làm việc Asia/Bangkok).\n- Repo: ${git(['rev-parse', '--show-toplevel'])}\n- Remote: ${publicRemote()}\n- Branch: ${git(['branch', '--show-current']) || 'chưa xác nhận (detached HEAD)'}\n- Commit gần nhất: ${git(['rev-parse', 'HEAD'])}\n- Ngày commit / nội dung: ${git(['log', '-1', '--format=%cs — %s'])}\n- Codex: ${optional('codex', ['--version'])}\n- Runtime MCP: Node.js ${process.version}; Windows ${process.platform === 'win32' ? 'đã xác nhận' : 'chưa xác nhận'}.\n- Trạng thái working tree: ${status.length} mục chưa commit; ${status.length-safe.length} mục bị loại khỏi bản chia sẻ theo tên nhạy cảm. Chỉ liệt kê tên file, không lấy diff/nội dung.\n\n\`\`\`text\n${safe.join('\n') || '(sạch)'}\n\`\`\`\n${end}`;
  let content = await readFile(HANDOFF, 'utf8').catch(e => { if (e.code !== 'ENOENT') throw e; return null; });
  if (content === null) content = `# SACOMBANK — Handoff Codex local\n\nĐây là bản ngữ cảnh chủ động chia sẻ, không phải toàn bộ lịch sử Codex.\n\n${begin}\n${end}\n\n## Ticket và phạm vi\n\n- Ticket đang gắn với lần thiết lập MCP: **chưa xác nhận**.\n- Tham chiếu từ trao đổi trước: SPAY-3365 (https://pmo-sacombank.atlassian.net/browse/SPAY-3365); chưa xác nhận toàn bộ thay đổi đang chờ commit thuộc ticket này.\n- Dự án: SAMI Chat Service cho SacomPay; chuyển tiền và nạp điện thoại.\n\n## Quyết định còn hiệu lực\n\n- Làm trên main; không tạo nhánh/worktree hay tự commit khi chưa được yêu cầu.\n- Java 21, Spring Boot, JPA/Liquibase; bốn bảng hiện hành; không sửa migration đã áp dụng. Oracle thật chưa được kiểm thử trong các lần xác minh vừa rồi.\n- Main dùng AI Azure theo API nghiệp vụ /understand. Ollama ở nhánh riêng, không đưa lại vào main. Không chia sẻ credential trong handoff.\n- Mobile dùng OpenAPI-first/camelCase; USER.messageId là client UUID; giữ lịch sử theo cursor, replay/hash/fencing và hai transaction ngắn; không giữ transaction khi gọi dịch vụ ngoài.\n- Transfer/topup cùng 6 vai trò: Processor, DraftUpdater, ReplyComposer, Form, DraftState, AiFields; thành phần đặc thù ở support. Giữ logic và contract hiện hành.\n- Nội dung text/ảnh gọi AI; sửa phiếu và đồng bộ kết quả dùng API riêng. Chat không thực hiện chuyển tiền/nạp tiền thật hoặc MFA.\n- MCP này chỉ đọc đúng handoff.md. ChatGPT là client cần kết nối; đăng ký MCP vào Codex local không thay thế kết nối ChatGPT.\n\n## Công việc và kiểm thử đã xác minh\n\n- Đã refactor feature, RestClient AI, repository và bảng tra handler; thay đổi còn ở working tree, chưa commit.\n- Lần kiểm tra BE gần nhất cho cấu trúc feature: Maven verify BUILD SUCCESS, 287 tests, 0 failures/errors/skips; kiểm cấu trúc 4/4 đạt. Đây là kết quả của lượt làm việc trước, không phải vừa chạy lại khi cập nhật handoff.\n- 122 snapshot contract/FE/AI DTO/Postman/migration đã đối chiếu không đổi sau refactor; kiểm Oracle live chưa xác nhận.\n- MCP local: đang thiết lập; kết nối ChatGPT/tunnel và hai vòng kiểm tra mã **chưa xác nhận**.\n\n## Công việc tiếp theo\n\n1. Hoàn tất MCP/tunnel cho tài khoản cá nhân: gói/quyền ChatGPT, Platform organization, tunnel_id, runtime key Read+Use còn cần xác nhận trên UI.\n2. Đọc mã kiểm tra qua get_handoff từ Project SACOMBANK, đổi mã local rồi đọc lại trong cùng chat; chỉ hoàn tất sau hai lần đúng.\n3. Yêu cầu upload ảnh local trước đó vẫn đang chờ: mới khảo sát luồng, chưa thêm code upload. Dự kiến lưu trong .local/uploads và gửi Base64 hiện có sang AI; không mô tả phần này là đã làm xong.\n4. Commit/restart BE: chưa được yêu cầu ở lượt thiết lập MCP này.\n\n## Quy ước cập nhật\n\nKhi người dùng nói “cập nhật handoff”, Codex cập nhật chính file này. Chạy node tools/handoff-mcp/update-handoff.mjs để cập nhật Git; sửa các phần công việc/test/bước tiếp theo theo bằng chứng mới. Giữ các quyết định còn hiệu lực; không lấy .env, token, log khách hàng hoặc transcript Codex. Tool đọc file mới ở mỗi lần gọi, không tự chạy Git hay sửa file.\n\n## Kiểm tra kết nối từ ChatGPT\n\n<!-- BEGIN VERIFICATION -->\nVòng: 1\nTrạng thái: chờ lần đọc đầu từ ChatGPT, chưa hoàn tất.\nMã kiểm tra MCP: ${randomBytes(16).toString('hex')}\n<!-- END VERIFICATION -->\n`;
  if (!content.includes(begin) || !content.includes(end)) throw Error('Git markers missing; preserve the file and fix markers manually');
  content = content.slice(0, content.indexOf(begin)) + block + content.slice(content.indexOf(end)+end.length);
  await writeHandoff(content);
  return { file: 'shared-context/handoff.md', gitEntries: status.length };
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  console.log(JSON.stringify(await updateHandoff()));
}
