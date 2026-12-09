import {test} from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import crypto from 'node:crypto';
const root='sacompay-chat-service';
test('shared workflow models and business-specific models have clear ownership',()=>{
 const base=root+'/src/main/java/io/marketplace/services/chat/';
 const direct=fs.readdirSync(base+'feature/shared',{withFileTypes:true}).filter(e=>e.isFile()&&e.name.endsWith('.java')).map(e=>e.name).sort();
 assert.deepEqual(direct,['DraftProgress.java','ProcessedTurn.java','TaskDraft.java']);
 for(const name of ['BankInfo','FundingAccount','FundingAccountOption','Beneficiary','Recipient','MobileProvider'])assert.ok(fs.existsSync(base+'client/banking/response/'+name+'.java'),name);
 assert.ok(!fs.existsSync(base+'feature/transfer/support/BeneficiaryChoice.java'));
});
test('transfer and topup share the same five core feature roles',()=>{
 const roles=['AiFields','DraftState','DraftUpdater','Processor','ReplyComposer'];
 for(const [feature,prefix] of [['transfer','Transfer'],['topup','Topup']]){
   const dir=root+'/src/main/java/io/marketplace/services/chat/feature/'+feature;
   const actual=fs.readdirSync(dir,{withFileTypes:true}).filter(e=>e.isFile()&&e.name.endsWith('.java')).map(e=>e.name).sort();
   assert.deepEqual(actual,roles.map(role=>prefix+role+'.java').sort(),feature);
   if(feature==='transfer') assert.ok(fs.statSync(dir+'/support').isDirectory(),feature+' support');
 }
});
test('handwritten Java uses imports rather than inline application class paths',()=>{
 function javaFiles(dir){return fs.readdirSync(dir,{withFileTypes:true}).flatMap(e=>e.isDirectory()?javaFiles(dir+'/'+e.name):[dir+'/'+e.name]).filter(p=>p.endsWith('.java'));}
 for(const file of javaFiles(root+'/src/main/java/io')) {
   const body=fs.readFileSync(file,'utf8').replace(/^(?:package|import) [^;]+;\r?\n/gm,'').replace(/\/\*[\s\S]*?\*\/|\/\/[^\n]*|"(?:\\.|[^"\\])*"/g,'');
   assert.doesNotMatch(body,/io\.marketplace\.services\.chat\./,file);
 }
});
test('BE follows the SacomPay package layout and generated model configuration',()=>{
 const base=root+'/src/main/java/io/marketplace/services/chat/';
 for(const folder of ['api/delegate','common/exception','api/request','api/advice','service','orchestrator/handler','feature/transfer','feature/topup','client/ai','repository','entity','mapper','feature/shared','config','common','utils'])assert.ok(fs.statSync(base+folder).isDirectory(),folder);
 for(const folder of ['consumer','specification','feature/transfer/service','feature/transfer/model','feature/transfer/dto','feature/topup/service','feature/topup/model','feature/topup/dto'])assert.ok(!fs.existsSync(base+folder),folder);
 assert.ok(fs.existsSync(base+'ChatApplication.java'));
 assert.match(fs.readFileSync(root+'/pom.xml','utf8'),/<modelPackage>io.marketplace.services.chat.model.api<\/modelPackage>/);
});
test('historical Liquibase changesets keep their exact content and identity',()=>{
 const old=root+'/src/main/resources/db/liquibase/changelog/0001-initialize-schema.xml';
 assert.equal(crypto.createHash('sha256').update(fs.readFileSync(old,'utf8').replaceAll('\r\n','\n').slice(fs.readFileSync(old,'utf8').replaceAll('\r\n','\n').indexOf('    <changeSet '))).digest('hex'),'54db974bda62a618cec0a27053393c915bbd6424f565a6c45101b280edede458');
 assert.match(fs.readFileSync(old,'utf8'),/logicalFilePath="db\/changelog\/db.changelog-master.xml"/);
 assert.match(fs.readFileSync(root+'/src/main/resources/application.yml','utf8'),/db\/liquibase\/changelog\/liquibase-changelog.xml/);
});

test('banking fixture implementation stays on the test client side',()=>{
 const path=root+'/src/test/java/io/marketplace/services/chat/';
 assert.ok(fs.existsSync(path+'client/banking/mock/Fixtures.java'));
 assert.ok(!fs.existsSync(path+'service/mock'));
});

test('error handling is centralized and no handwritten controller package remains',()=>{
 const base=root+'/src/main/java/io/marketplace/services/chat/';
 assert.ok(!fs.existsSync(base+'controller'));
 for(const name of ['ErrorCode','ErrorResponses','ApiExceptionHandler'])assert.ok(fs.existsSync(base+'common/exception/'+name+'.java'),name);
 assert.ok(fs.existsSync(base+'api/request/ChatRequestConverter.java'));
 assert.ok(fs.existsSync(base+'api/request/InboundMessage.java'));
});
