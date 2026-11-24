import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import test from 'node:test';

test('runtime defaults to Azure without a mock process', async () => {
  const start = await readFile(new URL('start-local.ps1', import.meta.url), 'utf8');
  const compose = await readFile(new URL('../compose.yaml', import.meta.url), 'utf8');
  const config = await readFile(
    new URL('../chat-service/src/main/resources/application.yml', import.meta.url),
    'utf8',
  );
  assert.doesNotMatch(start, /RemoteAi|ai-mock|8091|demo-internal-key/);
  assert.doesNotMatch(compose, /ai-mock|8091|demo-internal-key/);
  assert.match(config, /ai-url:.*https:\/\/ai-service\./);
  assert.match(config, /ai-key: \$\{AI_INTERNAL_KEY(?::)?\}/);
  assert.match(config, /ai-provider: \$\{AI_PROVIDER:contract\}/);
  assert.match(start, /IsNullOrWhiteSpace\(\$env:AI_INTERNAL_KEY\)/);
  assert.match(compose, /AI_INTERNAL_KEY:.*\$\{AI_INTERNAL_KEY:\?/);
});

test('test fixtures cannot become the runtime AI default', async () => {
  const check = await readFile(new URL('check.ps1', import.meta.url), 'utf8');
  const pkg = await readFile(new URL('../package.json', import.meta.url), 'utf8');
  assert.doesNotMatch(check + pkg, /ai-mock/);
});
