<template>
  <span class="file-icon" :title="label" role="img" :aria-label="label">
    <img :src="images[kind]" alt="" width="26" height="26" />
    <small v-if="kind === 'text'">TXT</small>
  </span>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import word from './fluent/word.svg?url'
import excel from './fluent/excel.svg?url'
import pdf from './fluent/pdf.svg?url'
import documentIcon from './fluent/document.svg?url'
import { fileIconKind } from './materials'

const props = defineProps<{ fileName?: string }>()
const images = { word, excel, pdf, text: documentIcon, generic: documentIcon }
const kind = computed(() => fileIconKind(props.fileName))
const label = computed(() => ({ word: 'Word 文件', excel: 'Excel 文件', pdf: 'PDF 文件', text: 'TXT 文件', generic: '文件' })[kind.value])
</script>

<style scoped>
.file-icon { position: relative; display: inline-flex; flex: none; vertical-align: middle; }
small { position: absolute; left: 0; bottom: 2px; border-radius: 2px; padding: 1px 2px; color: white; font: bold 8px/1.2 Arial, sans-serif; background: #526879; }
</style>
