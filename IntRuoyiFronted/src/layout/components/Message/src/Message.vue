<script lang="ts" setup>
import { formatDate } from '@/utils/formatTime'
import * as NotifyMessageApi from '@/api/system/notify/message'
import { describeNotifyMessage } from '@/utils/businessMessagePresentation'
import { useUserStoreWithOut } from '@/store/modules/user'
import { propTypes } from '@/utils/propTypes'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import type { UserTableColumnState } from '@/hooks/web/useUserTableColumns'
import {
  getRegistrationNavigationError,
  getNotifyMessageTarget,
  hasNotifyMessageTarget,
  navigateToNotifyMessageTarget
} from '@/utils/notifyMessageNavigation'

defineOptions({ name: 'Message' })

defineProps({
  color: propTypes.string.def('')
})

const router = useRouter()
const { push } = router
const userStore = useUserStoreWithOut()
const activeName = ref('notice')
const popupVisible = ref(false)
const acknowledging = ref(false)
const effectiveMessages = ref<NotifyMessageApi.NotifyMessageVO[]>([])
const effectivePage = ref(1)
const effectivePageSize = ref(10)
const effectiveColumns: UserTableColumnState[] = [
  { key: 'createTime', label: '生效时间', visible: true, width: 180 },
  { key: 'headline', label: '提醒内容', visible: true, minWidth: 300 },
  { key: 'body', label: '证书信息', visible: true, minWidth: 300 }
]
const notifiedIds = new Set<number>()
let polling = false
let pollTimer: ReturnType<typeof setInterval> | undefined

const unreadCount = ref(0) // 未读消息数量
const list = ref<NotifyMessageApi.NotifyMessageVO[]>([]) // 消息列表

const normalizeMessageText = (value: unknown) => String(value ?? '').replace(/\s+/g, ' ').trim()

const escapeRegExp = (value: string) => value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')

const stripEntryInfo = (content: unknown) =>
  normalizeMessageText(content)
    .replace(
      /(?:^|[\s，,。；;])入口(?:信息)?\s*[:：]\s*(?:https?:\/\/\S+|\/\S+|[^\s，,。；;]+)/g,
      ' '
    )
    .replace(/\s+/g, ' ')
    .trim()

const removeSourcePrefix = (content: string, source: string) => {
  if (!source) {
    return content
  }
  return content.replace(new RegExp(`^${escapeRegExp(source)}\\s*[:：]\\s*`), '').trim()
}

const splitMessageContent = (content: string) => {
  const colonMatch = content.match(/^([^：:。；;]{2,32})\s*[：:]\s*(.+)$/)
  if (colonMatch) {
    return {
      headline: colonMatch[1].trim(),
      body: colonMatch[2].trim()
    }
  }
  if (content.length > 42) {
    return {
      headline: content.slice(0, 42).trim(),
      body: content.slice(42).trim()
    }
  }
  return {
    headline: content,
    body: ''
  }
}

const getMessageDisplay = (item: NotifyMessageApi.NotifyMessageVO) => {
  const source = normalizeMessageText(item.templateNickname) || '站内信'
  const description = describeNotifyMessage(item)
  if (description.title) {
    return {
      source,
      headline: description.title,
      body: [description.body, ...description.fields.map(field => `${field.label}：${field.value}`)].join('\n')
    }
  }
  const content = removeSourcePrefix(stripEntryInfo(item.templateContent), source)
  const { headline, body } = splitMessageContent(content)

  return {
    source,
    headline: headline || '站内信提醒',
    body
  }
}

const handleMessageCardClick = async (item: NotifyMessageApi.NotifyMessageVO) => {
  const target = getNotifyMessageTarget(item)
  if (!target || target.type === 'invalidRegistration') {
    return
  }
  if (!item.readStatus) {
    await NotifyMessageApi.updateNotifyMessageRead(item.id)
    unreadCount.value = Math.max(0, unreadCount.value - 1)
  }
  await navigateToNotifyMessageTarget(router, target)
}

// 获得消息列表
const getList = async () => {
  list.value = await NotifyMessageApi.getUnreadNotifyMessageList()
  unreadCount.value = list.value.length
}

