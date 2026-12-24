<!-- MES 过程检验单（IPQC）列表 -->
<template>
  <doc-alert title="【质量】过程检验（IPQC）" url="https://doc.iocoder.cn/mes/qc/ipqc/" />

  <ContentWrap>
    <!-- 搜索工作栏 -->
    <el-form
      class="-mb-15px"
      :model="queryParams"
      ref="queryFormRef"
      :inline="true"
      label-width="100px"
    >
      <el-form-item label="检验单编号" prop="code">
        <el-input
          v-model="queryParams.code"
          placeholder="请输入检验单编号"
          clearable
          @keyup.enter="handleQuery"
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="检验类型" prop="type">
        <el-select
          v-model="queryParams.type"
          placeholder="请选择检验类型"
          clearable
          class="!w-240px"
        >
          <el-option
            v-for="dict in getIntDictOptions(DICT_TYPE.MES_IPQC_TYPE)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="生产订单" prop="workOrderId">
        <ProWorkOrderSelect
          v-model="queryParams.workOrderId"
          placeholder="请选择生产订单"
          clearable
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="产品物料" prop="itemId">
        <MdItemSelect
          v-model="queryParams.itemId"
          placeholder="请选择产品物料"
          clearable
          class="!w-240px"
        />
      </el-form-item>
      <el-form-item label="检测结果" prop="checkResult">
        <el-select
          v-model="queryParams.checkResult"
          placeholder="请选择检测结果"
          clearable
          class="!w-240px"
        >
          <el-option
            v-for="dict in getIntDictOptions(DICT_TYPE.MES_QC_CHECK_RESULT)"
            :key="dict.value"
            :label="dict.label"
            :value="dict.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button @click="handleQuery"><Icon icon="ep:search" class="mr-5px" /> 搜索</el-button>
        <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" /> 重置</el-button>
        <el-button
          type="primary"
          plain
          @click="openForm('create')"
          v-hasPermi="['mes:qc-ipqc:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" /> 新增
        </el-button>
        <el-button
          type="success"
          plain
          @click="handleExport"
          :loading="exportLoading"
          v-hasPermi="['mes:qc-ipqc:export']"
        >
          <Icon icon="ep:download" class="mr-5px" /> 导出
        </el-button>
      </el-form-item>
    </el-form>
  </ContentWrap>

  <!-- 列表 -->
  <ContentWrap>
    <el-table v-loading="loading" :data="list" :stripe="true" :show-overflow-tooltip="true">
      <el-table-column label="检验单编号" align="center" prop="code" width="160">
        <template #default="scope">
          <el-link v-if="checkPermi(['mes:qc-ipqc:query'])" type="primary" @click="openForm('detail', scope.row.id)">
            {{ scope.row.code }}
          </el-link>
          <span v-else>{{ scope.row.code }}</span>
        </template>
      </el-table-column>
      <el-table-column label="检验单名称" align="center" prop="name" min-width="180" />
      <el-table-column label="检验类型" align="center" prop="type" width="120">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.MES_IPQC_TYPE" :value="scope.row.type" />
        </template>
      </el-table-column>
      <el-table-column label="生产订单编号" align="center" prop="workOrderCode" width="140" ><template #default="{ row }"><WorkOrderCodeLink :code="row.workOrderCode" :work-order-id="row.workOrderId" /></template></el-table-column>
      <el-table-column label="产品物料编码" align="center" prop="itemCode" width="130"><template #default="{ row }"><MaterialCodeLink :code="row.itemCode" /></template></el-table-column>
      <el-table-column label="产品物料名称" align="center" prop="itemName" min-width="150" />
      <el-table-column label="规格型号" align="center" prop="itemSpecification" width="130" />
      <el-table-column label="单位" align="center" prop="unitName" width="80" />
      <el-table-column label="检测数量" align="center" :formatter="decimalColumn" prop="checkQuantity" width="100" />
      <el-table-column label="检测结果" align="center" prop="checkResult" width="110">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.MES_QC_CHECK_RESULT" :value="scope.row.checkResult" />
        </template>
      </el-table-column>
      <el-table-column
        label="检测日期"
        align="center"
        prop="inspectDate"
        :formatter="dateFormatter2"
        width="180px"
      />
      <el-table-column label="检测人员" align="center" prop="inspectorNickname" width="100" />
      <el-table-column label="单据状态" align="center" prop="status" width="100">
        <template #default="scope">
          <dict-tag :type="DICT_TYPE.MES_ORDER_STATUS" :value="scope.row.status" />
        </template>
      </el-table-column>
      <el-table-column label="操作" align="center" width="180" fixed="right">
        <template #default="scope">
          <el-button
            link
            type="primary"
            @click="openForm('update', scope.row.id)"
            v-hasPermi="['mes:qc-ipqc:update']"
            v-if="scope.row.status === MesQcStatusEnum.DRAFT"
          >
            编辑
          </el-button>
          <el-button
            link
            type="danger"
            @click="handleDelete(scope.row.id)"
            v-hasPermi="['mes:qc-ipqc:delete']"
            v-if="scope.row.status === MesQcStatusEnum.DRAFT"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <!-- 分页 -->
    <Pagination
      :total="total"
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />
  </ContentWrap>

  <!-- 表单弹窗：添加/修改 -->
  <IpqcForm ref="formRef" @success="getList" />
