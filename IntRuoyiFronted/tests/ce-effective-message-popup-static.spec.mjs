import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
const repositoryRoot = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const read = relativePath => readFileSync(resolve(repositoryRoot, relativePath), 'utf8')
const source = read('IntRuoyiFronted/src/layout/components/Message/src/Message.vue')
const filter = source.slice(source.indexOf('const arrived ='), source.indexOf('if (arrived.length)'))
assert.match(filter, /templateCode === 'DCC_REGISTRATION_CERTIFICATE_BUSINESS_EVENT'/)
assert.match(filter, /certificateTypeName === 'CE证书'/)
assert.match(filter, /\['NEW_CERTIFICATE_FORMALIZED', 'RENEWAL_CANDIDATE_ACTIVATED', 'CHANGE_APPROVAL_RECORDED'\]\.includes/)
assert.doesNotMatch(filter, /RENEWAL_CANDIDATE_UPLOADED|SUPPORTING_FILE_CONFIRMED/)
assert.match(filter, /!notifiedIds.has\(item.id\)/)
assert.match(source, /if \(polling \|\| acknowledging.value \|\| !userStore.getIsSetUser\) return/)
assert.match(source, /clearInterval\(pollTimer\)/)
console.log('CE effective popup static checks PASS')

assert.match(source, /effectiveMessages.value.push/)
assert.match(source, /!pendingIds.has\(item.id\)/)
assert.match(source, /@closed="effectiveMessages = \[\]"/)
assert.match(source, /white-space: pre-wrap/)
assert.match(source, /-webkit-line-clamp: unset/)

assert.match(source, /NotifyMessageApi.getUnreadCeEffectiveMessages\(\)/)
const backend = 'IntRuoyiBackend/yudao-module-system/src/main/java/cn/iocoder/yudao/module/system/'
const mapper = read(backend + 'dal/mysql/notify/NotifyMessageMapper.java')
const query = mapper.slice(mapper.indexOf('default List<NotifyMessageDO> selectUnreadCeEffectiveMessages'), mapper.indexOf('default Long selectUnreadCount'))
for (const field of ['tenant_id', 'user_id', 'user_type', 'read_status', 'template_code']) assert.ok(query.includes('.eq("' + field + '"'))
for (const value of ['CE证书', 'NEW_CERTIFICATE_FORMALIZED', 'RENEWAL_CANDIDATE_ACTIVATED', 'CHANGE_APPROVAL_RECORDED']) assert.ok(query.includes(value))
assert.doesNotMatch(query, /limitN|RENEWAL_CANDIDATE_UPLOADED/)
assert.match(query, /orderByDesc\("id"\)/)
const service = read(backend + 'service/notify/NotifyMessageServiceImpl.java')
assert.match(service, /selectUnreadCeEffectiveMessages\(\s*TenantContextHolder.getRequiredTenantId\(\), userId, userType\)/)
const controller = read(backend + 'controller/admin/notify/NotifyMessageController.java')
assert.match(controller, /getUnreadCeEffectiveMessages\(\s*getLoginUserId\(\), UserTypeEnum.ADMIN.getValue\(\)/)
console.log('Dedicated CE query scope and no-truncation checks PASS')