const acknowledgeEffectiveMessages = async () => {
  if (acknowledging.value || !effectiveMessages.value.length) return
  const ids = effectiveMessages.value.map((item) => item.id)
  acknowledging.value = true
  try {
    await NotifyMessageApi.updateNotifyMessageRead(ids)
    const acknowledgedIds = new Set(ids)
    list.value = list.value.filter((item) => !acknowledgedIds.has(item.id))
    unreadCount.value = Math.max(0, unreadCount.value - ids.length)
    popupVisible.value = false
  } finally {
    acknowledging.value = false
  }
}

// 生效提醒严格使用后端事件类型，不通过标题或候选上传推断。
const pollMessages = async () => {
  if (polling || acknowledging.value || !userStore.getIsSetUser) return
  polling = true
  try {
    const [count, messages] = await Promise.all([
      NotifyMessageApi.getUnreadNotifyMessageCount(),
      NotifyMessageApi.getUnreadCeEffectiveMessages()
    ])
    if (acknowledging.value) return
    unreadCount.value = count
    const arrived = messages.filter((item: NotifyMessageApi.NotifyMessageVO) =>
      item.templateCode === 'DCC_REGISTRATION_CERTIFICATE_BUSINESS_EVENT' &&
      item.templateParams?.certificateTypeName === 'CE证书' &&
      ['NEW_CERTIFICATE_FORMALIZED', 'RENEWAL_CANDIDATE_ACTIVATED', 'CHANGE_APPROVAL_RECORDED'].includes(String(item.templateParams?.eventType)) &&
      !notifiedIds.has(item.id)
    )
    if (arrived.length) {
      arrived.forEach((item: NotifyMessageApi.NotifyMessageVO) => notifiedIds.add(item.id))
      const pendingIds = new Set(effectiveMessages.value.map((item) => item.id))
      effectiveMessages.value.push(...arrived.filter((item: NotifyMessageApi.NotifyMessageVO) => !pendingIds.has(item.id)))
      popupVisible.value = true
    }
  } finally {
    polling = false
  }
}

// 跳转我的站内信
const goMyList = () => {
  push({
    name: 'Profile',
    query: {
      tab: 'notifyMessage'
    }
  })
}

// ========== 初始化 =========
onMounted(() => {
  void pollMessages()
  pollTimer = setInterval(() => { void pollMessages() }, 1000 * 60 * 2)
})
onBeforeUnmount(() => {
  if (pollTimer) clearInterval(pollTimer)
})
</script>
<template>
  <div class="message">
    <ElDialog
      v-model="popupVisible"
      title="证书生效提醒"
      width="900px"
      append-to-body
      :show-close="!acknowledging"
      :close-on-click-modal="!acknowledging"
      :close-on-press-escape="!acknowledging"
      @close="effectivePage = 1"
      @closed="effectiveMessages = []"
    >
      <UnifiedListTemplate
        table-key="dcc.registration-certificate-effective-reminder"
        :columns="effectiveColumns"
        :rows="effectiveMessages.map(item => ({ ...item, ...getMessageDisplay(item) }))"
        :total="effectiveMessages.length"
        v-model:page="effectivePage"
        v-model:limit="effectivePageSize"
        :show-column-settings="false"
        pagination-layout="total, sizes, prev, pager, next"
      >
        <template #table="{ resolveRows }">
          <el-table :data="resolveRows(effectiveMessages.map(item => ({ ...item, ...getMessageDisplay(item) })))" border stripe>
            <el-table-column label="生效时间" prop="createTime" width="180">
              <template #default="scope">{{ formatDate(scope.row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="提醒内容" prop="headline" min-width="300" />
            <el-table-column label="证书信息" prop="body" min-width="300">
              <template #default="scope"><span class="effective-message-info">{{ scope.row.body }}</span></template>
            </el-table-column>
            <el-table-column label="操作" width="90" fixed="right">
              <template #default="scope">
                <el-button link type="primary" :disabled="acknowledging" @click="handleMessageCardClick(scope.row); popupVisible = false">查看</el-button>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </UnifiedListTemplate>
      <template #footer>
        <el-button type="primary" :loading="acknowledging" :disabled="!effectiveMessages.length" @click="acknowledgeEffectiveMessages">
          我已知晓
        </el-button>
      </template>
    </ElDialog>
    <ElPopover :width="420" placement="bottom" trigger="click">
      <template #reference>
        <ElBadge :is-dot="unreadCount > 0" class="item">
          <Icon :size="18" class="cursor-pointer" icon="ep:bell" :color="color" @click="getList" />
        </ElBadge>
      </template>
      <ElTabs v-model="activeName">
        <ElTabPane label="我的站内信" name="notice">
          <el-scrollbar class="message-list">
            <template v-for="item in list" :key="item.id">
              <div
                class="message-card"
                :class="{ 'message-card--clickable': hasNotifyMessageTarget(item) }"
                :role="hasNotifyMessageTarget(item) ? 'button' : undefined"
                :tabindex="hasNotifyMessageTarget(item) ? 0 : undefined"
                @click="handleMessageCardClick(item)"
                @keydown.enter="handleMessageCardClick(item)"
                @keydown.space.prevent="handleMessageCardClick(item)"
              >
                <div class="message-card__icon">
                  <Icon :size="18" icon="ep:message" />
                </div>
                <div class="message-card__content">
                  <div v-if="getRegistrationNavigationError(item)" role="alert">{{ getRegistrationNavigationError(item) }}</div>
                  <div class="message-card__meta">
                    <span class="message-card__source">{{ getMessageDisplay(item).source }}</span>
                    <span class="message-card__date">{{ formatDate(item.createTime) }}</span>
                  </div>
                  <div class="message-card__headline" :title="getMessageDisplay(item).headline">
                    {{ getMessageDisplay(item).headline }}
                  </div>
                  <div
                    v-if="getMessageDisplay(item).body"
                    class="message-card__body"
                    :title="getMessageDisplay(item).body"
                  >
                    {{ getMessageDisplay(item).body }}
                  </div>
                </div>
              </div>
            </template>
          </el-scrollbar>
        </ElTabPane>
      </ElTabs>
      <!-- 更多 -->
      <div style="margin-top: 10px; text-align: right">
        <XButton preIcon="ep:view" title="查看全部" type="primary" @click="goMyList" />
      </div>
    </ElPopover>
  </div>
