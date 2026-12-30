<template>
  <doc-alert title="大屏设计器" url="https://doc.iocoder.cn/report/screen/" />

  <div v-if="embedded" class="mb-2 flex items-center gap-4">
    <el-link type="primary" href="/goview/index.html" target="_blank" rel="noopener">
      独立打开大屏设计器
    </el-link>
    <el-link type="primary" href="/report/go-view?market=1">打开 GoView 模板市场</el-link>
  </div>
  <ContentWrap :bodyStyle="{ padding: '0px' }" class="!mb-0">
    <el-alert
      v-if="!goViewUrl"
      title="大屏设计器地址未配置，请配置 VITE_GOVIEW_URL 并启动对应服务。"
      type="error"
      :closable="false"
      show-icon
    />
    <IFrame v-else :src="src" />
  </ContentWrap>
</template>
<script lang="ts" setup>
import { getAccessToken, getRefreshToken } from '@/utils/auth'

defineOptions({ name: 'GoView' })

const embedded = import.meta.env.DEV && import.meta.env.MODE === 'branch-qms'
const goViewUrl = embedded ? '/goview/index.html' : import.meta.env.VITE_GOVIEW_URL?.trim() || ''
const route = useRoute()
const src = computed(() => {
  if (embedded && route.query.market === '1') return goViewUrl + '#/project/template-market'
  if (!goViewUrl || embedded) return goViewUrl
  const url = new URL(goViewUrl)
  url.searchParams.set('accessToken', getAccessToken() || '')
  url.searchParams.set('refreshToken', getRefreshToken() || '')
  return url.toString()
})
</script>