</template>

<script setup lang="ts">
import { decimalColumn } from '@/utils/decimalDisplay'
import { checkPermi } from '@/utils/permission'
import MaterialCodeLink from '@/components/MaterialCodeLink.vue'
import WorkOrderCodeLink from '@/components/WorkOrderCodeLink.vue'
import { isSearchFormInputEmpty } from '@/utils/search'
import { dateFormatter2 } from '@/utils/formatTime'
import download from '@/utils/download'
import { QcIpqcApi, QcIpqcVO } from '@/api/mes/qc/ipqc'
import IpqcForm from './IpqcForm.vue'
import { DICT_TYPE, getIntDictOptions } from '@/utils/dict'
import ProWorkOrderSelect from '@/views/mes/pro/workorder/components/ProWorkOrderSelect.vue'
import MdItemSelect from '@/views/mes/md/item/components/MdItemSelect.vue'
import { MesQcStatusEnum } from '@/views/mes/utils/constants'

defineOptions({ name: 'MesQcIpqc' })

const message = useMessage()
const { t } = useI18n()

const loading = ref(true)
const list = ref<QcIpqcVO[]>([])
const total = ref(0)
const queryParams = reactive({
  pageNo: 1,
  pageSize: 10,
  code: undefined as string | undefined,
  type: undefined,
  workOrderId: undefined,
  itemId: undefined,
  checkResult: undefined
})
const queryFormRef = ref()
const exportLoading = ref(false)

let listRequestSerial = 0
const listRouteSignature = () => JSON.stringify([codeLinkRoute.path, codeLinkRoute.query.code, codeLinkRoute.query.codeLinkVisit])

/** 查询列表 */
const getList = async () => {
  const serial = ++listRequestSerial
  const signature = listRouteSignature()
  const isCurrent = () => serial === listRequestSerial && signature === listRouteSignature()
  loading.value = true
  try {
    const data = await QcIpqcApi.getIpqcPage({ ...queryParams })
    if (!isCurrent()) return
    list.value = data.list
    total.value = data.total
  } finally {
    if (isCurrent()) loading.value = false
  }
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

/** 添加/修改操作 */
const formRef = ref()
const openForm = (type: string, id?: number) => {
  formRef.value.open(type, id)
}

/** 删除按钮操作 */
const handleDelete = async (id: number) => {
  try {
    await message.delConfirm()
    await QcIpqcApi.deleteIpqc(id)
    message.success(t('common.delSuccess'))
    await getList()
  } catch {}
}

/** 导出按钮操作 */
const handleExport = async () => {
  try {
    await message.exportConfirm()
    exportLoading.value = true
    const data = await QcIpqcApi.exportIpqc(queryParams)
    download.excel(data, '过程检验单.xls')
  } catch {
  } finally {
    exportLoading.value = false
  }
}

/** 初始化 **/
const codeLinkRoute = useRoute()
watch(
  () => [codeLinkRoute.path, codeLinkRoute.query.code, codeLinkRoute.query.codeLinkVisit],
  () => {
    if (codeLinkRoute.path !== '/mes/qc/ipqc') { listRequestSerial++; loading.value = false; return }
    const code = typeof codeLinkRoute.query.code === 'string' ? codeLinkRoute.query.code.trim() : ''
    if (code) {
      Object.keys(queryParams).forEach((key) => {
        if (key !== 'pageNo' && key !== 'pageSize') (queryParams as Record<string, unknown>)[key] = undefined
      })
      queryParams.code = code
      queryParams.pageNo = 1
    }
    getList()
  },
  { immediate: true }
)
</script>
