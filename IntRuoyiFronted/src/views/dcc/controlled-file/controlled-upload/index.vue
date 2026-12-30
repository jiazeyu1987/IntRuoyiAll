<template>
  <ContentWrap class="controlled-upload-page">
    <el-alert v-if="error" class="mb-16px" type="error" :closable="false" :title="error" />
    <el-result v-if="result" icon="success" :title="offline ? '线下升版提交成功' : '已受控文件上传成功'">
      <template #sub-title>
        <el-descriptions :column="1" border>
          <el-descriptions-item label="文件名称">{{ result.fileName }}</el-descriptions-item>
          <el-descriptions-item label="文件编号 / 版本">{{ fileNumber }} / {{ result.versionNo }}</el-descriptions-item>
          <el-descriptions-item label="登记受控时间">{{ formatDateTimeValue(result.controlledTime) }}</el-descriptions-item>
          <el-descriptions-item label="本次上传人">{{ result.importedBy }}</el-descriptions-item>
          <el-descriptions-item label="本次上传时间">{{ formatDateTimeValue(result.importedTime) }}</el-descriptions-item>
          <el-descriptions-item label="上传来源">{{ offline ? '线下升版提交' : '已受控文件上传' }}</el-descriptions-item>
        </el-descriptions>
      </template>
      <template #extra>
        <el-button type="primary" @click="openResult">查看文件</el-button>
        <el-button @click="reset">继续上传</el-button>
      </template>
    </el-result>
    <el-form v-else v-loading="loading" class="controlled-upload-form" label-width="96px" :disabled="submitting" @submit.prevent="submit">
      <div class="controlled-upload-layout">
        <div class="controlled-upload-fields">
          <section class="upload-card">
            <el-form-item label="上传方式">
              <el-radio-group v-model="offline" @change="switchMode">
                <el-radio-button :value="false">新增受控文件</el-radio-button>
                <el-radio-button :value="true">线下升版提交</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </section>
          <section class="upload-card">
            <h2 class="upload-card-title">{{ offline ? (source ? '原受控文件' : '查找原受控文件') : '存放位置' }}</h2>
            <template v-if="!source">
              <el-radio-group v-if="offline" v-model="lookupMode" class="mb-16px" aria-label="原受控文件查找方式">
                <el-radio-button value="folder">按目录查找</el-radio-button>
                <el-radio-button value="keyword">按编号或名称搜索</el-radio-button>
              </el-radio-group>
              <div v-show="!offline || lookupMode === 'folder'">
                <el-form-item label="目标范围" :required="!offline">
                  <el-radio-group v-model="libraryScope" @change="loadScope">
                    <el-radio-button value="PROJECT">项目</el-radio-button>
                    <el-radio-button value="QMS">QMS 文件</el-radio-button>
                    <el-radio-button value="GENERAL">通用文件</el-radio-button>
                  </el-radio-group>
                </el-form-item>
                <el-form-item v-if="libraryScope === 'PROJECT'" label="目标项目" :required="!offline">
                  <el-select v-model="projectId" filterable clearable class="!w-full" placeholder="选择有编辑授权的项目" @change="loadProject">
                    <el-option v-for="item in projects" :key="item.id" :value="String(item.id)" :label="`${item.projectName} / ${item.projectCode}`" />
                  </el-select>
                </el-form-item>
                <RevisionSearch
                  v-if="offline && projectId" :key="projectId" :project="projectId" :folders="revisionTree"
                  @choose="chooseSource" />
              </div>
              <div v-if="offline" v-show="lookupMode === 'keyword'">
                <RevisionSearch :active-project="projectId" :folders="revisionTree" @select="chooseMatch" />
              </div>
            </template>
            <div v-else class="source-summary">
              <div class="main-file-row">
                <strong class="file-name">{{ source.fileName }}</strong>
                <el-tag type="success" size="small">有效</el-tag>
                <el-button link type="primary" @click="reset">重新选择</el-button>
              </div>
              <div>{{ source.fileNumber }} · {{ source.versionNo }} · {{ sourceType?.label }}</div>
              <div>{{ sourceLocation }}</div>
            </div>
            <el-form-item v-if="!offline" :label="libraryScope === 'PROJECT' ? '项目目录' : libraryScope === 'QMS' ? 'QMS 目录' : '通用目录'" required>
              <el-tree-select
                v-if="libraryScope === 'QMS'" v-model="folderId" :data="qmsFolderOptions" :props="{ label: 'path', children: 'children', disabled: 'disabled' }"
                node-key="value" check-strictly :default-expanded-keys="expandedRoots" :render-after-expand="false" filterable clearable class="!w-full"
                :disabled="loading || !projectId" placeholder="选择 QMS 文件目录">
                <template #default="{ data }"><span :title="data.disabled ? `${data.path}（不可上传）` : data.path">{{ data.name }}{{ data.disabled ? '（不可上传）' : '' }}</span></template>
              </el-tree-select>
              <el-select v-else v-model="folderId" filterable clearable class="!w-full" :disabled="!optionsReady" :placeholder="libraryScope === 'PROJECT' ? '选择项目目录' : '选择通用文件目录'">
                <el-option v-for="item in folderOptions" :key="item.id" :value="String(item.id)" :label="item.path" />
              </el-select>
            </el-form-item>
          </section>
          <section v-if="!offline || source" class="upload-card">
            <h2 class="upload-card-title">{{ offline ? '上传新版文件' : '上传文件' }}</h2>
            <el-form-item :label="offline ? (file ? '新版正文' : '') : '受控文件'" :label-width="offline && !file ? '0px' : '96px'" required>
              <div class="main-file-row">
                <template v-if="file">
                  <Icon class="file-icon" icon="ep:document" :size="24" />
                  <span class="file-name">{{ file.name }}</span>
                </template>
                <el-upload ref="mainUpload" :drag="offline && !file" :class="{ 'drop-area': offline && !file }" :auto-upload="false" :limit="1" :show-file-list="false" :file-list="files" :on-change="selectFile" :on-remove="removeFile" :on-exceed="replaceFile">
                  <span v-if="offline && !file" class="drop-label"><Icon icon="ep:upload-filled" :size="24" /> 点击或拖拽上传新版受控文件</span>
                  <el-button v-else :text="!!file" :type="file ? 'primary' : 'default'">{{ file ? '更换' : '选择文件' }}</el-button>
                </el-upload>
                <el-button v-if="file" text type="danger" @click="removeMainFile">移除</el-button>
              </div>
            </el-form-item>
            <template v-if="offline && source && file">
              <div class="versions">
                <div><strong>{{ source.versionNo }}</strong>原版 · 提交后作废</div>
                <Icon icon="ep:right" :size="24" />
                <div><strong>{{ versionNo || '待填写' }}</strong>新版 · 提交后生效</div>
              </div>
              <el-alert v-for="issue in issues" :key="issue" :title="issue" type="warning" :closable="false" show-icon />
              <div class="attachment-header mb-12px">
                <span v-if="!issues.length" class="matched">✓ 编号、名称和类型一致</span>
                <el-button link type="primary" @click="editing = !editing">{{ editing ? '收起登记信息' : '查看及修改登记信息' }}</el-button>
              </div>
            </template>
            <div v-if="!offline || file">
              <div class="attachment-section">
                <div class="attachment-header">
                  <span>附件（{{ attachmentFiles.length }}）<span class="optional-hint">选填</span></span>
                  <el-upload :auto-upload="false" multiple :show-file-list="false" :file-list="attachmentFiles" :on-change="selectAttachment" :on-remove="removeAttachment">
                    <el-button plain type="primary" size="small">添加附件</el-button>
                  </el-upload>
                </div>
                <ul v-if="attachmentFiles.length" class="attachment-list">
                  <li v-for="attachment in attachmentFiles" :key="attachment.uid" class="attachment-row">
                    <Icon class="file-icon" icon="ep:document" :size="20" />
                    <span class="file-name">{{ attachment.name }}</span>
                    <el-button text type="danger" @click="removeAttachment(attachment)">移除</el-button>
                  </li>
                </ul>
              </div>
            </div>
          </section>
          <section v-if="!offline || (file && editing)" class="upload-card">
            <h2 class="upload-card-title">文件登记信息</h2>
            <el-form-item label="文件类型" required>
              <el-select v-model="categoryId" filterable clearable class="!w-full" :disabled="!optionsReady" placeholder="选择文件类型（仅浏览的类型不可选）">
                <el-option v-for="item in options?.fileTypes || []" :key="item.categoryId" :value="String(item.categoryId)" :label="item.label" :title="item.uploadBlocker || undefined" :disabled="Boolean(item.uploadBlocker)" />
              </el-select>
            </el-form-item>
            <el-form-item v-if="offline" label="文件名称" required>
              <el-input v-model="fileName" maxlength="256" show-word-limit />
            </el-form-item>
            <el-form-item label="文件编号" required><el-input v-model="fileNumber" maxlength="128" show-word-limit @blur="normalizeManualFields" /></el-form-item>
            <el-form-item label="版本" required>
              <el-input v-model="versionNo" maxlength="64" @blur="normalizeManualFields" placeholder="如 A/0、AA/0" />
              <div class="version-hint">{{ offline ? '请核对从文件名识别的信息，缺失项请手动填写。' : '手动填写编号和版本，' }}字母统一为大写，斜杠统一为 /。</div>
            </el-form-item>
          </section>
          <section v-if="offline && file" class="upload-card">
            <h2 class="upload-card-title">已审批的文件变更单</h2>
            <el-radio-group v-model="included" @change="clearEvidence">
              <el-radio border :value="true">新版正文已包含</el-radio>
              <el-radio border :value="false">单独上传</el-radio>
            </el-radio-group>
            <el-upload
              v-if="included === false" v-model:file-list="changeForms" class="mt-12px"
              :auto-upload="false" :limit="1" :on-change="previewEvidence" :on-remove="clearEvidence">
              <el-button v-if="!changeForms.length">选择文件变更单</el-button>
            </el-upload>
          </section>
          <section v-if="offline && file" class="upload-card storage-location">
            <h2 class="upload-card-title">文件存放位置</h2>
            <el-form-item label="新版生效目录" label-width="8em" required>
              <div v-if="!editingFolder && pathOf(folderId)" class="main-file-row">
                <span class="file-name">{{ pathOf(folderId) }}（原目录）</span>
                <el-button link type="primary" @click="editingFolder = true">更改</el-button>
              </div>
              <el-tree-select
                v-else v-model="folderId" :data="revisionTree" node-key="value" check-strictly :default-expanded-keys="expandedRoots"
                :props="{ label: 'path', children: 'children', disabled: 'disabled' }" filterable placeholder="选择新版生效目录">
                <template #default="{ data }">{{ data.name }}</template>
              </el-tree-select>
            </el-form-item>
            <el-form-item label="旧版作废目录" label-width="8em" required>
              <el-tree-select
                v-model="archiveFolder" :data="archiveTree" node-key="value" check-strictly :default-expanded-keys="['0']"
                :disabled="archiveLoading || !archiveTree.length" :loading="archiveLoading"
                :props="{ label: 'path', children: 'children', disabled: 'disabled' }" filterable clearable
                placeholder="选择旧版作废后移入的目录">
                <template #default="{ data }">{{ data.name }}</template>
              </el-tree-select>
              <div v-if="archiveError" role="alert">
                {{ archiveError }} <el-button link type="primary" @click="loadArchiveFolders">重新加载</el-button>
              </div>
            </el-form-item>
          </section>
        </div>
        <div class="controlled-upload-preview-area">
          <el-radio-group v-if="offline && source" v-model="preview" class="mb-12px">
            <el-radio-button value="old">原版 {{ source.versionNo }}</el-radio-button>
            <el-radio-button v-if="file" value="new">新版 {{ versionNo }}</el-radio-button>
            <el-radio-button v-if="changeForms.length" value="form">文件变更单</el-radio-button>
          </el-radio-group>
          <ProtectedPdfViewer v-if="preview === 'old' && source" :key="source.id" :controlled-file-id="String(source.id)" title="原受控文件" />
          <ControlledUploadPreview v-else :selecting-source="offline && !source" :file="preview === 'form' ? changeForms[0]?.raw : file" />
        </div>
      </div>
      <ElectronicSignatureDialog
        v-if="offline" v-model="confirming" v-model:credential="credential"
        title="线下升版提交" width="min(620px, 94vw)" confirm-label="签名并提交"
        :signature="signature" :confirm-action="confirmRevision" :loading="submitting"
        :context-key="idempotencyKey" :field-error="error"
        :input-attrs="{ name: 'dcc-offline-revision-signature' }">
        <el-descriptions v-if="source" :column="1" border>
          <el-descriptions-item label="所属项目或文件库">{{ projectLabel }}</el-descriptions-item>
          <el-descriptions-item label="原受控文件">{{ source.fileName }} · {{ source.fileNumber }} · {{ source.versionNo }}</el-descriptions-item>
          <el-descriptions-item label="新版受控文件">{{ fileName }} · {{ fileNumber }} · {{ versionNo }}</el-descriptions-item>
          <el-descriptions-item label="新版正文">{{ file?.name }}</el-descriptions-item>
          <el-descriptions-item v-if="attachmentFiles.length" label="附件">{{ attachmentFiles.map(item => item.name).join('、') }}</el-descriptions-item>
          <el-descriptions-item label="原目录">{{ pathOf(originalFolder) }}</el-descriptions-item>
          <el-descriptions-item label="新版目录">{{ pathOf(folderId) }}</el-descriptions-item>
          <el-descriptions-item label="作废文件存放目录">{{ archivePath }}</el-descriptions-item>
          <el-descriptions-item label="文件变更单">{{ included ? '正文已包含' : changeForms[0]?.name }}</el-descriptions-item>
        </el-descriptions>
        <el-alert type="warning" :closable="false" title="本人确认已完成线下审批。签名提交后新版直接生效，原文件作废并移至指定目录。" />
      </ElectronicSignatureDialog>
      <ControlledUploadActionBar :error="error" :offline="offline" :loading="submitting" :disabled="loading || !optionsReady || submitting || (offline && !file)" @submit="submit" />
    </el-form>
  </ContentWrap>
