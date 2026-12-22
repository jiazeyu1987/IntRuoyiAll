<template>
  <div class="optional-ce-materials">
    <label>可选附件类别</label>
    <el-select v-model="selected" multiple placeholder="按需选择 DOC、说明书、其他" @update:model-value="changeSelection">
      <el-option v-for="item in categories" :key="item.key" :value="item.key" :label="item.label" />
    </el-select>
    <UploadMaterialSlot v-for="item in visibleCategories" :key="item.key" :model-value="files(item.key)"
      :title="item.label" hint="选传，支持多个文件" @update:model-value="updateFiles(item.key, $event)" />
  </div>
</template>
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { UploadUserFile } from 'element-plus'
import UploadMaterialSlot from './UploadMaterialSlot.vue'
const doc = defineModel<UploadUserFile[]>('doc', { required: true })
const ifu = defineModel<UploadUserFile[]>('ifu', { required: true })
const other = defineModel<UploadUserFile[]>('other', { required: true })
type Category = 'doc' | 'ifu' | 'other'
const categories: Array<{ key: Category; label: string }> = [{ key: 'doc', label: 'DOC' }, { key: 'ifu', label: '说明书' }, { key: 'other', label: '其他' }]
const selected = ref<Category[]>([])
const files = (key: Category) => ({ doc, ifu, other })[key].value
const updateFiles = (key: Category, value: UploadUserFile[]) => { ({ doc, ifu, other })[key].value = value }
// A category containing files stays selected until the user explicitly removes those files.
const changeSelection = (value: Category[]) => {
  selected.value = categories.filter(item => value.includes(item.key) || files(item.key).length > 0).map(item => item.key)
}
watch(() => [doc.value.length, ifu.value.length, other.value.length], () => changeSelection(selected.value), { immediate: true })
const visibleCategories = computed(() => categories.filter(item => selected.value.includes(item.key)))
</script>
<style scoped>
.optional-ce-materials { display: grid; gap: 12px; width: 100%; }
</style>
