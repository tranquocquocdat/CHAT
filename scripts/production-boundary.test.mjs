import { test } from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
const main = 'sacompay-chat-service/src/main';

test('outbound business HTTP transport stays in client packages', () => {
  const source = `${main}/java/io/marketplace/services/chat`;
  for (const relative of fs.readdirSync(source, { recursive: true })) {
    if (!relative.endsWith('.java')) continue;
    const body = fs.readFileSync(`${source}/${relative}`, 'utf8');
    if (/import java\.net\.http\.|import org\.springframework\.web\.client\.|import org\.springframework\.web\.reactive\.function\.client\./.test(body)) {
      assert.match(relative.replaceAll('\\', '/'), /^client\//, relative);
    }
  }
});
test('fixture code, credentials, H2 support and demo controllers are test-only', () => {
  for (const relative of ['java/io/marketplace/services/chat/client/banking/mock/Fixtures.java',
    'java/io/marketplace/services/chat/config/LowercaseH2Database.java',
    'resources/application-local.yml','resources/fixtures/sacompay/banks.json']) {
    assert.equal(fs.existsSync(`${main}/${relative}`), false, relative);
    assert.equal(fs.existsSync(`sacompay-chat-service/src/test/${relative}`), true, relative);
  }
  assert.match(fs.readFileSync('sacompay-chat-service/pom.xml','utf8'), /<artifactId>h2<\/artifactId>\s*<scope>test<\/scope>/);
  const security = `${main}/java/io/marketplace/services/chat/common/security/`;
  for (const name of ['JwtCustomerAuthenticator.java','CurrentCustomer.java','CustomerAuthenticator.java']) {
    assert.equal(fs.existsSync(security + name), false, name);
  }
  assert.equal(fs.existsSync(`${main}/java/io/marketplace/services/chat/config/JwtTokenConfiguration.java`), false);
  assert.doesNotMatch(fs.readFileSync('sacompay-chat-service/pom.xml','utf8'), /spring-security-oauth2-jose/);
});
test('production contract exposes seven Chat operations without demo or simulation fields', () => {
  const spec=JSON.parse(fs.readFileSync('contracts/chat-service.openapi.json','utf8'));
  assert.equal(spec.paths['/sami/v1/demo/catalog'],undefined);
  assert.equal(spec.components.schemas.DemoCatalog,undefined);
  assert.equal(spec.components.schemas.TransactionReceipt.properties.simulated,undefined);
  assert.equal(Object.values(spec.paths).flatMap(p=>Object.keys(p).filter(k=>['get','post','patch','delete'].includes(k))).length,7);
});