</template>

<script lang="ts" setup>
import { computed, onMounted, onBeforeUnmount, ref } from 'vue'
import type { UploadFile, UploadInstance, UploadRawFile, UploadUserFile } from 'element-plus'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import { useRouter } from 'vue-router'
import { generateUUID } from '@/utils'
import { formatDateTimeValue } from '@/utils/formatTime'
import { buildDccBodyReadQuery } from '@/api/dcc/controlledFile/bodyReadContext'
import { buildQmsFolderOptions, type QmsFolderOption } from './qms-folder-options'
import {
  getControlledImportOptions, getControlledImportLibrary, getRevisionArchiveFolders, importControlledFile,
  type RevisionMatch, type RevisionSource, type ControlledImportOptions, type ControlledImportProject, type ControlledImportResult
} from '@/api/dcc/controlledFile/controlledImports'
import RevisionSearch from './RevisionSearch.vue'
import ProtectedPdfViewer from '../view/index.vue'
import ControlledUploadPreview from './ControlledUploadPreview.vue'
import ControlledUploadActionBar from './ControlledUploadActionBar.vue'

defineOptions({ name: 'DccControlledFileControlledUpload' })

const router = useRouter()
const projects = ref<ControlledImportProject[]>([])
const options = ref<ControlledImportOptions>()
const libraryScope = ref<'PROJECT' | 'QMS' | 'GENERAL'>('PROJECT')
const projectId = ref('')
const folderId = ref('')
const categoryId = ref('')
const fileNumber = ref('')
const versionNo = ref('')
const normalizeManualValue = (value: string) =>
  value.trim().replace(/\s*[∕／⁄/]\s*/gu, '/').toUpperCase()
