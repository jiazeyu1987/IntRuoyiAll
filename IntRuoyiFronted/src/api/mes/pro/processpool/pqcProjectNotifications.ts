import request from '@/config/axios'
import { requireExactJavaLong } from '@/utils/exactJavaLong'

interface Settings {
  inspectors: { userId: string | number; username: string; nickname?: string }[]
  projects: {
    projectId: string | number
    projectCode: string
    projectName: string
    userIds: (string | number)[]
  }[]
}

export interface ProjectRecipients {
  projectId: string
  projectCode: string
  projectName: string
  userIds: string[]
}

const url = '/mes/pro/process-pool/team-leader/pqc-project-notifications'

export const getPqcProjectNotifications = async () => {
  const data = await request.get<Settings>({ url })
  return {
    inspectors: data.inspectors.map(({ userId, username, nickname }) => ({
      userId: requireExactJavaLong(userId, '检验员编号'),
      label: nickname ? `${nickname}（${username}）` : username
    })),
    projects: data.projects.map(
      (p): ProjectRecipients => ({
        projectId: requireExactJavaLong(p.projectId, '项目编号'),
        projectCode: p.projectCode,
        projectName: p.projectName,
        userIds: p.userIds.map((id) => requireExactJavaLong(id, '检验员编号'))
      })
    )
  }
}

export const savePqcProjectNotifications = (projectId: string, userIds: string[]) =>
  request.put<boolean>({ url, data: { projectId, userIds } })
