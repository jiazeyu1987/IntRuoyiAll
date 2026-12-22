<template>
  <el-dialog
    v-model="visible"
    :title="`下载授权 · ${folderName}`"
    width="min(620px, 94vw)"
    append-to-body
    :close-on-click-modal="false"
    :close-on-press-escape="!saving"
    :show-close="!saving"
  >
    <el-alert
      title="所选人员可以浏览和下载本文件夹及所有子文件夹中的原件，后续新增文件也会自动授权。"
      description="本次授权不包含编辑、删除或转授权。"
      type="info"
      :closable="false"
    />
    <el-alert v-if="error" :title="error" type="error" :closable="false" class="grant-error" />
    <el-form v-loading="loading" label-width="82px" :disabled="loading || saving || !loaded">
      <h4>当前文件夹直接授权</h4>
      <el-form-item label="授权部门">
        <el-select v-model="deptIds" multiple filterable clearable placeholder="搜索并选择部门，可多选">
          <el-option v-for="dept in options.depts" :key="dept.id" :label="dept.name" :value="dept.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="授权个人">
        <el-select v-model="userIds" multiple filterable clearable placeholder="搜索并选择人员，可多选">
          <el-option v-for="user in options.users" :key="user.id" :label="userLabel(user)" :value="user.id" />
        </el-select>
      </el-form-item>
      <p class="grant-help">移除选项并保存即可撤销直接授权。其他部门授权、个人授权和上级授权仍然有效。</p>
    </el-form>
    <section v-if="inheritedFrom.length" aria-label="上级文件夹继承授权">
      <h4>从上级文件夹继承</h4>
      <p class="grant-help">以下授权只读，需到对应的上级文件夹修改。</p>
      <div v-for="grant in inheritedFrom" :key="grant.folderId" class="grant-source">
        <strong>{{ grant.folderName }}</strong>
        <div v-if="grant.deptIds.length">
          <span>部门</span>{{ grant.deptIds.map(departmentName).join('、') }}
        </div>
        <div v-if="grant.userIds.length">
          <span>个人</span>{{ grant.userIds.map(userName).join('、') }}
        </div>
      </div>
    </section>
    <template #footer>
      <el-button :disabled="saving" @click="visible = false">关闭</el-button>
      <el-button v-if="!loaded" :loading="loading" @click="load">重新加载</el-button>
      <el-button type="primary" :loading="saving" :disabled="!loaded || loading" @click="save">保存授权</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/config/axios'

type Department = { id: string; name: string }
type Recipient = { id: string; nickname: string; deptName?: string }
type Inherited = { folderId: string; folderName: string; deptIds: string[]; userIds: string[] }

const visible = ref(false)
const folderId = ref('')
const folderName = ref('')
const inheritedFrom = ref<Inherited[]>([])
const deptIds = ref<string[]>([])
const userIds = ref<string[]>([])
const loading = ref(false)
const saving = ref(false)
const loaded = ref(false)
const error = ref('')
const options = reactive<{ depts: Department[]; users: Recipient[] }>({ depts: [], users: [] })
const userLabel = (user: Recipient) =>
  user.deptName ? `${user.nickname}（${user.deptName}）` : user.nickname
const departmentName = (id: string) => options.depts.find(dept => dept.id === id)?.name ?? `已失效部门（${id}）`
const userName = (id: string) => {
  const user = options.users.find(item => item.id === id)
  return user ? userLabel(user) : `已失效人员（${id}）`
}

// Rapidly closing one folder and opening another must not mix their direct grants.
let sequence = 0
const load = async () => {
  const token = ++sequence
  const id = folderId.value
  loading.value = true
  loaded.value = false
  error.value = ''
  try {
    const [grants, choices] = await Promise.all([
      request.get({ url: `/dcc/qms-folder-download-grants/${id}`, ignoreErrorMessage: true }),
      request.get({ url: '/dcc/qms-folder-download-grants/options', ignoreErrorMessage: true })
    ])
    if (token !== sequence) return
    if (grants?.folderId !== id || !Array.isArray(grants.deptIds) || !Array.isArray(grants.userIds)
        || !Array.isArray(grants.inheritedFrom) || !Array.isArray(choices?.departments)
        || !Array.isArray(choices?.users)) {
      throw new Error('文件夹下载授权响应不完整或与所选目录不符')
    }
    inheritedFrom.value = grants.inheritedFrom
    deptIds.value = grants.deptIds
    userIds.value = grants.userIds
    options.depts = choices.departments
    options.users = choices.users
    loaded.value = true
  } catch (cause: any) {
    if (token === sequence) error.value = cause?.message || '下载授权加载失败，请重试'
  } finally {
    if (token === sequence) loading.value = false
  }
}

const open = async (id: string, name: string) => {
  if (saving.value) return
  folderId.value = id
  folderName.value = name
  inheritedFrom.value = []
  deptIds.value = []
  userIds.value = []
  visible.value = true
  await load()
}

const save = async () => {
  if (!loaded.value || loading.value || saving.value) return
  saving.value = true
  error.value = ''
  try {
    await request.put({
      url: `/dcc/qms-folder-download-grants/${folderId.value}`,
      data: { deptIds: deptIds.value, userIds: userIds.value },
      ignoreErrorMessage: true
    })
    ElMessage.success('下载授权已保存')
    visible.value = false
  } catch (cause: any) {
    error.value = cause?.message || '下载授权保存失败，请重试'
  } finally {
    saving.value = false
  }
}

defineExpose({ open })
</script>

<style scoped>
h4 { margin: 18px 0 12px; color: var(--el-text-color-primary); }
.grant-error { margin-top: 12px; }
.grant-help { margin: 0; color: var(--el-text-color-secondary); font-size: 13px; line-height: 1.6; }
.grant-source { margin-top: 10px; padding: 10px 14px; border-radius: 6px; background: var(--el-fill-color-light); line-height: 1.7; overflow-wrap: anywhere; }
.grant-source span { margin-right: 12px; color: var(--el-text-color-secondary); }
</style>
