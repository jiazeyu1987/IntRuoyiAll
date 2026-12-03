<template>
  <Dialog v-model="dialogVisible" title="详情" width="800">
    <el-descriptions :column="1" border>
      <el-descriptions-item label="日志编号" min-width="120">
        {{ detailData.id }}
      </el-descriptions-item>
      <el-descriptions-item label="登录类型">
        <dict-tag :type="DICT_TYPE.SYSTEM_LOGIN_TYPE" :value="detailData.logType" />
      </el-descriptions-item>
      <el-descriptions-item label="用户账号">
        {{ detailData.username }}
      </el-descriptions-item>
      <el-descriptions-item label="来源 IP">
        {{ detailData.userIp }}
      </el-descriptions-item>
      <el-descriptions-item label="操作系统">
        {{ detailData.operatingSystem }}
      </el-descriptions-item>
      <el-descriptions-item label="浏览器">
        {{ detailData.browserName }}
      </el-descriptions-item>
      <el-descriptions-item label="浏览器版本">
        {{ detailData.browserVersion }}
      </el-descriptions-item>
      <el-descriptions-item label="原始浏览器信息">
        <span class="break-all">{{ detailData.userAgent }}</span>
      </el-descriptions-item>
      <el-descriptions-item label="登录结果">
        <dict-tag :type="DICT_TYPE.SYSTEM_LOGIN_RESULT" :value="detailData.result" />
      </el-descriptions-item>
      <el-descriptions-item label="登录日期">
        {{ formatDate(detailData.createTime) }}
      </el-descriptions-item>
    </el-descriptions>
    <el-alert
      class="mt-12px"
      title="系统和浏览器信息来自登录时浏览器的上报，仅供参考；Windows 不区分 10 和 11，无法识别的项目显示“未知”。"
      type="info"
      :closable="false"
    />
  </Dialog>
</template>
<script lang="ts" setup>
import { DICT_TYPE } from '@/utils/dict'
import { formatDate } from '@/utils/formatTime'
import * as LoginLogApi from '@/api/system/loginLog'

defineOptions({ name: 'SystemLoginLogDetail' })

const dialogVisible = ref(false) // 弹窗的是否展示
const detailLoading = ref(false) // 表单的加载中
const detailData = ref({} as LoginLogApi.LoginLogVO) // 详情数据

/** 打开弹窗 */
const open = async (data: LoginLogApi.LoginLogVO) => {
  dialogVisible.value = true
  // 设置数据
  detailLoading.value = true
  try {
    detailData.value = data
  } finally {
    detailLoading.value = false
  }
}
defineExpose({ open }) // 提供 open 方法，用于打开弹窗
</script>
