import { test } from 'node:test';
import assert from 'node:assert/strict';
import { acceptChatGPTRead } from '../verify-readback.mjs';

const code = 'a'.repeat(32);
const content = `Notes stay intact\n<!-- BEGIN VERIFICATION -->\nVòng: 1\nTrạng thái: chờ\nMã kiểm tra MCP: ${code}\n<!-- END VERIFICATION -->\n`;

test('a wrong readback cannot advance or rotate verification', () => {
  assert.throws(() => acceptChatGPTRead(content, 'b'.repeat(32)));
});
test('first correct read rotates the code; only the new code completes round two', () => {
  const first = acceptChatGPTRead(content, code);
  assert.equal(first.phase, 'awaiting_second_read');
  assert.match(first.content, /^Notes stay intact/);
  const next = first.content.match(/Mã kiểm tra MCP: ([a-f0-9]{32})/)[1];
  assert.notEqual(next, code);
  assert.throws(() => acceptChatGPTRead(first.content, code));
  const second = acceptChatGPTRead(first.content, next);
  assert.equal(second.phase, 'complete');
  assert.match(second.content, /hai lần/);
});
