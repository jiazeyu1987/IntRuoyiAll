import request from '@/config/axios'

export type VersionFile = { fileId: string; name?: string }
export type VersionFileKind = 'record' | 'inspection' | 'common'

export async function uploadVersionFile(kind: VersionFileKind, file: File) {
  const data = new FormData()
  data.append('kind', kind)
  data.append('file', file)
  const response = await request.upload<{ code: number; data: VersionFile; msg?: string }>({
    url: '/mes/version-file/upload',
    data
  })
  if (response.code !== 0 || !response.data?.fileId || !response.data.name)
    throw new Error(response.msg || '未取得上传文件信息')
  return response.data
}

export function saveVersionFile(blob: Blob, name: string) {
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = name
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 60000)
}
