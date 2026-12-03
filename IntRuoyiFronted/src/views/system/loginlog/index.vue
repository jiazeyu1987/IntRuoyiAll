<template>


  <ContentWrap>
    <UnifiedListTemplate
      @query="handleQuery"
      @reset="resetQuery"
      table-key="system.loginLog.main"
      :query-model="queryParams"
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
      server-filter
      :server-filter-query="getList"



      :columns="listFilterColumns0"
      :show-column-settings="false"
      :column-filter-definitions="listColumnFilterDefinitions0"
    >
      <template #filters>
        <el-form
          class="-mb-15px"
          :model="queryParams"
          ref="queryFormRef"
          :inline="true"
          label-width="68px"
        >
          <el-form-item label="用户账号" prop="username">
            <el-input
              v-model="queryParams.username"
              placeholder="请输入用户账号"
              clearable
              @keyup.enter="handleQuery"
              class="!w-240px"
            />
          </el-form-item>
          <el-form-item label="来源 IP" prop="userIp">
            <el-input
              v-model="queryParams.userIp"
              placeholder="请输入来源 IP"
              clearable
              @keyup.enter="handleQuery"
              class="!w-240px"
            />
          </el-form-item>
          <el-form-item label="登录日期" prop="createTime">
            <el-date-picker
              v-model="queryParams.createTime"
              value-format="YYYY-MM-DD HH:mm:ss"
              type="daterange"
              start-placeholder="开始日期"
              end-placeholder="结束日期"
              :default-time="[new Date('1 00:00:00'), new Date('1 23:59:59')]"
              class="!w-240px"
            />
          </el-form-item>
        </el-form>
      </template>
      <template #actions>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['system:login-log:export']"
        >
          <Icon icon="ep:download" class="mr-5px" />
          导出
        </el-button>
      </template>
      <template #table="{ resolveRows }">
        <el-table stripe border v-loading="loading" :data="resolveRows(list)">
          <el-table-column label="日志编号" align="center" prop="id" />
          <el-table-column label="登录类型" align="center" prop="logType">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.SYSTEM_LOGIN_TYPE" :value="scope.row.logType" />
            </template>
          </el-table-column>
          <el-table-column label="用户账号" align="center" prop="username" width="180" />
          <el-table-column label="来源 IP" align="center" prop="userIp" width="180" />
          <el-table-column label="操作系统" align="center" prop="operatingSystem" min-width="130" />
          <el-table-column label="浏览器" align="center" prop="browserName" min-width="120" />
          <el-table-column label="浏览器版本" align="center" prop="browserVersion" min-width="150" />
          <el-table-column label="登录结果" align="center" prop="result">
            <template #default="scope">
              <dict-tag :type="DICT_TYPE.SYSTEM_LOGIN_RESULT" :value="scope.row.result" />
            </template>
          </el-table-column>
          <el-table-column
            label="登录日期"
            align="center"
            prop="createTime"
            width="180"
            :formatter="dateFormatter"
          />
          <el-table-column label="操作" align="center">
            <template #default="scope">
              <el-button
                link
                type="primary"
                @click="openDetail(scope.row)"
                v-hasPermi="['system:login-log:query']"
              >
                详情
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <!-- 分页 -->
      </template>
    </UnifiedListTemplate>
</ContentWrap>

  <!-- 表单弹窗：详情 -->
  <LoginLogDetail ref="detailRef" />
</template>
<script lang="ts" setup>
import { useLatestListRequest } from '@/hooks/web/useServerListFilter'
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'
import { getDictOptions as listColumnDictOptions } from '@/utils/dict'

import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import { isSearchFormInputEmpty } from '@/utils/search'
import { DICT_TYPE } from '@/utils/dict'
import { dateFormatter } from '@/utils/formatTime'
import download from '@/utils/download'
import * as LoginLogApi from '@/api/system/loginLog'
import LoginLogDetail from './LoginLogDetail.vue'

defineOptions({ name: 'SystemLoginLog' })

const message = useMessage() // 消息弹窗

const loading = ref(true) // 列表的加载中
const total = ref(0) // 列表的总页数
const list = ref<LoginLogApi.LoginLogVO[]>([]) // 列表的数据
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  username: undefined,
  userIp: undefined,
  createTime: []
})
const queryFormRef = ref() // 搜索的表单
const exportLoading = ref(false) // 导出的加载中

/** 查询列表 */
const listPageRequest = useLatestListRequest()
watch(listPageRequest.loading, value => { loading.value = value }, { flush: 'sync' })
const getList = async () => {
  return await listPageRequest.run(() => LoginLogApi.getLoginLogPage({ ...queryParams }), data => {
    list.value = data.list
    total.value = data.total
  })
}

/** 搜索按钮操作 */
const handleQuery = (skipEmptyReset = false) => {
  if (skipEmptyReset !== true && isSearchFormInputEmpty(queryFormRef, queryParams)) {
    resetQuery()
    return
  }
  queryParams.pageNo = 1
  getList()
}

/** 重置按钮操作 */
const resetQuery = () => {
  queryFormRef.value.resetFields()
  handleQuery(true)
}

/** 详情操作 */
const detailRef = ref()
const openDetail = (data: LoginLogApi.LoginLogVO) => {
  detailRef.value.open(data)
}

/** 导出按钮操作 */
const handleExport = async () => {
  try {
    // 导出的二次确认
    await message.exportConfirm()
    // 发起导出
    exportLoading.value = true
    const data = await LoginLogApi.exportLoginLog(queryParams)
    download.excel(data, '登录日志.xlsx')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
onMounted(() => {
  getList()
})


const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'logType',
    label: '登录类型',
    type: 'select',
    options: listColumnDictOptions(DICT_TYPE.SYSTEM_LOGIN_TYPE)
  },
  {
    key: 'result',
    label: '登录结果',
    type: 'select',
    options: listColumnDictOptions(DICT_TYPE.SYSTEM_LOGIN_RESULT)
  }
])

const listFilterColumns0 = [
  {
    key: 'id',
    label: '日志编号',
    visible: true
  },
  {
    key: 'logType',
    label: '登录类型',
    visible: true
  },
  {
    key: 'username',
    label: '用户账号',
    visible: true
  },
  {
    key: 'userIp',
    label: '来源 IP',
    visible: true
  },
  {
    key: 'operatingSystem',
    label: '操作系统',
    // 由保存的 UA 解析，仅展示，不注册为数据库筛选字段。
    business: false,
    visible: true
  },
  {
    key: 'browserName',
    label: '浏览器',
    business: false,
    visible: true
  },
  {
    key: 'browserVersion',
    label: '浏览器版本',
    business: false,
    visible: true
  },
  {
    key: 'result',
    label: '登录结果',
    visible: true
  },
  {
    key: 'createTime',
    label: '登录日期',
    visible: true
  }
]
</script>