</template>
<style lang="scss" scoped>
.message-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  height: 260px;
  line-height: 45px;
}

.message-list {
  height: 400px;

  :deep(.el-scrollbar__view) {
    display: flex;
    flex-direction: column;
    gap: 10px;
    padding: 4px 4px 2px;
  }
}

.message-card {
  display: flex;
  gap: 10px;
  padding: 12px;
  background: #fff;
  border: 1px solid #e5ebf3;
  border-radius: 8px;

  &:hover {
    background: #fafcff;
    border-color: #dbe3ef;
  }
}

.message-card--clickable {
  cursor: pointer;

  &:focus-visible {
    outline: 2px solid #1677ff;
    outline-offset: 2px;
  }

  .message-card__headline {
    color: #1677ff;
  }
}

.message-card__icon {
  display: flex;
  flex: 0 0 30px;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  margin-top: 2px;
  color: #1677ff;
  background: #eef5ff;
  border-radius: 6px;
}

.message-card__content {
  min-width: 0;
  flex: 1;
}

.message-card__meta {
  display: flex;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.message-card__source {
  min-width: 0;
  padding: 2px 7px;
  overflow: hidden;
  font-size: 12px;
  font-weight: 600;
  line-height: 18px;
  color: #1677ff;
  text-overflow: ellipsis;
  white-space: nowrap;
  background: #eef5ff;
  border-radius: 5px;
}

.message-card__date {
  flex: 0 0 auto;
  font-size: 12px;
  color: #8a95a6;
}

.message-card__headline {
  margin-bottom: 5px;
  overflow: hidden;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
  color: #172033;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.message-card__body {
  display: -webkit-box;
  overflow: hidden;
  font-size: 13px;
  line-height: 20px;
  color: #4b5563;
  text-overflow: ellipsis;
  overflow-wrap: anywhere;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}
</style>

<style lang="scss" scoped>
.effective-message-card {
  .message-card__headline {
    overflow: visible;
    text-overflow: clip;
    white-space: normal;
    overflow-wrap: anywhere;
  }
  .message-card__body {
    display: block;
    overflow: visible;
    white-space: pre-wrap;
    -webkit-line-clamp: unset;
  }
}
.effective-message-info {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
