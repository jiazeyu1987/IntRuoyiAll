<template>
  <div
    class="upload-material-slot"
    :class="{ 'is-error': errorMessage, 'has-files': files.length, 'is-prototype': prototype, 'is-grouped': grouped, 'is-stacked': stacked }"
  >
    <div class="upload-material-slot__header">
      <span class="upload-material-slot__title"
        ><span v-if="required" class="required-mark">*</span>{{ title }}</span
      >
      <div class="upload-material-slot__meta">
        <span v-if="grouped" class="upload-material-slot__requirement" :class="{ 'is-required': required }">
          {{ required ? '必传' : '选传' }}
        </span>
        <span v-else-if="prototype || !files.length" class="upload-material-slot__optional">{{
          single ? '限一份文件' : prototype ? '支持多文件' : required ? '必传 · 可多选' : '选填 · 可多选'
        }}</span>
        <template v-if="!prototype && files.length"
          ><span class="upload-material-slot__count">已选 {{ files.length }} 项</span
          ><button type="button" class="upload-material-slot__clear" @click="clear"
            >清空</button
          ></template
        >
      </div>
    </div>
    <div class="upload-material-slot__body"><el-upload
      v-model:file-list="files"
      class="upload-material-slot__picker"
      action="#"
      :aria-label="title"
      :multiple="!single"
      :disabled="single && !!files.length"
      drag
      :auto-upload="false"
      :show-file-list="false"
    >
      <span v-if="grouped" class="upload-material-slot__choose">选择文件</span>
      <div v-else-if="prototype" class="upload-material-slot__prototype-picker">
        <span class="upload-material-slot__cloud"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M7 16a4 4 0 01-.88-7.903A5 5 0 1115.9 6L16 6a5 5 0 011 9.9M15 13l-3-3m0 0l-3 3m3-3v12"/></svg></span>
        <span class="upload-material-slot__choose">{{ hint }}</span>
        <span class="upload-material-slot__prototype-hint">支持点击选择或拖拽文件至此区域</span>
      </div>
      <div v-else-if="!files.length" class="upload-material-slot__empty"
        ><el-icon class="upload-material-slot__upload-icon"><Upload /></el-icon
        ><span class="upload-material-slot__primary">点击或拖拽上传</span
        ><span class="upload-material-slot__hint" :title="hint">{{ hint }}</span></div
      >
      <div v-else class="upload-material-slot__add"
        ><el-icon class="upload-material-slot__plus"><Plus /></el-icon
        ><span>{{ single ? '更换前请先移除已选文件' : '继续拖拽或点击添加文件' }}</span></div
      >
    </el-upload>
    <p v-if="grouped && prototype && hint !== '选择文件'" class="upload-material-slot__context">{{ hint }}</p>
    <div
      v-if="files.length"
      class="upload-material-slot__list"
      :class="{ 'is-overflow': !prototype && files.length > 3 }"
    >
      <div
        v-for="(file, index) in files"
        :key="file.uid ?? `${file.name}-${index}`"
        class="upload-material-slot__row"
        ><span v-if="prototype" class="upload-material-slot__file-type">{{ file.name.split('.').pop()?.toUpperCase() }}</span><el-icon v-else class="upload-material-slot__file-icon"><Document /></el-icon
        ><span class="upload-material-slot__file-name" :title="file.name">{{ file.name }}</span
        ><span class="upload-material-slot__file-size">{{ formatSize(file.size) }}</span
        ><el-button v-if="file.viewDraft" link type="primary" native-type="button" @click="file.viewDraft">查看</el-button
        ><button
          type="button"
          class="upload-material-slot__remove"
          :aria-label="`删除${file.name}`"
          @click="remove(index)"
          >×</button
        ></div
      >
    </div>
    <p v-if="!prototype && files.length > 3" class="upload-material-slot__overflow-tip"
      >列表可上下滚动查看全部 {{ files.length }} 个文件</p
    >
    <p v-if="notice" class="upload-material-slot__notice"
      ><el-icon><InfoFilled /></el-icon><span>{{ notice }}</span></p
    >
    <p v-if="errorMessage" class="upload-material-slot__error"
      ><el-icon><Warning /></el-icon>{{ errorMessage }}</p
    >
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { Document, InfoFilled, Plus, Upload, Warning } from '@element-plus/icons-vue'
import type { UploadUserFile } from 'element-plus'
const props = withDefaults(
  defineProps<{
    modelValue: Array<UploadUserFile & { viewDraft?: () => void }>
    prototype?: boolean
    grouped?: boolean
    stacked?: boolean
    single?: boolean
    title: string
    hint?: string
    notice?: string
    required?: boolean
    errorMessage?: string
  }>(),
  { hint: '选择文件', notice: '', required: false, errorMessage: '', prototype: false, grouped: false, stacked: false }
)
const emit = defineEmits<{ 'update:modelValue': [UploadUserFile[]] }>()
const files = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})
const clear = () => emit('update:modelValue', [])
const remove = (index: number) =>
  emit(
    'update:modelValue',
    props.modelValue.filter((_, current) => current !== index)
  )
