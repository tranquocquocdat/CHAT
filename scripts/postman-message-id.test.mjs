import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { randomUUID } from 'node:crypto';
import { runInNewContext } from 'node:vm';

const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/;
for (const name of ['SAMI-ChatPay', 'SAMI-Mobile-Topup']) {
  test(`${name}: UUIDs are independent of session variables and replay keeps the ID`, () => {
    const collection = JSON.parse(readFileSync(new URL(`../postman/${name}.postman_collection.json`, import.meta.url)));
    const values = new Map();
    const pm = {
      collectionVariables: {
        get: key => values.get(key), set: (key, value) => values.set(key, value),
        unset: key => values.delete(key), toObject: () => Object.fromEntries(values),
      },
      variables: { replaceIn: text => text.replace(/\{\{([^}]+)\}\}/g, (_, key) => key === '$guid' ? randomUUID() : values.get(key) ?? '1') },
    };
    const transport = new Map();
    pm.variables.set = (key, value) => transport.set(key, value);
    const prepareTransport = () => {
      for (const event of collection.event || []) if (event.listen === 'prerequest')
        runInNewContext(event.script.exec.join('\n'), { pm });
    };
    prepareTransport();
    const firstNonce = transport.get('X-Nonce');
    prepareTransport();
    assert.match(firstNonce, uuid);
    assert.notEqual(firstNonce, transport.get('X-Nonce'));
    assert.ok(transport.get('X-RequestTime'));
    assert.match(transport.get('X-TraceId'), uuid);
    const send = item => {
      for (const event of item.event || []) if (event.listen === 'prerequest')
        runInNewContext(event.script.exec.join('\n'), { pm });
      return JSON.parse(pm.variables.replaceIn(item.request.body.raw)).clientMessageId;
    };
    const retry = collection.item.flatMap(folder => folder.item).find(item => /Retry/i.test(item.name));
    assert.throws(() => send(retry), /original message request/);
    for (const folder of collection.item) {
      let previous;
      for (const item of folder.item.filter(item => item.request.body)) {
        if (!item.request.body.raw.includes('clientMessageId')) continue;
        if (item.name.includes('Reject non-UUID')) {
          assert.equal(JSON.parse(item.request.body.raw).clientMessageId, 'not-a-uuid');
          continue;
        }
        assert.equal(item.request.header.length, 12);
        assert.equal(item.request.header.find(h => h.key === 'Authorization').value,
          folder.name.startsWith('09 -') ? 'Bearer demo-duplicate' : folder.name.startsWith('11 -') ? 'Bearer demo-empty' : 'Bearer {{AccessToken}}');
        assert.equal(item.request.header.find(h => h.key === 'X-LanguageCode').value, '{{X-LanguageCode}}');
        assert.ok(!Object.hasOwn(JSON.parse(pm.variables.replaceIn(item.request.body.raw)), 'language'));
        const id = send(item);
        assert.match(id, uuid, item.name);
        if (/Retry|Changed payload/i.test(item.name)) assert.equal(id, previous, item.name);
        else {
          assert.notEqual(id, previous);
          const next = send(item);
          assert.match(next, uuid);
          assert.notEqual(next, id, 'a new send creates a fresh UUID');
          previous = next;
        }
      }
    }
  });
}
