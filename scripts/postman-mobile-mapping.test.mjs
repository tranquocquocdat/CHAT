import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

test('saved Mobile examples match request IDs and do not contain credential headers', () => {
  const samples = JSON.parse(readFileSync('postman/examples/mobile-mapping.responses.json', 'utf8'));
  assert.equal(samples.length, 33);
  for (const sample of samples) {
    if (sample.code >= 400) {
      assert.ok(Array.isArray(sample.body.errors));
      assert.equal(typeof sample.body.errors[0].showMessage, 'boolean');
      assert.equal('retryable' in sample.body, false);
    }
    assert.ok(sample.request.header.every(header => ['content-type', 'x-languagecode'].includes(header.key.toLowerCase())));
    for (const message of sample.body?.messages || sample.body?.items || []) {
      assert.equal('clientMessageId' in message, false);
    }
    if (sample.code === 200 && sample.request.method === 'POST' && sample.body?.messages) {
      assert.equal(sample.body.messages[0].messageId, JSON.parse(sample.request.body.raw).clientMessageId);
    }
  }
});

test('Mobile collections use typed PATCH choices and retain response examples', () => {
  for (const name of ['SAMI-ChatPay', 'SAMI-Mobile-Topup']) {
    const collection = JSON.parse(readFileSync(`postman/${name}.postman_collection.json`, 'utf8'));
    const expected = name === 'SAMI-ChatPay' ? ['09', '10', '11', '12', '13'] : ['10', '13'];
    for (const prefix of expected) {
      const folder = collection.item.find(item => item.name.startsWith(prefix + ' -'));
      assert.ok(folder, prefix);
      assert.ok(folder.item.every(item => item.response.length > 0), prefix + ' response examples');
      for (const item of folder.item.filter(item => item.request.method === 'POST' && item.request.url.raw.endsWith('/messages'))) {
        assert.equal(JSON.parse(item.request.body.raw).type, 'TEXT');
      }
      for (const item of folder.item.filter(item => item.request.method === 'PATCH')) {
        assert.match(item.request.url.raw, /\/drafts\/\{\{samiDraftId\}\}$/);
        const body=JSON.parse(item.request.body.raw.replace(/\{\{sami\w+\}\}/g,'1'));
        assert.ok(body.requestId);
        assert.ok(body.changes);
        assert.equal(body.clientMessageId,undefined);
        assert.equal(body.action,undefined);
        for(const example of item.response) {
          assert.deepEqual(JSON.parse(example.body).messages.map(message=>message.role),['SAMI']);
        }
      }
    }
  }
});
