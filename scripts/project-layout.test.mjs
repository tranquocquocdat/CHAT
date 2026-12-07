import {test} from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import crypto from 'node:crypto';
const root='sacompay-chat-service';
test('shared workflow models and business-specific models have clear ownership',()=>{
 const base=root+'/src/main/java/io/marketplace/services/chat/';
 const direct=fs.readdirSync(base+'model',{withFileTypes:true}).filter(e=>e.isFile()&&e.name.endsWith('.java')).map(e=>e.name).sort();
 assert.deepEqual(direct,['DraftProgress.java','ProcessedTurn.java','TaskDraft.java']);
 for(const name of ['BankInfo','FundingAccount','FundingAccountOption','Beneficiary','Recipient','MobileProvider'])assert.ok(fs.existsSync(base+'model/banking/'+name+'.java'),name);
 assert.ok(fs.existsSync(base+'feature/transfer/support/BeneficiaryChoice.java'));
});
test('transfer and topup share the same six core feature roles',()=>{
 const roles=['AiFields','DraftState','DraftUpdater','Form','Processor','ReplyComposer'];
 for(const [feature,prefix] of [['transfer','Transfer'],['topup','Topup']]){
   const dir=root+'/src/main/java/io/marketplace/services/chat/feature/'+feature;
   const actual=fs.readdirSync(dir,{withFileTypes:true}).filter(e=>e.isFile()&&e.name.endsWith('.java')).map(e=>e.name).sort();
   assert.deepEqual(actual,roles.map(role=>prefix+role+'.java').sort(),feature);
   assert.ok(fs.statSync(dir+'/support').isDirectory(),feature+' support');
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
 for(const folder of ['api/delegate','controller','service','orchestrator/handler','feature/transfer','feature/topup','client/ai','repository','entity','mapper','model','config','common','utils'])assert.ok(fs.statSync(base+folder).isDirectory(),folder);
 for(const folder of ['consumer','specification','feature/transfer/service','feature/transfer/model','feature/transfer/dto','feature/topup/service','feature/topup/model','feature/topup/dto'])assert.ok(!fs.existsSync(base+folder),folder);
 assert.ok(fs.existsSync(base+'ChatApplication.java'));
 assert.match(fs.readFileSync(root+'/pom.xml','utf8'),/<modelPackage>io.marketplace.services.chat.model.api<\/modelPackage>/);
});
test('historical Liquibase changesets keep their exact content and identity',()=>{
 const old=root+'/src/main/resources/db/liquibase/changelog/0001-initialize-schema.xml';
 assert.equal(crypto.createHash('sha256').update(fs.readFileSync(old)).digest('hex'),'ff5b4b3d397047275d6950712987f998d7cef9d66d711918ed13e6c0a6b1d5e6');
 assert.match(fs.readFileSync(old,'utf8'),/logicalFilePath="db\/changelog\/db.changelog-master.xml"/);
 assert.match(fs.readFileSync(root+'/src/main/resources/application.yml','utf8'),/db\/liquibase\/changelog\/liquibase-changelog.xml/);
});
