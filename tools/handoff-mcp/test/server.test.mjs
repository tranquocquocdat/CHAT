import { test } from 'node:test';
import assert from 'node:assert/strict';
import { mkdtemp, writeFile, rm, rmdir, utimes } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { Client } from '@modelcontextprotocol/client';
import { InMemoryTransport } from '@modelcontextprotocol/server';
import { createHandoffServer, readSnapshot } from '../server.mjs';

async function connection(t, read) {
  const server = createHandoffServer(read);
  const client = new Client({ name: 'handoff-local-test', version: '1.0.0' });
  const [a, b] = InMemoryTransport.createLinkedPair();
  await server.connect(a);
  await client.connect(b);
  t.after(async () => { await client.close(); await server.close(); });
  return client;
}

test('exposes exactly one parameterless read-only tool', async t => {
  const client = await connection(t, async () => ({ content: '# Sample', updatedAt: new Date().toISOString() }));
  const { tools } = await client.listTools();
  assert.deepEqual(tools.map(x => x.name), ['get_handoff']);
  assert.deepEqual(tools[0].inputSchema.properties, {});
  assert.equal(tools[0].inputSchema.additionalProperties, false);
  assert.equal(tools[0].annotations.readOnlyHint, true);
  assert.equal(tools[0].annotations.destructiveHint, false);
});

test('rejects path arguments without invoking the reader', async t => {
  let reads = 0;
  const client = await connection(t, async () => { reads++; return { content: '# Sample', updatedAt: new Date().toISOString() }; });
  const result = await client.callTool({ name: 'get_handoff', arguments: { path: '.env' } }).catch(() => ({ isError: true }));
  assert.equal(result.isError, true);
  assert.equal(reads, 0);
});

test('fresh tool calls read changed content and file update time', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'sami-handoff-'));
  t.after(async () => { await rm(join(dir, 'handoff.md'), { force: true }); await rmdir(dir); });
  const file = join(dir, 'handoff.md');
  await writeFile(file, '# First snapshot', 'utf8');
  const client = await connection(t, () => readSnapshot(file));
  const first = (await client.callTool({ name: 'get_handoff', arguments: {} })).structuredContent;
  await writeFile(file, '# Second snapshot', 'utf8');
  const later = new Date(Date.now() + 2000);
  await utimes(file, later, later);
  const second = (await client.callTool({ name: 'get_handoff', arguments: {} })).structuredContent;
  assert.equal(first.content, '# First snapshot');
  assert.equal(second.content, '# Second snapshot');
  assert.notEqual(second.updatedAt, first.updatedAt);
});

test('file failures do not disclose the underlying filesystem error', async t => {
  const client = await connection(t, async () => { throw Error('private-path-and-secret'); });
  const result = await client.callTool({ name: 'get_handoff', arguments: {} });
  assert.equal(result.isError, true);
  assert.doesNotMatch(JSON.stringify(result), /private-path-and-secret/);
});

test('refuses oversized handoff files', async t => {
  const dir = await mkdtemp(join(tmpdir(), 'sami-handoff-size-'));
  t.after(async () => { await rm(join(dir, 'handoff.md'), { force: true }); await rmdir(dir); });
  const file = join(dir, 'handoff.md');
  await writeFile(file, 'x'.repeat(65537), 'utf8');
  await assert.rejects(() => readSnapshot(file));
});
