import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import test from 'node:test';

test('chat runtime has no Redis dependency or application lease layer', async () => {
  const root = new URL('../', import.meta.url);
  const files = await Promise.all(
    [
      'sacompay-chat-service/pom.xml',
      'sacompay-chat-service/src/main/resources/application.yml',
      'sacompay-chat-service/src/test/resources/application-local.yml',
      'sacompay-chat-service/src/main/resources/application-sacompay.yml',
      'sacompay-chat-service/src/main/java/io/marketplace/services/chat/service/ChatService.java',
      'compose.yaml',
    ].map((path) => readFile(new URL(path, root), 'utf8')),
  );
  assert.doesNotMatch(
    files.join('\n'),
    /spring-boot-starter-data-redis|SessionLease|chat\.lease|lease:|REDIS_HOST|REDIS_PORT|^  redis:/m,
  );
});

test('runtime defaults to Azure without a mock process', async () => {
  const start = await readFile(new URL('start-local.ps1', import.meta.url), 'utf8');
  const compose = await readFile(new URL('../compose.yaml', import.meta.url), 'utf8');
  const config = await readFile(
    new URL('../sacompay-chat-service/src/main/resources/application.yml', import.meta.url),
    'utf8',
  );
  assert.doesNotMatch(start, /RemoteAi|ai-mock|8091|demo-internal-key/);
  assert.doesNotMatch(compose, /ai-mock|8091|demo-internal-key/);
  assert.match(config, /base-url: \$\{AI_BASE_URL:\}/);
  assert.match(config, /default: sacompay/);
  assert.match(config, /key: \$\{AI_INTERNAL_KEY:\}/);
  assert.match(config, /provider: azure/);
  assert.doesNotMatch(config + compose, /OLLAMA|ollama|11434/);
  assert.doesNotMatch(start, /ai-service\.|localhost:11434|\$env:AI_PROVIDER\s*=/);
  assert.match(start, /\$PSBoundParameters\.ContainsKey\('AiTimeoutMs'\)/);
  assert.doesNotMatch(compose, /AI_INTERNAL_KEY:.*\$\{AI_INTERNAL_KEY:\?/);
});

test('test fixtures cannot become the runtime AI default', async () => {
  const check = await readFile(new URL('check.ps1', import.meta.url), 'utf8');
  const pkg = await readFile(new URL('../package.json', import.meta.url), 'utf8');
  assert.doesNotMatch(check + pkg, /ai-mock/);
});
