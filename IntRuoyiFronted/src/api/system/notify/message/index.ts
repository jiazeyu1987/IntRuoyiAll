import request from '@/config/axios'
import qs from 'qs'

interface NotifyMessageRequestOptions {
  ignoreErrorMessage?: boolean
}

export interface NotifyMessageVO {
  id: number
  userId: number
  userType: number
  templateId: number | null
  sourceTemplateId?: number | null
  templateCode: string
  templateNickname: string
  templateContent: string
  templateType: number
  templateParams: Record<string, unknown> | null
  readStatus: boolean
  readTime: Date
  createTime: Date
}

// 查询站内信消息列表
export const getNotifyMessagePage = async (params: PageParam) => {
  return await request.get({ url: '/system/notify-message/page', params })
}

// 获得我的站内信分页
export const getMyNotifyMessagePage = async (params: PageParam) => {
  return await request.get({ url: '/system/notify-message/my-page', params })
}

// 批量标记已读
export const updateNotifyMessageRead = async (ids) => {
  return await request.put({
    url: '/system/notify-message/update-read?' + qs.stringify({ ids: ids }, { indices: false })
  })
}

// 标记所有站内信为已读
export const updateAllNotifyMessageRead = async () => {
  return await request.put({ url: '/system/notify-message/update-all-read' })
}

// 获取当前用户的最新站内信列表
export const getUnreadNotifyMessageList = async () => {
  return await request.get({ url: '/system/notify-message/get-unread-list' })
}

// 获得当前用户的未读站内信数量
export const getUnreadNotifyMessageCount = async (options: NotifyMessageRequestOptions = {}) => {
  return await request.get({ url: '/system/notify-message/get-unread-count', ...options })
}

// 按编号严格读取当前用户的站内信。
export const getMyNotifyMessage = (id: string): Promise<NotifyMessageVO> => request.get({ url: '/system/notify-message/my-get', params: { id } })

// 当前用户全部未读CE正式生效消息，独立于铃铛的最新10条列表。
export const getUnreadCeEffectiveMessages = (): Promise<NotifyMessageVO[]> =>
  request.get({ url: '/system/notify-message/get-unread-ce-effective-list' })
