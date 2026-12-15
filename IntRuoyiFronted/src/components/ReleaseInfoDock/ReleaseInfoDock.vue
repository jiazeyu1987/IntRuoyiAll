<script lang="ts" setup>
import { computed, onMounted, ref } from 'vue'
import { readReleaseInfo, type ReleaseInfo } from './releaseInfo'

const props = defineProps<{ collapsed: boolean }>()
const isDevelopment = import.meta.env.DEV
const releaseInfo = ref<ReleaseInfo | null>(null)
const loadError = ref('')
const dialogVisible = ref(false)
const activeTab = ref('changes')
const androidAppVersion = '2026-12-10-17-44-36'
const androidApkFilename = `IntRuoyi-${androidAppVersion}-debug.apk`
const androidApkUrl = `http://172.30.30.57:9000/yudao/downloads/android/${androidApkFilename}`

const currentReleaseTag = computed(() => releaseInfo.value?.releaseTag?.trim() || '')
const statusText = computed(() =>
  isDevelopment
    ? '本地开发'
    : currentReleaseTag.value
      ? `版本 ${currentReleaseTag.value.slice(0, 10)}`
      : (loadError.value ? '版本信息读取失败' : '正在读取版本')
)
const message = useMessage()
const copyVersion = async (value: string) => {
  try {
    await navigator.clipboard.writeText(value)
    message.success('已复制')
  } catch (error) {
    console.error('复制版本信息失败', error)
    message.error('复制失败，请手动选择文本复制')
  }
}
const refreshPage = () => window.location.reload()
const gitChangeItems = computed(() => {
  return (releaseInfo.value?.changeSet?.gitChanges || []).slice(0, 10)
})

const loadReleaseInfo = async () => {
  let response: Response
  try {
    response = await fetch(`${import.meta.env.BASE_URL}release-info.json`, { cache: 'no-store' })
  } catch (error) {
    console.error('Release metadata network request failed', error)
    throw new Error('无法连接版本信息服务，请检查网络连接后刷新页面。')
  }
  releaseInfo.value = await readReleaseInfo(response)
}

onMounted(async () => {
  if (isDevelopment) return
  try {
    await loadReleaseInfo()
  } catch (error) {
    loadError.value = error instanceof Error ? error.message : String(error)
  }
})
</script>

<template>
  <div class="release-info-dock" data-testid="release-info-dock">
    <button
      v-if="!props.collapsed"
      class="release-info-dock__version"
      :class="{ 'is-error': !isDevelopment && !currentReleaseTag }"
      type="button"
      @click="dialogVisible = true"
    >
      {{ statusText }}
    </button>
    <button
      class="release-info-dock__refresh"
      type="button"
      aria-label="刷新页面"
      title="刷新页面"
      @click="refreshPage"
    >
      <Icon icon="ep:refresh" :size="16" />
    </button>
  </div>

  <ElDialog v-model="dialogVisible" title="版本变更说明" width="560px" append-to-body>
    <ElTabs v-model="activeTab">
      <ElTabPane label="版本变更" name="changes">
        <p v-if="isDevelopment">当前为本地开发环境，运行工作区源码，尚未构建发布包。</p>
        <div v-else-if="releaseInfo" class="release-info-dialog">
          <section class="release-info-dialog__section">
            <p
              >完整发布号：<el-text tag="code">{{ releaseInfo.releaseTag }}</el-text
              ><el-button text @click="copyVersion(releaseInfo.releaseTag)"
                >复制发布号</el-button
              ></p
            >
            <p v-if="!releaseInfo.sourceRepos?.length">源码仓库：未提供</p>
            <p v-for="repo in releaseInfo.sourceRepos" :key="`${repo.name}:${repo.pathRole}`">
              {{ repo.name }}（{{ repo.pathRole }}）源码提交：{{ repo.commit || '未提供' }}
              <el-button v-if="repo.commit" text @click="copyVersion(repo.commit)"
                >复制提交号</el-button
              >
            </p>
            <h3>版本变化（最多 10 条）</h3>
            <ul v-if="gitChangeItems.length">
              <li v-for="item in gitChangeItems" :key="item">{{ item }}</li>
            </ul>
            <p v-else>版本变化说明未生成</p>
          </section>
        </div>
        <div v-else class="release-info-dialog__error">
          版本信息读取失败：{{ loadError || '版本信息尚未取得，请刷新页面后重试' }}
        </div>
      </ElTabPane>
      <ElTabPane label="安卓App" name="android">
        <div class="android-app-download">
          <a
            class="android-app-download__button"
            :href="androidApkUrl"
            :download="androidApkFilename"
          >
            下载 APK
          </a>
          <p class="android-app-download__version">版本：{{ androidAppVersion }}</p>
        </div>
      </ElTabPane>
    </ElTabs>
  </ElDialog>
