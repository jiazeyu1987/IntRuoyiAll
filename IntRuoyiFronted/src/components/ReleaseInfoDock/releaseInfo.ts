export interface ReleaseInfo {
  sourceRepos?: { name: string; pathRole: string; commit: string; branch: string; dirty: boolean; dirtySummaryHash: string | null }[]
  releaseTag: string
  changeSet?: { gitChanges?: string[] }
}

/** A successful HTML response is not release metadata (for example an SPA index page). */
export const readReleaseInfo = async (response: Response): Promise<ReleaseInfo> => {
  if (!response.ok) {
    console.error('Release metadata request failed', { status: response.status, url: response.url })
    throw new Error('版本信息请求未成功，请刷新页面；仍无法读取时请联系管理员检查发布服务。')
  }
  const contentType = response.headers.get('content-type') || ''
  if (!/^application\/json(?:\s*;|$)/i.test(contentType)) {
    console.error('Unexpected release metadata content type', { contentType, url: response.url })
    throw new Error('服务返回的内容不是版本信息，请联系管理员检查发布内容和访问配置。')
  }
  let value: unknown
  try {
    value = await response.json()
  } catch (error) {
    console.error('Release metadata parsing failed', error)
    throw new Error('版本信息内容格式错误，请联系管理员检查发布包。')
  }
  if (!value || typeof value !== 'object' || Array.isArray(value) ||
      !('releaseTag' in value) || typeof value.releaseTag !== 'string' || !value.releaseTag.trim()) {
    console.error('Release metadata has no valid releaseTag', value)
    throw new Error('版本信息缺少有效的发布版本，无法确认当前运行版本，请联系管理员。')
  }
  if ('sourceRepos' in value && value.sourceRepos !== undefined) {
    if (!Array.isArray(value.sourceRepos) || value.sourceRepos.some(repo =>
      !repo || typeof repo !== 'object' || Array.isArray(repo) ||
      ['name', 'pathRole', 'commit', 'branch'].some(key => typeof repo[key] !== 'string') ||
      (repo.dirtySummaryHash !== null && typeof repo.dirtySummaryHash !== 'string') ||
      typeof repo.dirty !== 'boolean'
    )) {
      throw new Error('版本信息中的源码仓库格式错误，请联系管理员检查发布包。')
    }
  }
  if ('changeSet' in value && value.changeSet !== undefined) {
    const changes = value.changeSet
    if (!changes || typeof changes !== 'object' || Array.isArray(changes) ||
        ('gitChanges' in changes && changes.gitChanges !== undefined &&
          (!Array.isArray(changes.gitChanges) || changes.gitChanges.some(item => typeof item !== 'string')))) {
      console.error('Release metadata changeSet is invalid', changes)
      throw new Error('版本变化说明格式错误，无法展示，请联系管理员检查发布内容。')
    }
  }
  return value as ReleaseInfo
}
