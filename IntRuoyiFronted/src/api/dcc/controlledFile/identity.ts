import request from '@/config/axios'

export interface ControlledFileIdentityUpdate {
  fileName: string
  fileNumber: string
  versionNo: string
  expectedFileName: string
  expectedFileNumber: string
  expectedVersionNo: string
}

export const updateControlledFileIdentity = async (
  id: string,
  data: ControlledFileIdentityUpdate
): Promise<void> => {
  const saved = await request.put<boolean>({
    url: `/dcc/controlled-files/${id}/identity`,
    data,
    ignoreErrorMessage: true
  })
  if (saved !== true) throw new Error('文件信息未保存成功，请刷新后核对')
}
