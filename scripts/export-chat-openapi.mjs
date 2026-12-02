import { readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';

// Parse the raw source so OpenAPI Generator's Java normalization cannot alter 3.1 null unions.
// YAML is a development tool only; it is not included in the React application bundle.
const require = createRequire(new URL('../frontend/package.json', import.meta.url));
const { parse } = require('yaml');
const source = new URL('../sacompay-chat-service/src/main/resources/static/api.yaml', import.meta.url);
const document = parse(await readFile(source, 'utf8'), { uniqueKeys: true });
if (!document.openapi?.startsWith('3.') || !document.paths?.['/sami/v1/chats'])
  throw new Error('The source is not the Chat OpenAPI document');
await writeFile(fileURLToPath(new URL('../contracts/chat-service.openapi.json', import.meta.url)), `${JSON.stringify(document, null, 2)}\n`);
console.log('Exported Chat OpenAPI JSON directly from static/api.yaml');