</template>

<style lang="scss" scoped>
.release-info-dock {
  display: flex;
  flex-wrap: nowrap;
  align-items: center;
  justify-content: center;
  gap: 4px;
  box-sizing: border-box;
  width: 100%;
  min-height: 42px;
  padding: 7px 8px;
  color: var(--left-menu-text-color);
  background: var(--left-menu-bg-color);
}

.release-info-dock__version,
.release-info-dock__refresh {
  box-sizing: border-box;
  height: var(--el-component-size);
  max-width: 100%;
  padding: 0 6px;
  overflow: hidden;
  font-family: inherit;
  font-size: var(--el-font-size-base);
  font-variant-numeric: tabular-nums;
  line-height: 18px;
  color: #1677ff;
  cursor: pointer;
  text-overflow: ellipsis;
  white-space: nowrap;
  background: #eef6ff;
  border: 1px solid #cfe5ff;
  border-radius: 5px;
}

.release-info-dock__version {
  flex: 1 1 auto;
  min-width: 0;
}

.release-info-dock__refresh {
  display: inline-flex;
  flex: 0 0 32px;
  align-items: center;
  justify-content: center;
  width: 32px;
  padding: 0;
}

.release-info-dock__version.is-error {
  color: #c2410c;
  background: #fff7ed;
  border-color: #fed7aa;
}

.release-info-dock__version:hover,
.release-info-dock__version:focus-visible,
.release-info-dock__refresh:hover,
.release-info-dock__refresh:focus-visible {
  border-color: #1677ff;
  outline: none;
}

.release-info-dialog {
  display: flex;
  flex-direction: column;
  gap: 14px;
  color: #263247;
}

.release-info-dialog__section {
  padding-top: 0;
}

.release-info-dialog__section h3 {
  margin: 0 0 8px;
  font-size: 14px;
  font-weight: 600;
  color: #172033;
}

.release-info-dialog__section p,
.release-info-dialog__section ul {
  margin: 0;
}

.release-info-dialog__section ul {
  padding-left: 18px;
}

.release-info-dialog__section li {
  margin: 4px 0;
  overflow-wrap: anywhere;
}

.release-info-dialog__error {
  color: #c2410c;
  overflow-wrap: anywhere;
}

.android-app-download {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
  padding: 36px 0;
}

.android-app-download__button {
  display: flex;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  width: 100%;
  max-width: 360px;
  min-height: 72px;
  font-size: 24px;
  font-weight: 600;
  color: var(--el-color-white);
  text-decoration: none;
  background: var(--el-color-primary);
  border-radius: var(--el-border-radius-base);

  &:hover {
    background: var(--el-color-primary-light-3);
  }

  &:focus-visible {
    outline: 2px solid var(--el-color-primary);
    outline-offset: 3px;
  }
}

.android-app-download__version {
  margin: 0;
  color: var(--el-text-color-secondary);
}

@media (max-width: 640px) {
  .release-info-dock {
    padding: 7px 6px;
  }
}
</style>