const normalizeManualFields = () => {
  fileNumber.value = normalizeManualValue(fileNumber.value)
  versionNo.value = normalizeManualValue(versionNo.value)
}
const attachmentFiles = ref<UploadUserFile[]>([])
const files = ref<UploadUserFile[]>([])
const mainUpload = ref<UploadInstance>()
const file = ref<File>()
const error = ref('')
const loading = ref(false)
const submitting = ref(false)
const result = ref<ControlledImportResult>()
const idempotencyKey = ref(generateUUID())
let sequence = 0
const optionsReady = computed(() => !!projectId.value && !!options.value?.fileTypes.length && !!options.value?.folders.length && !loading.value)
const folderOptions = ref<Array<{ id: number | string; path: string }>>([])
const qmsFolderOptions = ref<QmsFolderOption[]>([])
const buildFolderOptions = (folders: ControlledImportOptions['folders'], label = '项目目录') => {
  const nodes = new Map(folders.map(item => [String(item.id), item]))
  if (nodes.size !== folders.length) throw new Error(label + '身份重复')
  return folders.map(item => {
    const names: string[] = [], visited = new Set<string>()
    let current: typeof item | undefined = item
    while (current) {
      const id = String(current.id)
      if (visited.has(id)) throw new Error(label + '存在循环')
      visited.add(id); names.unshift(current.name)
      if (String(current.parentId) === '0') break
      current = nodes.get(String(current.parentId))
      if (!current) throw new Error(label + '上级缺失')
    }
    return { id: item.id, path: names.join(' / ') }
  })
}
const offline = ref(false)
const confirming = ref(false)
const credential = ref('')
const signature = createSignature()
const fileName = ref('')
const source = ref<RevisionSource>()
const originalFolder = ref('')
const archiveFolder = ref('')
const included = ref<boolean>()
const changeForms = ref<UploadUserFile[]>([])
const preview = ref('new')
const sourceType = computed(() => options.value?.fileTypes.find(item =>
  String(item.categoryId) === String(source.value?.categoryId)))
