// IDs are decimal strings so Java Long identities survive browser round trips exactly.
export interface FileCandidate {
  tenantId: string; controlledFileId: string; masterId: string; projectId: string
  projectName: string; folderName: string; projectFolderId?: string | null
  fileNumber: string; fileName: string; versionNo: string; status: string
  controlled: boolean; pendingEffect: boolean; executable: boolean; canPreview: boolean
  currentActiveControlledFileId?: string | null
  canEditFile?: boolean
  canDownloadOriginal?: boolean
  folderGrantOnly?: boolean
}
export interface SelectorContext { contextKey: string; tenantId: string; masterId?: string; relationProjectId?: string; selectionMode?: 'multiple' | 'single'; forbidSelfRelation?: boolean; allowEmptySelection?: boolean; lockedMasterIds?: string[]; requirePreview?: boolean }
export interface SelectorQuery { projectId?: string; folderId?: string; keyword: string; pageNo: number; pageSize: number }
export interface SelectorPage { list: FileCandidate[]; total: number }
interface RequestToken { generation: number; sequence: number; query: SelectorQuery }
export class FileSelectorState {
  context: SelectorContext
  selected: FileCandidate[] = []; rows: FileCandidate[] = []
  total = 0; loading = false; saving = false; error = ''
  private generation = 0; private sequence = 0
  get contextGeneration() { return this.generation }
  constructor(context: SelectorContext) { this.context = { ...context } }
  reset(context: SelectorContext, selected: FileCandidate[]) {
    this.generation++; this.sequence++; this.context = { ...context }
    this.rows = []; this.selected = []; this.total = 0; this.error = ''; this.loading = false; this.saving = false
    selected.forEach(row => {
      this.assertIdentity(row)
      if (!this.selected.some(item => item.masterId === row.masterId)) this.selected.push({ ...row })
    })
    if (this.context.selectionMode === 'single' && this.selected.length > 1) throw new Error('本次只能选择一个文件，请调整已选文件。')
  }
  private assertIdentity(row: FileCandidate) {
    this.assertRowIdentity(row)
    if (this.context.relationProjectId != null && row.projectId !== this.context.relationProjectId) throw new Error('所选文件不属于当前项目，请选择当前项目的文件。')
    if (row.masterId === this.context.masterId && this.context.forbidSelfRelation !== false) throw new Error('不能将当前文件关联到自身，请选择其他文件。')
  }
  private assertRowIdentity(row: FileCandidate) {
    const ids = [row.tenantId, row.masterId, row.controlledFileId, row.projectId]
    if (ids.some(id => typeof id !== 'string' || !/^[1-9]\d*$/.test(id))) throw new Error('文件关联信息不完整或无效，请刷新列表后重新选择。')
    if (row.tenantId !== this.context.tenantId) throw new Error('所选文件不属于当前租户，无法关联，请重新选择。')
    if (row.pendingEffect && row.executable) throw new Error('文件版本状态不一致，请刷新列表后重新选择。')
  }
  select(row: FileCandidate) {
    if (this.saving) throw new Error('正在保存文件选择，请等待保存完成后再操作。')
    this.assertIdentity(row)
    this.assertSelectable(row)
    if (this.isLocked(row.masterId)) throw new Error('该文件已有关联，不能重复选择或移除。')
    if (this.context.selectionMode === 'single') { this.selected = [{ ...row }]; return }
    if (!this.selected.some(item => item.masterId === row.masterId)) this.selected.push({ ...row })
  }
  remove(masterId: string) {
    if (this.saving) throw new Error('正在保存文件选择，请等待保存完成后再操作。')
    if (this.isLocked(masterId)) throw new Error('该文件已有关联，不能重复选择或移除。')
    this.selected = this.selected.filter(row => row.masterId !== masterId)
  }
  isLocked(masterId: string) { return this.context.lockedMasterIds?.includes(masterId) === true }
  clear() {
    if (this.saving) throw new Error('正在保存文件选择，请等待保存完成后再操作。')
    this.selected = this.selected.filter(row => this.isLocked(row.masterId))
  }
  private assertSelectable(row: FileCandidate) {
    if (this.context.requirePreview && !row.canPreview) throw new Error('当前账号无权预览该文件内容，请联系管理员确认权限。')
    if (!row.controlled || row.status !== 'ACTIVE' || row.pendingEffect || !row.executable)
      throw new Error('请选择已生效且可以执行的受控文件。')
  }
  begin(query: SelectorQuery): RequestToken {
    this.rows = []; this.total = 0; this.error = ''; this.loading = true
    return { generation: this.generation, sequence: ++this.sequence, query: { ...query } }
  }
  private matches(token: RequestToken) { return token.generation === this.generation && token.sequence === this.sequence }
  resolve(token: RequestToken, page: SelectorPage) {
    if (!this.matches(token)) return
    if (!Number.isSafeInteger(page.total) || page.total < 0 || !Array.isArray(page.list)) throw new Error('文件列表信息不完整或无效，请刷新后重试。')
    page.list.forEach(row => this.assertRowIdentity(row))
    if (new Set(page.list.map(row => row.masterId)).size !== page.list.length) throw new Error('文件列表存在重复记录，请刷新后重试。')
    this.rows = page.list.map(row => ({ ...row })); this.total = page.total; this.loading = false
    return true
  }
  reject(token: RequestToken, error: unknown) {
    if (!this.matches(token)) return
    this.loading = false; this.rows = []; this.total = 0; this.error = error instanceof Error ? error.message : String(error)
  }
  label(row: FileCandidate) {
    if (row.status === 'OBSOLETE') return '源文件已作废'
    if (!row.controlled) return '无可用受控版本'
    return row.pendingEffect ? '待生效' : '受控版本'
  }
  assertPreview(row: FileCandidate) {
    this.assertIdentity(row)
    if (!row.canPreview) throw new Error('当前账号无权预览该文件内容，请联系管理员确认权限。')
  }
  async save(persist: (rows: FileCandidate[]) => Promise<unknown>, confirmed: boolean) {
    if (!confirmed || this.saving) return false
    const generation = this.generation; this.saving = true; this.error = ''
    try {
      if (this.context.allowEmptySelection === false && this.selected.length === 0) throw new Error('请先选择文件')
      if (this.context.selectionMode === 'single' && this.selected.length !== 1) throw new Error('请选择一个文件')
      this.selected.forEach(row => { this.assertIdentity(row); this.assertSelectable(row); if (this.isLocked(row.masterId)) throw new Error('该文件已有关联，不能重复选择或移除。') })
      await persist(this.selected.map(row => ({ ...row })))
      return generation === this.generation
    } catch (error) {
      if (generation === this.generation) this.error = error instanceof Error ? error.message : String(error)
      return false
    } finally { if (generation === this.generation) this.saving = false }
  }
}
