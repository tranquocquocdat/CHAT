import { readFile } from 'node:fs/promises';
import { randomBytes, timingSafeEqual } from 'node:crypto';
import { resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { HANDOFF, writeHandoff } from './update-handoff.mjs';

export function acceptChatGPTRead(content, reportedCode) {
  const begin = '<!-- BEGIN VERIFICATION -->', end = '<!-- END VERIFICATION -->';
  const start = content.indexOf(begin), finish = content.indexOf(end);
  if (start < 0 || finish < start) throw Error('Verification section is missing.');
  const block = content.slice(start, finish);
  if (block.includes('E2E_COMPLETE')) throw Error('Both reads have already been recorded.');
  const expected = block.match(/Mã kiểm tra MCP: ([a-f0-9]{32})/)?.[1];
  const supplied = reportedCode.trim();
  if (!expected || !/^[a-f0-9]{32}$/.test(supplied) || !timingSafeEqual(Buffer.from(expected), Buffer.from(supplied)))
    throw Error('The reported code does not match. No code or verification state was changed.');
  const round = block.match(/Vòng: ([12])/)?.[1];
  if (!round) throw Error('Unknown verification round.');
  let phase, replacement;
  if (round === '1') {
    const next = randomBytes(16).toString('hex');
    phase = 'awaiting_second_read';
    replacement = `${begin}\nVòng: 2\nTrạng thái: lần đọc đầu khớp; đã đổi mã local, chờ gọi lại từ cùng chat ChatGPT.\nLần đọc đầu do người dùng chuyển lại: ${new Date().toISOString()}\nMã kiểm tra MCP: ${next}\n`;
  } else {
    phase = 'complete';
    replacement = block.replace(/^Trạng thái:.*$/m, 'Trạng thái: E2E_COMPLETE — người dùng đã chuyển lại đúng hai lần đọc ChatGPT, với hai mã khác nhau.')
      + `Lần đọc thứ hai do người dùng chuyển lại: ${new Date().toISOString()}\n`;
  }
  return { phase, content: content.slice(0, start) + replacement + content.slice(finish) };
}

if (process.argv[1] && resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  try {
    let reported = '';
    for await (const chunk of process.stdin) reported += chunk;
    const result = acceptChatGPTRead(await readFile(HANDOFF, 'utf8'), reported);
    await writeHandoff(result.content);
    console.log(JSON.stringify({ phase: result.phase, codePrinted: false, evidence: 'user-relayed ChatGPT tool response' }));
  } catch (error) {
    console.error(error.message);
    process.exitCode = 1;
  }
}
