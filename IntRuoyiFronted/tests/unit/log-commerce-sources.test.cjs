const {test}=require('node:test'); const assert=require('node:assert/strict'); const fs=require('node:fs');
test('CRM uses full-list pagination; payment preserves server pagination',()=>{
const s=fs.readFileSync('src/views/system/operatelog/sources/commerce.ts','utf8');
assert.match(s,/list\('\/crm\/operate-log\/page', 'list'\)/);
assert.match(s,/page\('\/pay\/notify\/page'\)/);
assert.match(s,/list\('\/trade\/order\/get-detail', 'logs'\)/);
assert.match(s,/list\('\/trade\/after-sale\/get-detail', 'logs'\)/);
assert.match(s,/\.\.\.params, bizType/);
assert.equal((s.match(/'CRM/g)||[]).length,0);
});
