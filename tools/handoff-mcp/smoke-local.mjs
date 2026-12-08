import assert from 'node:assert/strict';
import { Client } from '@modelcontextprotocol/client';
import { StdioClientTransport } from '@modelcontextprotocol/client/stdio';
import { HANDOFF_FILE, readSnapshot } from './server.mjs';
import { fileURLToPath } from 'node:url';

const client = new Client({ name: 'sacombank-local-smoke', version: '1.0.0' });
const transport = new StdioClientTransport({ command: process.execPath, args: [fileURLToPath(new URL('./server.mjs', import.meta.url))], stderr: 'pipe' });
try {
  await client.connect(transport);
  const { tools } = await client.listTools();
  assert.deepEqual(tools.map(t => t.name), ['get_handoff']);
  const result = await client.callTool({ name: 'get_handoff', arguments: {} });
  const actual = await readSnapshot(HANDOFF_FILE);
  assert.equal(result.structuredContent.content, actual.content);
  assert.equal(result.structuredContent.updatedAt, actual.updatedAt);
  assert.equal(result.isError, undefined);
  console.log(JSON.stringify({ transport: 'stdio', tool: 'get_handoff', pass: true, characters: actual.content.length, updatedAt: actual.updatedAt, chatgptVerified: false }));
} finally { await client.close(); }
