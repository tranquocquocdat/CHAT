import {test} from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
const catalog=JSON.parse(fs.readFileSync('contracts/chat-error-codes.json','utf8'));
test('Mobile errors use unique numeric codes matching the Java constants',()=>{
 const source=fs.readFileSync('sacompay-chat-service/src/main/java/io/marketplace/services/chat/common/exception/ErrorCode.java','utf8');
 const frontend=fs.readFileSync('frontend/src/error-codes.ts','utf8');
 const seen=new Set();
 for(const row of catalog.errors){
  assert.match(row.code,/^\d{3}\.S\d{2}\.\d{3}\.\d{2}$/);
  assert.equal(Number(row.code.split('.')[2]),row.http);
  assert.ok(!seen.has(row.code));seen.add(row.code);
  assert.ok(source.includes(`String ${row.constant} = "${row.code}"`),row.constant);
  assert.ok(frontend.includes(`${row.constant}: '${row.code}'`),row.constant);
  if(row.http===400)assert.ok(!catalog.reserved400Numbers.includes(Number(row.code.split('.')[3])));
 }
});
