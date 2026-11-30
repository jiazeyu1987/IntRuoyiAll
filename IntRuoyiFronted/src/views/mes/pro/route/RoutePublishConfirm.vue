<template>
  <div class="publish-confirm">
    <div class="publish-confirm__icon" aria-hidden="true">
      <svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
        <path d="M12 16V4m-4 4 4-4 4 4M5 15v4a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-4" />
      </svg>
    </div>
    <div class="publish-confirm__content">
      <p class="publish-confirm__question">确定发布当前工艺流程？</p>
      <div class="publish-confirm__summary">
        <span class="publish-confirm__name">{{ name }}</span>
        <span v-if="versionNo" class="publish-confirm__version">{{ versionNo }}</span>
      </div>
      <p class="publish-confirm__hint">确认后将提交发布，需审批时进入审批流程。</p>
    </div>
  </div>
</template>

<script setup lang="ts">
defineProps<{ name: string; versionNo?: string }>()
</script>

<style scoped>
.publish-confirm { display: flex; align-items: flex-start; gap: 16px; }
.publish-confirm__icon { display: flex; flex-shrink: 0; align-items: center; justify-content: center; width: 48px; height: 48px; border-radius: 14px; color: var(--el-color-primary); background: var(--el-color-primary-light-9); }
.publish-confirm__content { flex: 1; min-width: 0; }
.publish-confirm__question { margin: 0 0 14px; color: var(--el-text-color-primary); font-size: 16px; font-weight: 600; line-height: 24px; }
.publish-confirm__summary { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; padding: 12px 14px; border: 1px solid var(--el-border-color-lighter); border-radius: 8px; background: var(--el-fill-color-light); }
.publish-confirm__name { min-width: 0; overflow-wrap: anywhere; color: var(--el-text-color-primary); line-height: 22px; }
.publish-confirm__version { flex-shrink: 0; padding: 0 8px; border-radius: 4px; color: var(--el-color-primary); background: var(--el-color-primary-light-9); font-size: 12px; line-height: 22px; }
.publish-confirm__hint { margin: 12px 0 0; color: var(--el-text-color-secondary); font-size: 13px; line-height: 22px; }
</style>

<style>
.el-message-box.route-publish-confirm { box-sizing: border-box; width: 480px; max-width: calc(100vw - 32px); padding: 24px; border-radius: 16px; }
.route-publish-confirm .el-message-box__header { padding: 0 28px 20px 0; }
.route-publish-confirm .el-message-box__title { font-size: 18px; font-weight: 600; }
.route-publish-confirm .el-message-box__headerbtn { top: 20px; right: 20px; }
.route-publish-confirm .el-message-box__content { padding: 0; }
.route-publish-confirm .el-message-box__message { width: 100%; min-width: 0; }
.route-publish-confirm .el-message-box__btns { gap: 12px; padding-top: 24px; }
.route-publish-confirm .el-message-box__btns .el-button { min-width: 88px; height: 36px; margin: 0; border-radius: 8px; }
@media (max-width: 480px) {
  .el-message-box.route-publish-confirm { padding: 20px; }
  .route-publish-confirm .publish-confirm { gap: 12px; }
  .route-publish-confirm .publish-confirm__icon { width: 40px; height: 40px; }
}
</style>
