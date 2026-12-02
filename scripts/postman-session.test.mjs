import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { runInNewContext } from 'node:vm';

for (const name of ['SAMI-ChatPay', 'SAMI-Mobile-Topup']) test(`${name}: session ID is saved, overrides stale environment and is cleared on close`, () => {
  const collection = JSON.parse(readFileSync(`postman/${name}.postman_collection.json`, 'utf8'));
  const values = new Map(), environment = new Map([['samiChatId','old-session']]), local = new Map();
  const scope = map => ({get:k=>map.get(k),set:(k,v)=>map.set(k,v),unset:k=>map.delete(k),toObject:()=>Object.fromEntries(map)});
  const pm = {collectionVariables:scope(values),environment:scope(environment),variables:{...scope(local),replaceIn:s=>s.replace('{{samiChatId}}',local.get('samiChatId')??environment.get('samiChatId')??values.get('samiChatId')??'{{samiChatId}}')},test:()=>{},response:{code:201,json:()=>({chatId:'new-session'})},request:{url:{toString:()=> '{{samiBaseUrl}}/sami/v1/chats/{{samiChatId}}/messages'}}};
  const run=(node,listen)=>{for(const event of node.event||[])if(event.listen===listen)runInNewContext(event.script.exec.join('\n'),{pm});};
  const folder=collection.item[0];const open=folder.item.find(i=>i.request.method==='POST'&&i.request.url.raw.endsWith('/chats'));const close=folder.item.find(i=>i.request.method==='DELETE');
  run(open,'test');
  assert.equal(values.get('samiChatId'),'new-session');
  assert.equal(environment.get('samiChatId'),'new-session');
  environment.set('samiChatId','stale');
  pm.variables.replaceIn=s=>s==='{{$guid}}'?'65edf0d2-00a0-4606-87f9-b2bbe8b8edcf':s.replace('{{samiChatId}}',local.get('samiChatId')??environment.get('samiChatId')??values.get('samiChatId')??'{{samiChatId}}');
  run(collection,'prerequest');
  assert.equal(local.get('samiChatId'),'new-session');
  pm.response.code=204;run(close,'test');
  assert.equal(values.has('samiChatId'),false);assert.equal(environment.has('samiChatId'),false);
  local.clear();assert.throws(()=>run(collection,'prerequest'),/Open session/);
});
