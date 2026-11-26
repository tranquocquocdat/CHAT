import assert from 'node:assert/strict';
import { execFile } from 'node:child_process';
import { copyFile, mkdir, mkdtemp, readFile, rm, writeFile } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { promisify } from 'node:util';
import test from 'node:test';

const execute = promisify(execFile);
async function workspace(t) {
  const root = await mkdtemp(join(tmpdir(), 'sami-ai-postman-'));
  t.after(() => {
    assert.ok(root.startsWith(join(tmpdir(), 'sami-ai-postman-')));
    return rm(root, { recursive: true, force: true });
  });
  await mkdir(join(root, 'scripts'));
  await mkdir(join(root, '.local'));
  await mkdir(join(root, 'contracts/fixtures/vietqr'), { recursive: true });
  await mkdir(join(root, 'contracts/fixtures/images'), { recursive: true });
  for (const fixture of ['vietqr/vietqr-amount.png', 'vietqr/vietqr-no-amount.png', 'vietqr/topup-details.png', 'images/transfer-details.png']) {
    await copyFile(new URL('../contracts/fixtures/' + fixture, import.meta.url), join(root, 'contracts/fixtures', fixture));
  }
  const script = join(root, 'scripts/generate-ai-postman.mjs');
  await copyFile(new URL('./generate-ai-postman.mjs', import.meta.url), script);
  const env = { ...process.env };
  delete env.AI_INTERNAL_KEY;
  delete env.AI_BASE_URL;
  return {
    key: (value) => writeFile(join(root, '.local/ai-remote.env'), `AI_INTERNAL_KEY=${value}\n`),
    clearKey: () => rm(join(root, '.local/ai-remote.env')),
    run: () => execute(process.execPath, [script], { env }),
    read: async (file) => JSON.parse(await readFile(join(root, 'postman', file), 'utf8')),
  };
}
const keyOf = (env) => env.values.find((v) => v.key === 'samiAiInternalKey')?.value;

test('default generation puts configured key in one ready environment and leaves template empty', async (t) => {
  const w = await workspace(t);
  await w.key('fake-test-key-a');
  const result = await w.run();
  const ready = await w.read('SAMI-AI-Azure.postman_environment.json');
  const template = await w.read('templates/SAMI-AI-Azure.postman_environment.template.json');
  assert.equal(keyOf(ready), 'fake-test-key-a');
  assert.equal(keyOf(template), '');
  assert.notEqual(ready.id, template.id);
  assert.notEqual(ready.name, template.name);
  assert.doesNotMatch(result.stdout, /fake-test-key-a/);
});

test('regeneration updates from the configured key and preserves existing key if source disappears', async (t) => {
  const w = await workspace(t);
  await w.key('fake-test-key-a');
  await w.run();
  await w.key('fake-test-key-b');
  await w.run();
  const before = await w.read('SAMI-AI-Azure.postman_environment.json');
  assert.equal(keyOf(before), 'fake-test-key-b');
  await w.clearKey();
  await w.run();
  assert.deepEqual(await w.read('SAMI-AI-Azure.postman_environment.json'), before);
});

test('without credentials generator never creates a misleading blank ready environment', async (t) => {
  const w = await workspace(t);
  await w.run();
  await assert.rejects(w.read('SAMI-AI-Azure.postman_environment.json'), { code: 'ENOENT' });
  assert.equal(
    keyOf(await w.read('templates/SAMI-AI-Azure.postman_environment.template.json')),
    '',
  );
});