const folderTree = (folders: ControlledImportOptions['folders'], labels: typeof folderOptions.value) => {
  const nodes = new Map<string, QmsFolderOption>()
  const roots: QmsFolderOption[] = []
  const paths = new Map(labels.map(item => [String(item.id), item.path]))
  for (const item of folders) {
    const value = String(item.id)
    nodes.set(value, { value, name: item.name, path: paths.get(value)!, disabled: false, children: [] })
  }
  for (const item of folders) {
    const parent = String(item.parentId)
    const children = parent === '0' ? roots : nodes.get(parent)!.children
    children.push(nodes.get(String(item.id))!)
  }
  return roots
}
const revisionTree = computed(() => libraryScope.value === 'QMS'
  ? qmsFolderOptions.value : folderTree(options.value?.folders || [], folderOptions.value))
const expandedRoots = computed(() => revisionTree.value.map(node => node.value))
const revisionFolders = computed(() => {
  const rows: Array<{ id: string; path: string }> = []
  const collect = (nodes: QmsFolderOption[]) => nodes.forEach(node => {
    if (!node.disabled) rows.push({ id: node.value, path: node.path })
    collect(node.children)
  })
  collect(revisionTree.value)
  return rows
})
const pathOf = (id: string) => revisionFolders.value.find(item => String(item.id) === id)?.path
const editing = ref(false)
const editingFolder = ref(false)
const projectLabel = computed(() => projects.value.find(item => String(item.id) === projectId.value)?.projectName)
const sourceLocation = computed(() => {
  const path = pathOf(originalFolder.value)
  const root = projectLabel.value
  if (!root || path === root || path?.startsWith(root + ' / ')) return path
  return path ? root + ' / ' + path : root
})
const archiveTree = ref<QmsFolderOption[]>([])
const archiveLoading = ref(false)
const archiveError = ref('')
const archivePath = computed(() => {
  const lookup = (nodes: QmsFolderOption[]): string | undefined => {
    for (const node of nodes) {
      if (node.value === archiveFolder.value) return node.path
      const match = lookup(node.children)
      if (match) return match
    }
  }
  return lookup(archiveTree.value)
})
let archiveSequence = 0
const loadArchiveFolders = async () => {
  if (!source.value || !offline.value) return
  const current = ++archiveSequence
  archiveFolder.value = ''
  archiveTree.value = []
  archiveError.value = ''
  archiveLoading.value = true
  try {
    const rows = await getRevisionArchiveFolders(source.value.id)
    if (current !== archiveSequence) return
    const name = '作废文件夹'
    const paths = buildFolderOptions(rows, name).map(item => ({ ...item, path: name + ' / ' + item.path }))
    archiveTree.value = [{ value: '0', name, path: name, disabled: false, children: folderTree(rows, paths) }]
  } catch (cause) {
    if (current === archiveSequence) archiveError.value = '作废目录加载失败，' + (cause instanceof Error ? cause.message : String(cause))
  } finally {
    if (current === archiveSequence) archiveLoading.value = false
  }
}
const issues = computed(() => {
  const old = source.value
  if (!old || !file.value) return []
  const hints: string[] = []
  if (!fileNumber.value.trim()) hints.push('未识别到文件编号，请填写')
  else if (normalizeManualValue(fileNumber.value) !== normalizeManualValue(old.fileNumber || ''))
    hints.push('编号变化：' + old.fileNumber + ' → ' + fileNumber.value)
  if (!fileName.value.trim()) hints.push('请填写文件名称')
  else {
    const original = originalTitle(old)
    if (fileName.value.trim() !== original) hints.push('名称变化：' + original + ' → ' + fileName.value)
  }
  if (!categoryId.value) hints.push('请选择可上传的文件类型')
  else if (categoryId.value !== String(old.categoryId)) hints.push('文件类型有变化，请核对')
  if (!versionNo.value.trim()) hints.push('未识别到版本，请填写')
  else if (normalizeManualValue(versionNo.value) === old.versionNo) hints.push('新版与原版版本号相同，请修改')
  return hints
})
const lookupMode = ref<'folder' | 'keyword'>('folder')
const chooseMatch = async (hit: RevisionMatch) => {
  if (loading.value || submitting.value || !offline.value) return
  libraryScope.value = hit.libraryScope
  await loadScope()
  if (error.value || !offline.value) return
  const id = String(hit.projectId)
  if (!projects.value.some(item => String(item.id) === id)) {
    error.value = '原文件所属项目或文件库已不可用，请重新搜索'
    return
  }
  if (hit.libraryScope === 'PROJECT') {
    projectId.value = id
    await loadProject()
  }
  if (error.value) return
  if (projectId.value !== id || !pathOf(String(hit.folderId))) {
    error.value = '原文件目录已不可用，请重新搜索'
    return
  }
  await chooseSource(hit.source, String(hit.folderId))
}
const switchMode = () => {
  lookupMode.value = 'folder'
  reset()
  categoryId.value = ''
  folderId.value = ''
}
const chooseSource = (row: RevisionSource, folder: string) => {
  reset()
  source.value = row
  preview.value = 'old'
  originalFolder.value = folder
  folderId.value = folder
  categoryId.value = sourceType.value?.uploadBlocker || !sourceType.value ? '' : String(row.categoryId)
  return loadArchiveFolders()
}
const previewEvidence = () => { preview.value = 'form' }
const clearEvidence = () => {
  changeForms.value = []
  preview.value = file.value ? 'new' : 'old'
}
const parseName = (name: string) => {
  const stem = name.replace(/\.[^.]+$/, '').trim()
  // Only extract distinct tokens. A missing identifier needs manual confirmation.
  const version = stem.match(/(?:^|[\s_（(【\[-]|[\u3400-\u9fff])((?:版本[:：]?|V)?([A-HJ-NP-Z]{1,3})\s*[\/／⁄∕._-]?\s*(\d)版?)(?=[）)】\]]|$|[\s_-])/iu)
  const number = stem.match(/(?:^|[\s_（(【\[])((?:[a-z0-9]+[／⁄∕/])+[a-z][a-z0-9.-]*|[a-z][a-z0-9]*(?:[-.][a-z0-9]+)*[-.]\d{2,})(?=$|[\s_（(【\[）)】\]\u3400-\u9fff-])/i)
  const title = stem.replace(number?.[1] || '', '').replace(version?.[1] || '', '')
    .replace(/^[\s_（(【\[）)】\]-]+|[\s_（(【\[）)】\]-]+$/g, '').trim()
  return {
    title: title || stem,
    number: normalizeManualValue(number?.[1] || ''),
    version: version ? version[2].toUpperCase() + '/' + version[3] : ''
  }
}
const originalTitle = (old: RevisionSource) => {
  const name = old.fileName.trim()
  // 已登记的标题可能本身含有编号或版本，仅在原始文件名与登记信息相符时去掉这些标记。
  if (!/\.[a-z0-9]{2,8}$/i.test(name)) return name
  const parsed = parseName(name)
  if ((parsed.number && parsed.number !== normalizeManualValue(old.fileNumber || '')) ||
      (parsed.version && parsed.version !== normalizeManualValue(old.versionNo))) return name
  return parsed.title
}
const readName = (name: string) => {
  const parsed = parseName(name)
  fileNumber.value = parsed.number
  versionNo.value = parsed.version
  fileName.value = parsed.title
}
const removeFile = () => {
  file.value = undefined
  files.value = []
  if (offline.value) {
    error.value = ''
    editing.value = false
    included.value = undefined
    clearEvidence()
    readName('')
  }
}
const removeMainFile = () => {
  removeFile()
  if (offline.value) attachmentFiles.value = []
}
const selectFile = (value: UploadFile) => {
  removeFile()
  file.value = value.raw
  files.value = [value]
  if (offline.value && value.raw) {
    readName(value.raw.name)
    preview.value = 'new'
    editing.value = issues.value.length > 0
  }
}
const replaceFile = (values: File[]) => {
  if (submitting.value) return
  mainUpload.value!.clearFiles()
  mainUpload.value!.handleStart(values[0] as UploadRawFile)
}

const selectAttachment = (_file: UploadFile, values: UploadFile[]) => { attachmentFiles.value = values }
const removeAttachment = (value: UploadUserFile) => {
  attachmentFiles.value = attachmentFiles.value.filter(item => item.uid !== value.uid)
}

const loadProject = async () => {
  reset()
  const requestSequence = ++sequence
  options.value = undefined
  folderOptions.value = []
  qmsFolderOptions.value = []
  folderId.value = ''; categoryId.value = ''
  error.value = ''
  loading.value = false
  if (!projectId.value) return
  loading.value = true
  try {
    const selectedProject = projectId.value
    const value = await getControlledImportOptions(selectedProject)
    if (requestSequence !== sequence) return
    if (libraryScope.value === 'QMS') {
      qmsFolderOptions.value = buildQmsFolderOptions(selectedProject, value.qmsFolders,
        new Set(value.folders.map(item => String(item.id))))
    } else folderOptions.value = buildFolderOptions(value.folders)
    options.value = value
    if (!value.fileTypes.length) error.value = '当前范围没有可上传的文件类型，请核对文件类别配置及编辑授权'
    else if (!value.folders.length) error.value = '目标项目或文件库没有可用目录，请联系管理员配置'
  } catch (cause) {
    if (requestSequence === sequence) error.value = cause instanceof Error ? cause.message : String(cause)
  } finally { if (requestSequence === sequence) loading.value = false }
}

const submit = () => send(false)
const confirmRevision = () => {
  if (!offline.value || !confirming.value) return
  return send(true)
}
const send = async (confirmed: boolean) => {
  if (submitting.value) return
  error.value = ''
  if (offline.value && !source.value) { error.value = '请选择原受控文件'; return }
  if (offline.value && !file.value) { error.value = '请上传新版受控文件'; return }
  if (offline.value && issues.value.length) editing.value = true
  const type = options.value?.fileTypes.find(item => String(item.categoryId) === categoryId.value)
  if (!optionsReady.value || !projects.value.some(item => String(item.id) === projectId.value) ||
      !options.value?.folders.some(item => String(item.id) === folderId.value) || !type) {
    error.value = '请选择当前授权的项目、目录及文件类型'; return
  }
  if (type.uploadBlocker) { error.value = type.uploadBlocker; return }
  normalizeManualFields()
  if (!fileNumber.value.trim() || fileNumber.value.trim().length > 128 || !versionNo.value.trim()) {
    error.value = '请填写有效文件编号及版本'; return
  }
  if (!/^[A-HJ-NP-Z]+\/[0-9]$/.test(versionNo.value)) {
    error.value = '版本格式无效，请按正式版本规范填写（如 A/0、AA/0；字母不含 I、O，数字 0～9）'; return
  }
  if (!file.value?.size) { error.value = '请选择非空受控文件'; return }
  if (attachmentFiles.value.some(item => !item.raw?.size)) { error.value = '请选择非空附件'; return }
  const data = new FormData()
  if (offline.value) {
    if (!source.value) { error.value = '请选择原受控文件'; return }
    if (versionNo.value === source.value.versionNo) { error.value = '新版与原版版本号相同，请修改'; return }
    if (archiveLoading.value) { error.value = '正在加载作废目录，请稍后再试'; return }
    if (archiveError.value) { error.value = '请重新加载作废目录'; return }
    if (!archivePath.value) { error.value = '请选择作废文件存放目录'; return }
    if (!fileName.value.trim()) { error.value = '请填写新版文件名称'; return }
    if (included.value === undefined) { error.value = '请确认正文是否包含文件变更单'; return }
    const evidence = changeForms.value[0]?.raw
    if (!included.value && !evidence?.size) { error.value = '请单独上传文件变更单'; return }
    if (!confirmed) { confirming.value = true; return }
    if (!credential.value.trim()) { error.value = '请完成电子签名'; return }
    data.append('signaturePassword', credential.value)
    data.append('predecessorId', String(source.value.id))
    data.append('originalFolderId', originalFolder.value)
    data.append('obsoleteFolderId', archiveFolder.value)
    data.append('fileName', fileName.value.trim())
    data.append('changeFormIncluded', String(included.value))
    if (!included.value && evidence) data.append('changeForm', evidence, evidence.name)
  }
  data.append('idempotencyKey', idempotencyKey.value)
  data.append('dccProjectCodeId', projectId.value)
  data.append('projectFolderId', folderId.value)
  data.append('categoryId', categoryId.value)
  data.append('fileTypeTaxonomyId', String(type.fileTypeTaxonomyId))
  data.append('fileNumber', fileNumber.value.trim())
  data.append('versionNo', versionNo.value.trim())
  attachmentFiles.value.forEach(item => data.append('attachments', item.raw!, item.name))
  data.append('file', file.value, file.value.name)
  submitting.value = true
  try {
    result.value = await importControlledFile(data, offline.value ? signature.capture() : undefined)
    confirming.value = false
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    credential.value = ''
    submitting.value = false
  }
}

const reset = () => {
  if (offline.value) { folderId.value = ''; categoryId.value = '' }
  editing.value = false
  editingFolder.value = false
  source.value = undefined
  credential.value = ''
  originalFolder.value = ''
  archiveSequence++
  archiveTree.value = []
  archiveLoading.value = false
  archiveError.value = ''
  archiveFolder.value = ''
  confirming.value = false
  included.value = undefined
  clearEvidence()
  result.value = undefined; error.value = ''; fileNumber.value = ''; versionNo.value = ''
  attachmentFiles.value = []; removeFile()
  idempotencyKey.value = generateUUID()
}

const openResult = () => {
  const value = result.value
  if (!value) return
  return router.push({ path: `/dcc/controlled-file/detail/${value.id}`,
    query: { from: 'controlled-import', management: '1', returnTo: '/dcc/controlled-file/controlled-upload',
      ...buildDccBodyReadQuery(value.id, value.importSource === 'CONTROLLED_IMPORT' && value.status === 'CONTROLLED_PENDING_EFFECTIVE'
        ? { intent: 'VERSION_HISTORY', controlledFileId: String(value.id), expectedVersionNo: value.versionNo }
        : { intent: 'DAILY', controlledFileId: String(value.id) }) } })
}

const loadScope = async () => {
  reset()
  sequence++
  const scope = libraryScope.value
  projects.value = []; projectId.value = ''; options.value = undefined; folderOptions.value = []
  qmsFolderOptions.value = []
  folderId.value = ''; categoryId.value = ''; error.value = ''; loading.value = true
  try {
    if (scope === 'PROJECT') {
      const value = await getControlledImportOptions()
      if (libraryScope.value !== scope) return
      projects.value = value.projects
      if (!value.projects.length) error.value = '没有可上传的项目，请联系管理员授予目标项目的编辑权限；仅有浏览权限不能上传'
    } else {
      const library = await getControlledImportLibrary(scope)
      if (libraryScope.value !== scope) return
      projects.value = [library]; projectId.value = String(library.id)
      await loadProject()
    }
  } catch (cause) {
    if (libraryScope.value === scope) error.value = cause instanceof Error ? cause.message : String(cause)
  } finally { if (libraryScope.value === scope) loading.value = false }
}
onMounted(loadScope)
onBeforeUnmount(() => { sequence++; archiveSequence++ })
</script>

<style scoped lang="scss">
.source-summary {
  line-height: 1.8;
  overflow-wrap: anywhere;
  color: var(--el-text-color-regular);
}
.source-summary strong { color: var(--el-text-color-primary); font-size: 16px; }
.drop-area, .drop-area :deep(.el-upload) { width: 100%; }
.drop-area :deep(.el-upload-dragger) { padding: 20px 8px; }
.drop-label, .matched { color: var(--el-color-primary); }
.versions {
  display: flex;
  align-items: center;
  justify-content: space-evenly;
  gap: 10px;
  padding: 14px;
  margin-bottom: 12px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
  text-align: center;
  color: var(--el-text-color-regular);
  font-size: 13px;
  overflow-wrap: anywhere;
}
.versions strong { display: block; font-size: 22px; margin-bottom: 4px; }
.versions div:last-child { color: var(--el-color-primary); }
.upload-card .el-alert { margin-bottom: 8px; overflow-wrap: anywhere; }
.controlled-upload-form {
  padding-bottom: 88px;
}

.controlled-upload-layout {
  display: grid;
  grid-template-columns: minmax(0, 45fr) minmax(0, 55fr);
  align-items: start;
  gap: 16px;
}

.controlled-upload-fields {
  display: grid;
  min-width: 0;
  gap: 12px;
}

.upload-card {
  min-width: 0;
  padding: 16px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 8px;
  background: var(--el-bg-color);

  :deep(.el-form-item) {
    margin-bottom: 12px;
  }

  :deep(.el-form-item:last-child) {
    margin-bottom: 0;
  }
}

.upload-card-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 16px;
  font-size: 17px;
  font-weight: 600;

  &::before {
    width: 4px;
    height: 18px;
    border-radius: 2px;
    background: var(--el-color-primary);
    content: '';
  }
}

.main-file-row,
.attachment-row {
  display: flex;
  align-items: center;
  width: 100%;
  min-width: 0;
  gap: 8px;

  .el-button + .el-button {
    margin-left: 0;
  }
}

.file-icon {
  flex-shrink: 0;
  color: var(--el-text-color-secondary);
}

.file-name {
  flex: 1;
  min-width: 0;
  line-height: 1.5;
  overflow-wrap: anywhere;
}

.attachment-section {
  padding-top: 12px;
  border-top: 1px solid var(--el-border-color-lighter);
}

.attachment-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.optional-hint,
.version-hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}

