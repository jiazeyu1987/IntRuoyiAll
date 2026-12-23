<template>
  <div class="optional-ce-materials upload-category">
    <div class="upload-category__heading">
      可选附件类别
      <span class="upload-category__hint">支持多选或拖拽</span>
    </div>
    <div class="upload-category__rows">
      <slot></slot>
      <UploadMaterialSlot
        v-for="item in categories"
        :key="item.key"
        grouped
        :model-value="files(item.key)"
        :title="item.label"
        hint="选传，支持多个文件"
        @update:model-value="updateFiles(item.key, $event)"
      />
    </div>
  </div>
</template>
<script setup lang="ts">
import type { UploadUserFile } from 'element-plus'
import UploadMaterialSlot from './UploadMaterialSlot.vue'
const doc = defineModel<UploadUserFile[]>('doc', { required: true })
const ifu = defineModel<UploadUserFile[]>('ifu', { required: true })
const other = defineModel<UploadUserFile[]>('other', { required: true })
type Category = 'doc' | 'ifu' | 'other'
const categories: Array<{ key: Category; label: string }> = [{ key: 'doc', label: 'DOC' }, { key: 'ifu', label: '说明书' }, { key: 'other', label: '其他' }]
const files = (key: Category) => ({ doc, ifu, other })[key].value
const updateFiles = (key: Category, value: UploadUserFile[]) => { ({ doc, ifu, other })[key].value = value }
</script>
