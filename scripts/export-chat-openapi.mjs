import { readFile, writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { resolve } from 'node:path';

// The source YAML is authoritative. Maven exports JSON during generate-resources.
const build = process.env.CHAT_BUILD_DIRECTORY || fileURLToPath(new URL('../chat-service/target/', import.meta.url));
const source = resolve(build, 'generated-resources/openapi/openapi.json');
let document;
try {
  document = JSON.parse(await readFile(source, 'utf8'));
} catch (error) {
  throw new Error('Run mvn clean compile first; missing generated OpenAPI JSON: ' + source, { cause: error });
}
if (!document.openapi?.startsWith('3.') || !document.paths?.['/sami/v1/chats'])
  throw new Error('The build did not produce the Chat OpenAPI document');
await writeFile(fileURLToPath(new URL('../contracts/chat-service.openapi.json', import.meta.url)), `${JSON.stringify(document, null, 2)}\n`);
console.log('Exported Chat OpenAPI JSON from the Maven build; source is static/api.yaml');