.optional-hint {
  margin-left: 8px;
}

.version-hint {
  margin-top: 4px;
  line-height: 1.5;
}

.attachment-list {
  max-height: 168px;
  padding: 0;
  margin: 10px 0 0;
  overflow-y: auto;
  list-style: none;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 4px;
}

.attachment-row {
  box-sizing: border-box;
  padding: 6px 10px;

  & + & {
    border-top: 1px solid var(--el-border-color-lighter);
  }
}

.controlled-upload-preview-area {
  position: sticky;
  top: 12px;
  height: max(480px, calc(100vh - 192px));
  min-width: 0;
  overflow: auto;

  display: flex;
  flex-direction: column;

  > :deep(:last-child) {
    flex: 1;
    height: 100%;
    min-height: 0;
  }
}

@media (max-width: 1000px) {
  .controlled-upload-layout {
    grid-template-columns: minmax(0, 1fr);
  }

  .controlled-upload-preview-area {
    position: static;
    height: 600px;
  }
}

@media (max-width: 767px) {
  .controlled-upload-form {
    padding-bottom: calc(112px + env(safe-area-inset-bottom));
  }
}

@media (max-width: 480px) {
  .upload-card {
    padding: 12px;
  }

  .upload-card :deep(.el-form-item__label) {
    width: 80px !important;
  }

  .storage-location :deep(.el-form-item) {
    flex-direction: column;
  }

  .storage-location :deep(.el-form-item__label) {
    width: auto !important;
    justify-content: flex-start;
  }

  .upload-card :deep(.el-radio-button__inner) {
    padding: 8px 10px;
  }

  .main-file-row {
    flex-wrap: wrap;
  }

  .file-name {
    flex-basis: 45%;
  }
}
</style>