const formatSize = (size?: number) => {
  if (size === undefined || !Number.isFinite(size)) return ''
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${(size / (1024 * 1024)).toFixed(1)} MB`
}
</script>

<style scoped>
.upload-material-slot {
  min-width: 0;
}
.upload-material-slot__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-height: 24px;
  margin-bottom: 8px;
}
.upload-material-slot__title {
  min-width: 0;
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.upload-material-slot__meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
  color: var(--el-text-color-secondary);
  font-size: 11px;
}
.upload-material-slot__count {
  padding: 3px 7px;
  border-radius: 5px;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}
.upload-material-slot__clear {
  padding: 0;
  border: 0;
  color: var(--el-text-color-secondary);
  background: transparent;
  cursor: pointer;
}
.upload-material-slot__clear:hover,
.upload-material-slot__remove:hover {
  color: var(--el-color-danger);
}
.upload-material-slot__picker,
.upload-material-slot__picker :deep(.el-upload),
.upload-material-slot__picker :deep(.el-upload-dragger) {
  width: 100%;
}
.upload-material-slot__picker :deep(.el-upload-dragger) {
  min-height: 116px;
  padding: 16px;
  border-radius: 10px;
  border-color: var(--el-border-color);
  background: var(--el-bg-color);
}
.upload-material-slot__empty {
  display: flex;
  min-height: 82px;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 4px;
}
.upload-material-slot__upload-icon,
.upload-material-slot__plus {
  color: var(--el-color-primary);
  font-size: 26px;
  line-height: 1;
}
.upload-material-slot__primary {
  color: var(--el-text-color-primary);
  font-size: 13px;
  font-weight: 500;
}
.upload-material-slot__hint {
  max-width: 100%;
  color: var(--el-text-color-secondary);
  font-size: 11px;
  line-height: 17px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.upload-material-slot__add {
  display: flex;
  min-height: 42px;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--el-text-color-regular);
  font-size: 12px;
}
.upload-material-slot__add .upload-material-slot__plus {
  font-size: 18px;
}
.upload-material-slot__list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-top: 8px;
}
.upload-material-slot__list.is-overflow {
  max-height: 164px;
  padding-right: 4px;
  overflow-y: auto;
  scrollbar-width: thin;
}
.upload-material-slot__row {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: 7px;
  min-height: 38px;
  padding: 0 8px;
  border-radius: 7px;
  background: var(--el-fill-color-light);
}
.upload-material-slot__file-icon {
  flex-shrink: 0;
  color: var(--el-color-primary);
}
.upload-material-slot__file-name {
  min-width: 0;
  flex: 1;
  color: var(--el-text-color-regular);
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.upload-material-slot__file-size {
  flex-shrink: 0;
  color: var(--el-text-color-secondary);
  font-size: 11px;
}
.upload-material-slot__remove {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  padding: 0;
  border: 0;
  color: var(--el-text-color-secondary);
  background: transparent;
  font-size: 18px;
  line-height: 20px;
  cursor: pointer;
}
.upload-material-slot__overflow-tip {
  margin: 4px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 11px;
  text-align: right;
}
.upload-material-slot__error {
  min-width: 0;
  overflow-wrap: anywhere;
  display: flex;
  align-items: center;
  gap: 5px;
  margin: 6px 0 0;
  color: var(--el-color-danger);
  font-size: 12px;
}
.upload-material-slot__error .el-icon {
  flex-shrink: 0;
  font-size: 14px;
}
.upload-material-slot.is-error:not(.is-prototype):not(.is-grouped) .upload-material-slot__picker :deep(.el-upload-dragger) {
  border-color: var(--el-color-danger);
  background: var(--el-color-danger-light-9);
}

.required-mark {
  margin-right: 4px;
  color: var(--el-color-danger);
}
.upload-material-slot.has-files .upload-material-slot__picker :deep(.el-upload-dragger) {
  min-height: 44px;
  padding: 0 8px;
}
.upload-material-slot__notice {
  display: flex;
  align-items: flex-start;
  gap: 5px;
  margin: 8px 0 0;
  padding: 6px 8px;
  border: 1px solid var(--el-color-warning-light-7);
  border-radius: 6px;
  background: var(--el-color-warning-light-9);
  color: var(--el-color-warning-dark-2);
  font-size: 11px;
  line-height: 17px;
}
.upload-material-slot__notice .el-icon {
  flex-shrink: 0;
  margin-top: 2px;
}
.upload-material-slot.is-prototype { display: flex; flex-direction: column; }
.is-prototype .upload-material-slot__header { min-height: 16px; margin-bottom: 6px; }
.is-prototype .upload-material-slot__title { color: #334155; font-size: 12px; font-weight: 500; }
.is-prototype .upload-material-slot__meta { color: #94a3b8; }
.is-prototype .upload-material-slot__body { flex: 1; padding: 14px; border: 1px dashed #cbd5e1; border-radius: 12px; background: rgb(248 250 252 / 60%); }
.is-prototype .upload-material-slot__body:hover { border-color: #22b3a2; background: rgb(235 249 247 / 25%); }
.is-prototype .upload-material-slot__picker :deep(.el-upload-dragger) { min-height: 0; padding: 4px 0 0; border: 0; border-radius: 0; background: transparent; }
.upload-material-slot__prototype-picker { display: flex; align-items: center; flex-direction: column; gap: 8px; text-align: center; }
.upload-material-slot__cloud { display: flex; width: 36px; height: 36px; align-items: center; justify-content: center; border: 1px solid #e2e8f0; border-radius: 50%; background: #fff; color: #22b3a2; }
.upload-material-slot__cloud svg { width: 16px; height: 16px; }
.upload-material-slot__choose { padding: 6px 12px; border: 1px solid #cbd5e1; border-radius: 8px; background: #fff; color: #334155; font-size: 12px; font-weight: 500; }
.upload-material-slot__prototype-hint { color: #94a3b8; font-size: 11px; line-height: 16px; }
.is-prototype .upload-material-slot__notice { margin-top: 12px; padding: 8px 10px; border-color: rgb(253 230 138 / 90%); border-radius: 8px; background: #fffbeb; color: #92400e; font-size: 11px; line-height: 18px; }
.is-prototype .upload-material-slot__list { padding-top: 8px; margin-top: 12px; border-top: 1px solid rgb(226 232 240 / 70%); }
.is-prototype .upload-material-slot__row { border: 1px solid #e2e8f0; background: #fff; }
.upload-material-slot__file-type { flex-shrink: 0; max-width: 25%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; padding: 2px 6px; border-radius: 4px; background: #ebf9f7; color: #148275; font-size: 10px; font-weight: 600; }
.is-prototype.is-error .upload-material-slot__body { border-color: var(--el-color-danger); background: var(--el-color-danger-light-9); }
.is-prototype:not(.is-grouped) .upload-material-slot__body {
  display: flex;
  flex-direction: column;
  min-width: 0;
  box-sizing: border-box;
}
.is-prototype:not(.is-grouped) .upload-material-slot__picker,
.is-prototype:not(.is-grouped) .upload-material-slot__picker :deep(.el-upload),
.is-prototype:not(.is-grouped) .upload-material-slot__picker :deep(.el-upload-dragger) {
  display: flex;
  flex: 1 0 auto;
  flex-direction: column;
  justify-content: center;
  min-width: 0;
  padding: 0;
}
.upload-material-slot__header .upload-material-slot__title {
  white-space: normal;
  overflow-wrap: anywhere;
  line-height: 18px;
}

.upload-material-slot.is-grouped {
  display: grid;
  flex: 1 0 auto;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  align-content: center;
  column-gap: 12px;
  padding: 12px 0;
}
.is-grouped + .is-grouped {
  border-top: 1px solid #e2e8f0;
}
.is-grouped .upload-material-slot__header {
  flex-wrap: wrap;
  gap: 4px 8px;
  min-width: 0;
  min-height: 0;
  margin: 0;
}
.is-grouped .upload-material-slot__title {
  color: #334155;
  font-size: 12px;
  font-weight: 500;
}
.is-grouped .upload-material-slot__meta {
  flex-wrap: wrap;
  flex-shrink: 1;
  gap: 6px;
  min-width: 0;
}
.upload-material-slot__requirement {
  color: #64748b;
  font-size: 11px;
  white-space: nowrap;
}
.upload-material-slot__requirement.is-required {
  color: #c24140;
}
.is-grouped .upload-material-slot__body {
  display: contents;
}
.is-grouped .upload-material-slot__picker,
.is-grouped .upload-material-slot__picker :deep(.el-upload) {
  width: auto;
}
.upload-material-slot.is-grouped .upload-material-slot__picker :deep(.el-upload-dragger) {
  width: auto;
  min-height: 0;
  padding: 0;
  border: 0;
  background: transparent;
}
.is-grouped.is-error .upload-material-slot__choose {
  border-color: var(--el-color-danger);
}
.is-grouped .upload-material-slot__choose {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  line-height: 18px;
  white-space: nowrap;
}
.is-grouped .upload-material-slot__picker:hover .upload-material-slot__choose,
.is-grouped .upload-material-slot__picker :deep(.el-upload:focus-visible) .upload-material-slot__choose {
  color: #0f766e;
  border-color: #22b3a2;
  background: #f0fdfa;
}
.is-grouped .upload-material-slot__list,
.is-grouped .upload-material-slot__notice,
.is-grouped .upload-material-slot__overflow-tip,
.is-grouped .upload-material-slot__context,
.is-grouped .upload-material-slot__error {
  grid-column: 1 / -1;
  min-width: 0;
  overflow-wrap: anywhere;
}
.is-grouped .upload-material-slot__context {
  margin: 4px 0 0;
  color: #64748b;
  font-size: 11px;
  line-height: 16px;
}
.is-grouped .upload-material-slot__list {
  width: 100%;
  padding-top: 0;
  margin-top: 8px;
  border: 0;
  box-sizing: border-box;
}
.is-grouped .upload-material-slot__row {
  min-width: 0;
  min-height: 32px;
  border: 1px solid #e2e8f0;
  background: #fff;
}
.is-prototype.is-stacked { align-items: stretch; flex-direction: column; gap: 8px; min-height: 150px; padding: 12px; border-right: 1px solid #e2e8f0; }
.is-prototype.is-stacked + .is-prototype.is-stacked { border-top: 0; }
.is-prototype.is-stacked .upload-material-slot__header { flex: 0 0 auto; justify-content: center; min-height: 20px; margin: 0; text-align: center; }
.is-prototype.is-stacked .upload-material-slot__title { text-align: center; }
.is-prototype.is-stacked .upload-material-slot__body { display: flex; flex: 0 0 auto; align-items: center; flex-direction: column; gap: 8px; padding: 12px; border: 1px dashed #cbd5e1; border-radius: 10px; background: rgb(248 250 252 / 60%); transition: border-color .2s, background-color .2s; }
.is-prototype.is-stacked .upload-material-slot__body:hover { border-color: #22b3a2; background: rgb(235 249 247 / 25%); }
.is-prototype.is-stacked .upload-material-slot__meta { display: none; }
.is-prototype.is-stacked .upload-material-slot__picker,
.is-prototype.is-stacked .upload-material-slot__picker :deep(.el-upload),
.is-prototype.is-stacked .upload-material-slot__picker :deep(.el-upload-dragger) { width: 100%; }
.is-prototype.is-stacked .upload-material-slot__picker :deep(.el-upload-dragger) { min-height: 34px; padding: 0; border: 0; background: transparent; }
.is-prototype.is-stacked .upload-material-slot__prototype-picker { flex-direction: column; gap: 8px; }
.is-prototype.is-stacked .upload-material-slot__list { width: 100%; padding-top: 8px; margin: 0; border-top: 1px solid #e2e8f0; }
.is-prototype.is-stacked .upload-material-slot__row { justify-content: center; width: 100%; }
.is-prototype.is-stacked .upload-material-slot__file-name { flex: 0 1 auto; text-align: center; }
.is-prototype.is-stacked .upload-material-slot__error { justify-content: center; margin-top: 0; text-align: center; }
</style>
<style src="./uploadMaterialLayout.css"></style>
