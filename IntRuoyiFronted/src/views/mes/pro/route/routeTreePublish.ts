import { h, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ProRouteApi, type ProRouteVersionVO } from '@/api/mes/pro/route'
import { RouteTreeApi } from '@/api/mes/pro/route/tree'
import RouteTreePublishPreview from './RouteTreePublishPreview.vue'
import RoutePublishConfirm from './RoutePublishConfirm.vue'

export const submitRouteVersionWithTreeReview = async (version: ProRouteVersionVO) => {
  const route = await ProRouteApi.getRoute(version.routeId)
  if (route.nodeType !== 'GROUP') {
    await ElMessageBox.confirm(
      () => h(RoutePublishConfirm, { name: route.name, versionNo: version.versionNo }),
      '发布工艺流程', {
        customClass: 'route-publish-confirm',
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        closeOnClickModal: false
      }
    )
    return ProRouteApi.submitAndPublishRouteCandidateVersion({ id: version.id })
  }
  const preview = await RouteTreeApi.preview(version.id)
  const reason = ref('')
  await ElMessageBox({
    title: `${preview.groupName} · 发布差异确认`,
    message: () => h(RouteTreePublishPreview, {
      preview, reason: reason.value, 'onUpdate:reason': (value: string) => { reason.value = value }
    }),
    customClass: 'route-tree-publish-message',
    showCancelButton: true,
    confirmButtonText: '确认覆盖并提交发布',
    showConfirmButton: !preview.blockers.length,
    cancelButtonText: '返回修改',
    closeOnClickModal: false,
    beforeClose: (action, _instance, done) => {
      if (action === 'confirm') {
        if (preview.blockers.length) { ElMessage.error('请先处理全部下属流程的冲突'); return }
        if (!reason.value.trim()) { ElMessage.error('请填写变更原因'); return }
      }
      done()
    }
  })
  return RouteTreeApi.submit({ id: version.id, fingerprint: preview.fingerprint, reason: reason.value.trim() })
}
