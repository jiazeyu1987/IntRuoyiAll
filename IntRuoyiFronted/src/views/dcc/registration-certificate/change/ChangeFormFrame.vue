<template>
  <component
    :is="embedded ? InlineFormFrame : ElDialog"
    v-model="visible" :title="title" class="certificate-creation-dialog" modal-class="certificate-creation-overlay"
    width="980px" top="6vh" append-to-body destroy-on-close :close-on-click-modal="!saving"
    :close-on-press-escape="!saving" :show-close="false"
  >
    <template #header>
      <div class="certificate-creation-heading">
        <div class="certificate-creation-title"><h1>{{ title }}</h1><span v-if="ready" class="certificate-creation-badge">{{ certificateType === 'DOMESTIC' ? '国内 · NMPA' : certificateType === 'CE' ? 'CE · EU CE' : 'FDA · US FDA' }}</span></div>
        <button type="button" class="certificate-close" aria-label="关闭" :disabled="saving" @click="visible=false"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M6 18L18 6M6 6l12 12"/></svg></button>
      </div>
      <div v-if="ready" class="certificate-type-bar"><span class="certificate-type-label"><span class="required-mark">*</span>注册证类型</span>
        <div class="certificate-type-tabs" role="tablist" aria-label="注册证类型">
          <button type="button" role="tab" :aria-selected="certificateType === 'DOMESTIC'" :class="{ 'is-active': certificateType === 'DOMESTIC' }" disabled><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.8" d="M9 12l2 2 4-4m5.618-4.016A11.955 11.955 0 0112 2.944a11.955 11.955 0 01-8.618 3.04A12.02 12.02 0 003 9c0 5.591 3.824 10.29 9 11.622 5.176-1.332 9-6.03 9-11.622 0-1.042-.133-2.052-.382-3.016z"/></svg><span>国内</span><small>NMPA</small></button>
          <button type="button" role="tab" :aria-selected="certificateType === 'CE'" :class="{ 'is-active': certificateType === 'CE' }" disabled><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.8" d="M3.055 11H5a2 2 0 012 2v1a2 2 0 002 2 2 2 0 012 2v2.945M8 3.935V5.5A2.5 2.5 0 0010.5 8h.5a2 2 0 012 2 2 2 0 104 0 2 2 0 012-2h1.064M15 20.488V18a2 2 0 012-2h3.064M21 12a9 9 0 11-18 0 9 9 0 0118 0z"/></svg><span>CE</span><small>EU CE</small></button>
          <button type="button" role="tab" :aria-selected="certificateType === 'FDA'" :class="{ 'is-active': certificateType === 'FDA' }" disabled><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="1.8" d="M19 21V5a2 2 0 00-2-2H7a2 2 0 00-2 2v16m14 0h2m-2 0h-5m-9 0H3m2 0h5M9 7h1m-1 4h1m4-4h1m-1 4h1m-5 10v-5a1 1 0 011-1h2a1 1 0 011 1v5m-4 0h4"/></svg><span>FDA</span><small>US FDA</small></button>
        </div>
        <slot name="version"></slot>
      </div>
    </template>
    <div v-loading="loading" element-loading-text="正在加载注册证信息和材料…" class="registration-certificate-upload-body" :aria-busy="loading">
      <slot v-if="ready"></slot>
      <el-empty v-else-if="!loading" description="未能加载注册证信息" />
    </div>
    <template #footer><slot name="footer"></slot></template>
  </component>
</template>
<script setup lang="ts">
import { ElDialog } from 'element-plus'
import InlineFormFrame from '../shared/InlineFormFrame.vue'
import type { CertificateType } from '../shared/facts'
const visible = defineModel<boolean>({ required: true })
defineProps<{ embedded?: boolean; title: string; certificateType: CertificateType; loading: boolean; saving: boolean; ready: boolean }>()
</script>
<style src="../upload/creationForm.css"></style>
<style scoped>
.certificate-type-tabs button:disabled { opacity: 1; cursor: default; }
</style>
