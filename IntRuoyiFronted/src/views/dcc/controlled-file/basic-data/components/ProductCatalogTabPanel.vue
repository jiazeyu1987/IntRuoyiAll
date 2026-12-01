<template>
  <ContentWrap class="scheme-d-basic-data-page scheme-d-basic-data-page--dcc-product-catalog">
    <UnifiedListTemplate
      class="dcc-product-catalog-list-template"
      column-popover-class="dcc-product-catalog-columns-popover"
      table-key="dcc.productCatalog.main"
      :query-model="queryParams"
      label-width="76px"
      :filter-definitions="productCatalogQuickFilterDefinitions"
      :quick-filter-state="productCatalogQuickFilter.state"
      :selected-filter-definition="productCatalogQuickFilter.selectedDefinition.value"
      :operator-options="productCatalogQuickFilter.operatorOptions.value"
      :columns="productCatalogColumns"
      :column-saving="productCatalogColumnSaving"
      :total="selectedProductCatalogRows.length"
      single-line-toolbar
      v-model:page="queryParams.pageNo"
      v-model:limit="queryParams.pageSize"
      v-model:sort-state="productCatalogSortState"
      @update:quick-filter-state="productCatalogQuickFilter.updateState"
      @quick-filter-query="productCatalogQuickFilter.applyQuickFilter"
      @column-change="saveProductCatalogColumnConfig"
      @column-reset="resetProductCatalogColumnConfig"
      @sort-change="handleProductCatalogSortChange"
      :filter-rows="selectedProductCatalogRows"
      :column-filter-definitions="listColumnFilterDefinitions0"
    >
      <template #actions>
        <CatalogWorkbookActions @success="getList" />
        <el-button
          class="scheme-d-btn"
          type="primary"
          plain
          data-testid="dcc-project-product-create-open"
          @click="openProjectProductDialog('create')"
          v-hasPermi="['dcc:project-code:create']"
        >
          <Icon icon="ep:plus" class="mr-5px" />
          新建项目代码及产品
        </el-button>
      </template>
      <template #table="{ rows: filteredPageRows, sortColumnAttrs, handleSortChange: handleTemplateSortChange }">
        <div class="dcc-product-catalog-split-layout">
          <aside class="dcc-product-catalog-tree-panel">
            <div class="dcc-product-catalog-tree-title">产品分类</div>
            <el-tree
              v-loading="loading"
              class="dcc-product-catalog-tree"
              :data="treeList"
              :props="{ label: 'label', children: 'children' }"
              node-key="treeNodeId"
              :current-node-key="selectedProductCatalogTreeNode.treeNodeId"
              default-expand-all
              highlight-current
              @node-click="handleProductCatalogTreeNodeClick"
            >
              <template #default="{ data }">
                <span class="dcc-product-catalog-tree-node">
                  <span class="dcc-product-catalog-tree-node__label">{{ data.label }}</span>
                  <span class="dcc-product-catalog-tree-node__count">{{ data.detailCount }}</span>
                </span>
              </template>
            </el-tree>
          </aside>

          <section class="dcc-product-catalog-detail-panel">
            <div class="dcc-product-catalog-detail-summary">
              <span class="dcc-product-catalog-detail-summary__title">
                {{ selectedProductCatalogTreeNode.label }}
              </span>
              <span class="dcc-product-catalog-detail-summary__count">
                {{ selectedProductCatalogRows.length }} 条产品明细
              </span>
            </div>
            <div class="dcc-product-catalog-table-shell">
              <el-table
                v-loading="loading"
                class="dcc-product-catalog-resizable-table"
                data-user-table-column-explicit
                data-user-table-key="dcc.productCatalog.main"
                :data="filteredPageRows || pagedProductCatalogRows"
                height="100%"
                scrollbar-always-on
                border
                :allow-drag-last-column="true"
                :stripe="true"
                :show-overflow-tooltip="true"
                @header-dragend="handleProductCatalogHeaderDragend"
                @sort-change="handleTemplateSortChange"
              >
              <el-table-column
                v-if="isProductCatalogColumnVisible('categoryLevel1')"
                label="产品类别 I"
                prop="categoryLevel1"
                :width="getProductCatalogColumnWidthString('categoryLevel1')"
                :min-width="getProductCatalogColumnMinWidthString('categoryLevel1', 180)"
                v-bind="sortColumnAttrs('categoryLevel1')"
              />
              <el-table-column
                v-if="isProductCatalogColumnVisible('categoryLevel2')"
                label="产品类别 II"
                prop="categoryLevel2"
                :width="getProductCatalogColumnWidthString('categoryLevel2')"
                :min-width="getProductCatalogColumnMinWidthString('categoryLevel2', 180)"
                v-bind="sortColumnAttrs('categoryLevel2')"
              />
              <el-table-column
                v-if="isProductCatalogColumnVisible('productSequence')"
                label="产品序号"
                prop="productSequence"
                :width="getProductCatalogColumnWidthString('productSequence')"
                :min-width="getProductCatalogColumnMinWidthString('productSequence', 100)"
                v-bind="sortColumnAttrs('productSequence')"
              />
              <el-table-column
                v-if="isProductCatalogColumnVisible('product')"
                label="产品"
                prop="product"
                :width="getProductCatalogColumnWidthString('product')"
                :min-width="getProductCatalogColumnMinWidthString('product', 220)"
                v-bind="sortColumnAttrs('product')"
              />
              <el-table-column
                v-if="isProductCatalogColumnVisible('dataSource')"
                label="数据来源"
                prop="dataSource"
                :width="getProductCatalogColumnWidthString('dataSource')"
                :min-width="getProductCatalogColumnMinWidthString('dataSource', 120)"
                v-bind="sortColumnAttrs('dataSource')"
              />
              <el-table-column
                v-if="isProductCatalogColumnVisible('productCode')"
                label="产品编码"
                prop="productCode"
                :width="getProductCatalogColumnWidthString('productCode')"
                :min-width="getProductCatalogColumnMinWidthString('productCode', 120)"
                v-bind="sortColumnAttrs('productCode')"><template #default="{ row }"><ProductCodeLink :code="row.productCode" /></template></el-table-column>
              <el-table-column
                v-if="isProductCatalogColumnVisible('projectName')"
                label="项目名称"
                prop="projectName"
                :width="getProductCatalogColumnWidthString('projectName')"
                :min-width="getProductCatalogColumnMinWidthString('projectName', 180)"
                v-bind="sortColumnAttrs('projectName')"
              />
              <el-table-column
                v-if="isProductCatalogColumnVisible('projectCode')"
                label="项目代码"
                prop="projectCode"
                :width="getProductCatalogColumnWidthString('projectCode')"
                :min-width="getProductCatalogColumnMinWidthString('projectCode', 120)"
                v-bind="sortColumnAttrs('projectCode')"
              >
                <template #default="{ row }">
                  <el-button
                    v-if="row.projectCode && row.projectCodeId"
                    link
                    class="scheme-d-row-action scheme-d-row-action--primary"
                    type="primary"
                    data-testid="dcc-product-catalog-project-code-link"
                    @click="openLinkedProjectCode(row)"
                  >
                    {{ row.projectCode }}
                  </el-button>
                  <span v-else>{{ row.projectCode || '-' }}</span>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isProductCatalogColumnVisible('batchRecordTotalRecognitionJson')"
                label="批记录识别资料"
                prop="batchRecordTotalRecognitionJson"
                :width="getProductCatalogColumnWidthString('batchRecordTotalRecognitionJson', 140)"
              >
                <template #default="{ row }">
                  <el-button
                    v-if="row.batchRecordTotalRecognitionJson"
                    link
                    class="scheme-d-row-action scheme-d-row-action--primary"
                    type="primary"
                    data-testid="dcc-product-catalog-copy-recognition-json"
                    @click="copyProductCatalogBatchRecordTotalRecognitionJson(row)"
                  >
                    复制资料
                  </el-button>
                  <span v-else>-</span>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isProductCatalogColumnVisible('classification')"
                label="分类"
                prop="classification"
                :width="getProductCatalogColumnWidthString('classification')"
                :min-width="getProductCatalogColumnMinWidthString('classification', 120)"
                v-bind="sortColumnAttrs('classification')"
              />
              <el-table-column
                v-if="isProductCatalogColumnVisible('registrationCertificateName')"
                label="注册证名称"
                prop="registrationCertificateName"
                :width="getProductCatalogColumnWidthString('registrationCertificateName')"
                :min-width="
                  getProductCatalogColumnMinWidthString('registrationCertificateName', 220)
                "
                v-bind="sortColumnAttrs('registrationCertificateName')"
              >
                <template #default="{ row }">
                  <div v-if="row.registrationCertificates?.length > 1">
                    <div v-for="certificate in row.registrationCertificates" :key="certificate.certificateId">
                      <el-button v-if="canOpenCertificate(certificate.certificateId)" link type="primary"
                        @click="openLinkedRegistrationCertificate({ ...row, registrationCertificateId: certificate.certificateId })">
                        {{ certificate.certificateName || '-' }}
                      </el-button>
                      <span v-else>{{ certificate.certificateName || '-' }}</span>
                    </div>
                  </div>
                  <template v-else>
                  <el-button
                    v-if="row.registrationCertificateName && row.registrationCertificateId && canOpenCertificate(row.registrationCertificateId)"
                    link
                    class="scheme-d-row-action scheme-d-row-action--primary"
                    type="primary"
                    data-testid="dcc-product-catalog-registration-certificate-link"
                    @click="openLinkedRegistrationCertificate(row)"
                  >
                    {{ row.registrationCertificateName }}
                  </el-button>
                  <span v-else>{{ row.registrationCertificateName || '-' }}</span>
                  </template>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isProductCatalogColumnVisible('registrationCertificateNumber')"
                label="注册证号"
                prop="registrationCertificateNumber"
                :width="getProductCatalogColumnWidthString('registrationCertificateNumber')"
                :min-width="
                  getProductCatalogColumnMinWidthString('registrationCertificateNumber', 180)
                "
                v-bind="sortColumnAttrs('registrationCertificateNumber')"
              >
                <template #default="{ row }">
                  <div v-if="row.registrationCertificates?.length > 1">
                    <div v-for="certificate in row.registrationCertificates" :key="certificate.certificateId">
                      <el-button v-if="canOpenCertificate(certificate.certificateId)" link type="primary"
                        @click="openLinkedRegistrationCertificate({ ...row, registrationCertificateId: certificate.certificateId })">
                        {{ certificate.certificateNumber || '-' }}
                      </el-button>
                      <span v-else>{{ certificate.certificateNumber || '-' }}</span>
                    </div>
                  </div>
                  <template v-else>
                  <el-button
                    v-if="row.registrationCertificateNumber && row.registrationCertificateId && canOpenCertificate(row.registrationCertificateId)"
                    link
                    class="scheme-d-row-action scheme-d-row-action--primary"
                    type="primary"
                    data-testid="dcc-product-catalog-registration-certificate-number-link"
                    @click="openLinkedRegistrationCertificate(row)"
                  >
                    {{ row.registrationCertificateNumber }}
                  </el-button>
                  <span v-else>{{ row.registrationCertificateNumber || '-' }}</span>
                  </template>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isProductCatalogColumnVisible('certificateHolder')"
                label="持证人"
                prop="certificateHolder"
                :width="getProductCatalogColumnWidthString('certificateHolder')"
                :min-width="getProductCatalogColumnMinWidthString('certificateHolder', 160)"
                v-bind="sortColumnAttrs('certificateHolder')"
              />
              <el-table-column
                v-if="isProductCatalogColumnVisible('registrationPlace')"
                label="注册地"
                prop="registrationPlace"
                :width="getProductCatalogColumnWidthString('registrationPlace')"
                :min-width="getProductCatalogColumnMinWidthString('registrationPlace', 120)"
                v-bind="sortColumnAttrs('registrationPlace')"
              />
              <el-table-column
                v-if="isProductCatalogColumnVisible('effectiveDate')"
                label="生效日期"
                prop="effectiveDate"
                :width="getProductCatalogColumnWidthString('effectiveDate', 120)"
                v-bind="sortColumnAttrs('effectiveDate')"
              />
              <el-table-column
                v-if="isProductCatalogColumnVisible('expiryDate')"
                label="有效期至"
                prop="expiryDate"
                :width="getProductCatalogColumnWidthString('expiryDate', 120)"
                v-bind="sortColumnAttrs('expiryDate')"
              />
              <el-table-column
                v-if="isProductCatalogColumnVisible('productStatus')"
                label="产品状态"
                prop="productStatus"
                :width="getProductCatalogColumnWidthString('productStatus', 120)"
                v-bind="sortColumnAttrs('productStatus')"
              >
                <template #default="{ row }">{{ formatProductStatus(row.productStatus) }}</template>
              </el-table-column>
              <el-table-column
                v-if="isProductCatalogColumnVisible('registrationInfoLink')"
                label="注册证信息链接"
                prop="registrationInfoLink"
                :width="getProductCatalogColumnWidthString('registrationInfoLink')"
                :min-width="getProductCatalogColumnMinWidthString('registrationInfoLink', 150)"
                v-bind="sortColumnAttrs('registrationInfoLink')"
              >
                <template #default="{ row }">
                  <el-link
                    v-if="row.registrationInfoLink"
                    :href="row.registrationInfoLink"
                    target="_blank"
                    type="primary"
                  >
                    查看链接
                  </el-link>
                  <span v-else>-</span>
                </template>
              </el-table-column>
              <el-table-column
                v-if="isProductCatalogColumnVisible('remark')"
                label="备注"
                prop="remark"
                :width="getProductCatalogColumnWidthString('remark')"
                :min-width="getProductCatalogColumnMinWidthString('remark', 220)"
                v-bind="sortColumnAttrs('remark')"
              >
                <template #default="{ row }">{{ row.remark || '-' }}</template>
              </el-table-column>
              <el-table-column
                v-if="isProductCatalogColumnVisible('actions')"
                label="操作"
                prop="actions"
                class-name="dcc-product-catalog-actions"
                fixed="right"
                :width="getProductCatalogActionColumnWidthString()"
              >
                <template #default="{ row }">
                  <el-button
                    link
                    class="scheme-d-row-action scheme-d-row-action--primary"
                    type="primary"
                    data-testid="dcc-product-catalog-bind-registration"
                    @click="openBinding(row)"
                    v-hasPermi="['dcc:project-code:update']"
                  >
                    {{ row.registrationCertificateId ? '查看关联' : row.projectCodeId ? '关联注册证' : '绑定' }}
                  </el-button>
                  <el-button
                    link
                    class="scheme-d-row-action scheme-d-row-action--primary"
                    type="primary"
                    @click="openForm('update', row)"
                    v-hasPermi="['dcc:project-code:update']"
                  >
                    编辑
                  </el-button>
                  <el-button
                    link
                    class="scheme-d-row-action scheme-d-row-action--danger"
                    type="danger"
                    @click="handleDelete(row)"
                    v-hasPermi="['dcc:project-code:delete']"
                  >
                    删除
                  </el-button>
                </template>
              </el-table-column>
              </el-table>
            </div>
          </section>
        </div>
      </template>
    </UnifiedListTemplate>
  </ContentWrap>

  <Dialog
    v-model="projectProductDialogVisible"
    class="scheme-d-form-control dcc-product-catalog-dialog"
    :title="projectProductMode === 'records' ? '项目申请与审批' : projectProductResubmitRequestId ? '修改驳回申请后重提' : '新建项目代码及产品'"
    width="980px"
  >
    <el-alert v-if="projectProductError" :title="projectProductError" type="error" :closable="false" class="mb-12px" />
    <el-form
      v-if="projectProductMode === 'create'"
      ref="projectProductFormRef"
      v-loading="projectProductLoading"
      :model="projectProductForm"
      :rules="projectProductRules"
      label-width="96px"
    >
      <el-row :gutter="18">
        <el-col :span="12">
          <el-form-item label="项目名称" prop="projectName">
            <el-input v-model="projectProductForm.projectName" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="项目代码" prop="projectCode">
            <el-input v-model="projectProductForm.projectCode" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="项目负责人" prop="projectLeaderUserId">
            <UserSelectV2 v-model="projectProductForm.projectLeaderUserId" placeholder="选择系统账号" :clearable="false" :user-options="projectLeaderUsers" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="产品编码" prop="productCode">
            <el-input v-model="projectProductForm.productCode" /><ProductCodeLink :code="projectProductForm.productCode" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="产品名称" prop="productName">
            <el-input v-model="projectProductForm.productName" />
          </el-form-item>
        </el-col>
        <el-col :span="12">
          <el-form-item label="分类" prop="classification">
            <el-select v-model="projectProductForm.classification" class="!w-100%">
              <el-option label="一类" value="一类" />
              <el-option label="二类" value="二类" />
              <el-option label="三类" value="三类" />
            </el-select>
          </el-form-item>
        </el-col>
        <el-col :span="24">
          <el-form-item label="目录模板" prop="folderTemplateId">
            <el-select v-model="projectProductForm.folderTemplateId" placeholder="选择启用模板">
              <el-option v-for="item in folderTemplates.filter(row => row.active)" :key="item.id" :value="item.id" :label="item.name" />
            </el-select>
            <el-button v-hasPermi="['dcc:project-code:update']" link type="primary" @click="folderLibraryRef?.open()">文件夹模板库</el-button>
          </el-form-item>
          <el-tree v-if="selectedFolderPreview.length" :data="selectedFolderPreview" :props="{ label: 'name' }" default-expand-all class="mb-12px" />
          <el-alert v-if="projectProductRejectReason" :title="'原申请驳回原因：' + projectProductRejectReason" type="warning" :closable="false" class="mb-12px" />
          <ProjectAttributesFields v-model="projectProductForm.defaultAttributes" />
          <el-form-item v-if="projectProductResubmitRequestId" label="本次审核方式">
            <span v-if="reviewerConfiguration">{{ reviewerConfiguration.roleName }}，单环节由任一当前合格角色成员审批（{{ reviewerConfiguration.candidates.length }} 名候选）</span>
            <span v-else>项目审核员角色尚未就绪，请检查角色及成员权限</span>
          </el-form-item>
          <el-form-item v-if="!projectProductResubmitRequestId" label="新建原因" prop="creationReason" required>
            <el-input v-model="projectProductForm.creationReason" type="textarea" maxlength="500" placeholder="请填写本次新建项目及产品的原因" />
          </el-form-item>
          <el-form-item v-if="projectProductResubmitRequestId" label="重提说明" prop="resubmissionReason" required>
            <el-input v-model="projectProductForm.resubmissionReason" type="textarea" maxlength="500" placeholder="请说明已按驳回意见修改的内容" />
          </el-form-item>
          <el-form-item label="备注" prop="remark">
            <el-input v-model="projectProductForm.remark" type="textarea" :rows="2" />
          </el-form-item>
        </el-col>
      </el-row>
    </el-form>
    <template v-if="projectProductMode === 'create'">
      <el-divider />
      <div class="mb-8px flex items-center justify-between">
        <span class="font-600">申请与审批记录</span>
        <el-button link type="primary" :loading="projectProductRequestsLoading" @click="loadProjectProductRequests">
          刷新
        </el-button>
      </div>
    </template>
    <el-table
      v-loading="projectProductRequestsLoading"
      :data="projectProductRequests"
      row-key="id"
      :expand-row-keys="projectProductExpandedRequestIds"
      max-height="260"
      border
      size="small"
    >
      <el-table-column type="expand">
        <template #default="{ row }">
          <el-descriptions :column="2" border>
            <el-descriptions-item label="项目负责人">{{ row.projectLeader || '历史未记录' }}</el-descriptions-item>
            <el-descriptions-item label="目录模板">{{ row.folderTemplateId ? (folderTemplates.find(item => String(item.id) === String(row.folderTemplateId))?.name || '模板名称未能读取') : '历史未记录' }}</el-descriptions-item>
            <el-descriptions-item label="驳回原因">{{ row.rejectReason || '-' }}</el-descriptions-item>
            <el-descriptions-item label="审批方式"><span v-if="row.reviewContract === 'DIRECT_CREATE_V1'">直接创建，无需审核</span><span v-else-if="row.reviewContract === 'ROLE_SINGLE_REVIEW_V1'">项目审核员：任一合格成员审批</span><span v-else>{{ row.configuredReviewerNickname || '历史未记录' }}<span v-if="row.configuredReviewerUsername">（{{ row.configuredReviewerUsername }}）</span>；原审核、批准两环节</span></el-descriptions-item>
            <el-descriptions-item label="新建原因">{{ row.creationReason || '历史未记录' }}</el-descriptions-item>
            <el-descriptions-item label="本次写入原因">{{ row.writeReason || '尚未写入' }}</el-descriptions-item>
            <el-descriptions-item label="申请链">{{ row.previousRequestId ? '由此前申请重新提交' : '首次申请' }}{{ row.resubmittedRequestId ? '；已重新提交后续申请' : '' }}</el-descriptions-item>
          </el-descriptions>
          <details class="mt-8px">
            <summary>申请关联技术详情</summary>
            <p>目录模板身份：{{ row.folderTemplateId || '历史未记录' }}</p>
            <p>此前申请身份：{{ row.previousRequestId || '首次申请' }}</p>
            <p>后续申请身份：{{ row.resubmittedRequestId || '尚未重新提交' }}</p>
          </details>
          <el-alert v-if="requestAttributeResult(row).error" :title="requestAttributeResult(row).error" type="error" :closable="false" />
          <el-form v-else label-width="140px" class="mt-12px">
            <ProjectAttributesFields :model-value="requestAttributeResult(row).attributes || emptyAttributes()" readonly :historical-missing="!row.defaultAttributesJson" />
          </el-form>
          <el-tree v-if="row.folderTemplateSnapshotJson" :data="requestFolderPreview(row)" :props="{ label: 'name' }" default-expand-all />
        </template>
      </el-table-column>
      <el-table-column prop="projectCode" label="项目代码" min-width="120" />
      <el-table-column prop="productCode" label="产品编码" min-width="120"><template #default="{ row }"><ProductCodeLink :code="row.productCode" /></template></el-table-column>
      <el-table-column prop="productName" label="产品名称" min-width="150" />
      <el-table-column prop="status" label="状态" width="120">
        <template #default="{ row }">{{ projectRequestStatusLabel(row.status) }}</template>
      </el-table-column>
      <el-table-column label="操作" fixed="right" width="180">
        <template #default="{ row }">
          <el-button v-if="canResubmitProjectProductRequest(row, userStore.getUser.id)" v-hasPermi="['dcc:project-code:create']" link type="primary" @click="editRejectedProjectProduct(row)">
            修改后重提
          </el-button>
          <el-button
            v-if="canPerformProjectAction(row, 'retry')"
            link
            type="warning"
            @click="handleProjectProductRetry(row)"
          >
            重试写入
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <template #footer>
      <div class="scheme-d-dialog-footer">
        <el-button v-if="projectProductMode === 'create'" type="primary" :loading="projectProductLoading" @click="submitProjectProductRequest">
          {{ projectProductResubmitRequestId ? '确认重提信息' : '确认新建信息' }}
        </el-button>
        <el-button :disabled="projectProductLoading" @click="projectProductDialogVisible = false">
          取消
        </el-button>
      </div>
    </template>
  </Dialog>

  <FolderTemplateLibraryEditor ref="folderLibraryRef" @saved="reloadFolderTemplates" />
  <Dialog v-model="formVisible" class="scheme-d-form-control dcc-product-catalog-dialog" title="产品目录维护" width="820px">
    <el-form
      ref="formRef"
      v-loading="formLoading"
      :model="formData"
      :rules="formRules"
      label-width="126px"
    >
      <el-form-item label="数据来源" prop="dataSource">
        <el-select
          v-model="formData.dataSource"
          class="!w-100%"
          :disabled="formType === 'update'"
          placeholder="请选择数据来源"
        >
          <el-option
            v-for="item in dataSourceOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="产品类别 I" prop="categoryLevel1">
        <el-input v-model="formData.categoryLevel1" placeholder="请输入产品类别 I" />
      </el-form-item>
      <el-form-item label="产品类别 II" prop="categoryLevel2">
        <el-input v-model="formData.categoryLevel2" placeholder="请输入产品类别 II" />
      </el-form-item>
      <el-form-item label="产品序号" prop="productSequence">
        <el-input v-model="formData.productSequence" placeholder="请输入产品序号" />
      </el-form-item>
      <el-form-item label="产品" prop="product">
        <el-input v-model="formData.product" placeholder="请输入产品" />
      </el-form-item>
      <el-form-item label="产品编码" prop="productCode">
        <el-input v-model="formData.productCode" placeholder="请输入产品编码" /><ProductCodeLink :code="formData.productCode" />
      </el-form-item>
      <el-form-item label="项目名称" prop="projectName">
        <el-input v-model="formData.projectName" placeholder="请输入项目名称" />
      </el-form-item>
      <el-form-item label="项目代码" prop="projectCode">
        <el-input v-model="formData.projectCode" placeholder="请输入项目代码" />
      </el-form-item>
      <el-form-item label="注册证名称" prop="registrationCertificateName">
        <el-input v-model="formData.registrationCertificateName" placeholder="请输入注册证名称" />
      </el-form-item>
      <el-form-item label="注册证号" prop="registrationCertificateNumber">
        <el-input v-model="formData.registrationCertificateNumber" placeholder="请输入注册证号" />
      </el-form-item>
      <el-form-item label="持证人" prop="certificateHolder">
        <el-input v-model="formData.certificateHolder" placeholder="请输入持证人" />
      </el-form-item>
      <el-form-item label="注册地" prop="registrationPlace">
        <el-input v-model="formData.registrationPlace" placeholder="请输入注册地" />
      </el-form-item>
      <el-form-item label="生效日期" prop="effectiveDate">
        <el-input v-model="formData.effectiveDate" placeholder="例如 2026-07-03" />
      </el-form-item>
      <el-form-item label="有效期至" prop="expiryDate">
        <el-input v-model="formData.expiryDate" placeholder="例如 2031-07-03" />
      </el-form-item>
      <el-form-item label="分类" prop="classification">
        <el-input v-model="formData.classification" placeholder="请输入分类" />
      </el-form-item>
      <el-form-item label="注册证信息链接" prop="registrationInfoLink">
        <el-input v-model="formData.registrationInfoLink" placeholder="请输入注册证信息链接" />
      </el-form-item>
      <el-form-item label="产品状态" prop="productStatus">
        <el-select v-model="formData.productStatus" class="!w-100%" clearable placeholder="请选择产品状态">
          <el-option
            v-for="item in productStatusOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input v-model="formData.remark" :rows="3" type="textarea" placeholder="请输入备注" />
      </el-form-item>
    </el-form>
    <template #footer>
      <div class="scheme-d-dialog-footer">
        <el-button
          class="scheme-d-btn"
          type="primary"
          :disabled="formLoading"
          @click="submitForm"
        >
          确定
        </el-button>
        <el-button class="scheme-d-btn scheme-d-btn--neutral" @click="formVisible = false">取消</el-button>
      </div>
    </template>
  </Dialog>

  <Dialog v-model="bindingVisible" class="scheme-d-form-control dcc-product-catalog-dialog" :title="bindingRow?.registrationCertificateId ? '查看关联' : bindingRow?.projectCodeId ? '关联注册证' : '绑定项目代码和注册证'" width="620px">
    <el-form ref="bindingFormRef" v-loading="bindingLoading" :model="bindingFormData" :rules="bindingFormRules" label-width="126px">
      <el-form-item label="产品目录">
        <el-input :model-value="bindingRow?.product || bindingRow?.productCode || '-'" disabled />
      </el-form-item>
      <el-form-item label="项目代码" prop="projectCodeId">
        <el-input v-if="bindingRow?.projectCodeId" :model-value="[bindingRow.projectCode, bindingRow.projectName].filter(Boolean).join(' - ')" disabled />
        <el-select v-else :disabled="!canMaintainBindings" v-model="bindingFormData.projectCodeId" class="!w-100%" filterable remote :remote-method="searchBindingProjectCodes" :loading="bindingProjectCodeLoading" placeholder="输入项目代码搜索" @change="handleBindingProjectCodeChange">
          <el-option v-for="item in bindingProjectCodeOptions" :key="item.id" :label="`${item.projectCode} / ${item.projectName}`" :value="item.id" />
        </el-select>
      </el-form-item>
      <el-form-item label="注册证" prop="registrationCertificateId">
        <el-input v-if="bindingRow?.registrationCertificateId" :model-value="[bindingRow.registrationCertificateNumber, bindingRow.registrationCertificateName].filter(Boolean).join(' / ')" disabled />
        <el-select v-else-if="canQueryBindingCertificates && canMaintainBindings" v-model="bindingFormData.registrationCertificateId" class="!w-100%" filterable clearable :disabled="!!bindingRow?.registrationCertificateId || !bindingFormData.projectCodeId || bindingCertificateLoading" :placeholder="bindingFormData.projectCodeId ? '选择已建立的注册证' : '请先选择项目代码'">
          <el-option v-for="item in bindingCertificateOptions" :key="item.certificateId" :label="`${item.certificateNo} / ${item.productName}`" :value="item.certificateId" />
        </el-select>
      </el-form-item>
      <el-alert v-if="!bindingRow?.registrationCertificateId && !canQueryBindingCertificates" title="当前账号无注册证查询权限；可查看已有关系，不可选择注册证。" type="info" :closable="false" />
      <el-alert v-if="bindingRow?.projectCodeId && !bindingRow?.registrationCertificateId" title="产品已关联此项目，无需再次绑定。注册证建立后可在此关联。" type="info" :closable="false" />
      <el-form-item v-if="!bindingRow?.registrationCertificateId && canMaintainBindings" label="绑定备注" prop="relationRemark">
        <el-input v-model="bindingFormData.relationRemark" type="textarea" :rows="3" maxlength="255" show-word-limit placeholder="请输入绑定备注" />
      </el-form-item>
    </el-form>
    <template #footer>
      <div class="scheme-d-dialog-footer">
        <el-button v-if="bindingRelations.length" v-hasPermi="['dcc:project-code:update']" type="danger" :disabled="bindingLoading" @click="removeBindings">解除已有绑定（{{ bindingRelations.length }}）</el-button>
        <el-button v-if="!bindingRow?.registrationCertificateId && canMaintainBindings && (!bindingRow?.projectCodeId || canQueryBindingCertificates)" class="scheme-d-btn" type="primary" :loading="bindingLoading" :disabled="bindingCertificateLoading || (!!bindingRow?.projectCodeId && !bindingFormData.registrationCertificateId)" @click="submitBinding">{{ bindingRow?.projectCodeId ? '确认关联注册证' : '确定绑定' }}</el-button>
        <el-button class="scheme-d-btn scheme-d-btn--neutral" :disabled="bindingLoading" @click="bindingVisible = false">取消</el-button>
      </div>
    </template>
  </Dialog>
</template>

<script lang="ts" setup>
import { type ListColumnFilterDefinition } from '@/hooks/web/useListColumnFilter'

import CatalogWorkbookActions from './CatalogWorkbookActions.vue'
import UserSelectV2 from '@/views/system/user/components/UserSelectV2.vue'
import { getCurrentInstance, type AppContext, type ComponentInternalInstance } from 'vue'
import type { FormRules } from 'element-plus'
import { confirmProjectProductApplication } from './project-product-confirmation'
import { useUserStore } from '@/store/modules/user'
import { checkPermi } from '@/utils/permission'
import { canOpenProjectLinkedPage } from './project-linked-navigation'
import { getTenantId, getVisitTenantId } from '@/utils/auth'
import { canResubmitProjectProductRequest, restoreRejectedProjectProductForm } from './project-product-resubmit'
import ProjectAttributesFields from '../../project-attributes/ProjectAttributesFields.vue'
import FolderTemplateLibraryEditor from './FolderTemplateLibraryEditor.vue'
import { requireProjectReviewerRole } from './project-product-role'
import { canHandleProjectRequest, projectRequestStatusLabel } from './project-reviewer';
import { emptyAttributes, validateAttributes, type ProjectAttributes } from '../../project-attributes/state'
import { getFolderTemplates, type FolderTemplate, type FolderNode } from '@/api/dcc/controlledFile/projectAttributes'
import { getSimpleUserList, type UserVO } from '@/api/system/user'
import { useClipboard } from '@vueuse/core'
import UnifiedListTemplate from '@/components/UnifiedListTemplate/index.vue'
import { useUserTableColumns, type UserTableColumnDefinition } from '@/hooks/web/useUserTableColumns'
import {
  useTableQuickFilter,
  type TableQuickFilterDefinition
} from '@/hooks/web/useTableQuickFilter'
import type {
  DccProductCatalogPageReqVO,
  DccProductCatalogRespVO,
  DccProductCatalogSaveReqVO,
  DccProductCatalogUpdateReqVO
} from '@/api/dcc/controlledFile/productCatalog'
import {
  createProductCatalog,
  deleteProductCatalog,
  getProductCatalogPage,
  updateProductCatalog
} from '@/api/dcc/controlledFile/productCatalog'
import {
  createDccProjectProductRequest,
  resubmitDccProjectProductRequest,
  dccProjectProductRequestIdentity,
  getDccProjectProductRequest,
  getDccProjectProductRequests,
  getDccProjectReviewerRole,
  retryDccProjectProductRequestWrite,
  type DccProjectProductCreateReqVO,
  type DccProjectProductCreateRespVO,
  type DccProjectReviewerRole,
  type DccProjectRequestId
} from '@/api/dcc/controlledFile/projectProductRequests'
import { getProjectCodeOptions, type DccProjectCodeRespVO } from '@/api/dcc/controlledFile/projectCodes'
import { createDccDataRelation, deleteDccDataRelation, getDccDataRelationsByProductCatalogId, type DccDataRelationRespVO } from '@/api/dcc/dataRelations'
import {
  getRegistrationCertificatePage,
  type DccRegistrationCertificatePageItemVO
} from '@/api/dcc/registrationCertificate'

defineOptions({ name: 'ProductCatalogTabPanel' })

const message = useMessage()
const projectConfirmationInstance = getCurrentInstance() as ComponentInternalInstance & { provides: AppContext['provides'] }
// 服务式确认框需继承当前页面的 ConfigProvider 和层级计数器。
const projectConfirmationContext = {
  ...projectConfirmationInstance.appContext,
  provides: projectConfirmationInstance.provides
}
const userStore = useUserStore()
const router = useRouter()
const canQueryBindingCertificates = computed(() => checkPermi(['dcc:registration-certificate:query-current']))
const canMaintainBindings = computed(() => checkPermi(['dcc:project-code:update']))
const canOpenCertificate = (id: number | string) => canOpenProjectLinkedPage(router, '/mdm/registration-certificate/detail/' + String(id), 'dcc:registration-certificate:query-current')
const route = useRoute()
const loading = ref(false)
const formVisible = ref(false)
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const formRef = ref()
const bindingFormRef = ref()
const bindingVisible = ref(false)
const bindingLoading = ref(false)
const bindingCertificateLoading = ref(false)
const bindingProjectCodeLoading = ref(false)
let bindingProjectCodeSearchSequence = 0
const bindingRow = ref<DccProductCatalogRespVO>()
const bindingRelations = ref<DccDataRelationRespVO[]>([])
const bindingProjectCodeOptions = ref<DccProjectCodeRespVO[]>([])
const bindingCertificateOptions = ref<DccRegistrationCertificatePageItemVO[]>([])
const bindingFormData = reactive({
  projectCodeId: undefined as number | string | undefined,
  registrationCertificateId: undefined as number | string | undefined,
  relationRemark: ''
})
const bindingFormRules: FormRules = {
  projectCodeId: [{ required: true, message: '请选择项目代码', trigger: 'change' }]
}
const projectProductDialogVisible = ref(false)
const projectProductMode = ref<'create' | 'records'>('create')
const projectProductLoading = ref(false)
const projectProductRequestsLoading = ref(false)
const projectProductFormRef = ref()
const projectProductRequests = ref<DccProjectProductCreateRespVO[]>([])
const projectProductExactRequestId = ref<string>()
const projectProductExpandedRequestIds = ref<string[]>([])
let projectProductRequestReadSequence = 0
let projectProductDialogSequence = 0
const projectLeaderUsers = ref<UserVO[]>([])
const folderTemplates = ref<FolderTemplate[]>([])
const folderLibraryRef = ref<InstanceType<typeof FolderTemplateLibraryEditor>>()
const projectProductError = ref('')
const projectProductActionReason = ref('')
const projectProductResubmitRequestId = ref<DccProjectRequestId>()
const reviewerConfiguration = ref<DccProjectReviewerRole>()
const projectProductRejectReason = ref('')
const reloadFolderTemplates = async () => {
  try { folderTemplates.value = await getFolderTemplates() }
  catch (cause) { projectProductError.value = cause instanceof Error ? cause.message : String(cause) }
}
type FolderPreviewNode = FolderNode & { children: FolderPreviewNode[] }
const buildFolderPreview = (json: string): FolderPreviewNode[] => {
  const structure = JSON.parse(json) as { nodes: FolderNode[] }
  if (!Array.isArray(structure.nodes)) throw new Error('模板目录结构缺失')
  const build = (parentKey: string | null): FolderPreviewNode[] => structure.nodes
    .filter(node => (node.parentKey || null) === parentKey)
    .map(node => ({ ...node, children: build(node.key) }))
  return build(null)
}
const requestFolderPreview = (row: DccProjectProductCreateRespVO) => buildFolderPreview(row.folderTemplateSnapshotJson!)
const requestAttributeResult = (row: DccProjectProductCreateRespVO): { attributes?: ProjectAttributes; error?: string } => {
  if (!row.defaultAttributesJson) return {}
  try { return { attributes: validateAttributes(JSON.parse(row.defaultAttributesJson)) } }
  catch (cause) { return { error: cause instanceof Error ? cause.message : String(cause) } }
}
const selectedFolderPreview = computed(() => {
  const row = folderTemplates.value.find(item => item.id === projectProductForm.folderTemplateId)
  if (!row) return []
  return buildFolderPreview(row.structureJson)
})
const projectProductForm = reactive<DccProjectProductCreateReqVO>({
  projectName: '',
  projectCode: '',
  projectLeader: '',
  projectLeaderUserId: undefined,
  folderTemplateId: undefined,
  defaultAttributes: emptyAttributes(),
  productCode: '',
  productName: '',
  classification: '一类',
  creationReason: '',
  remark: ''
})
const projectProductRules: FormRules = {
  projectName: [{ required: true, message: '请输入项目名称', trigger: 'blur' }],
  projectCode: [{ required: true, message: '请输入项目代码', trigger: 'blur' }],
  projectLeaderUserId: [{ required: true, message: '请选择正式负责人账号', trigger: 'change' }],
  folderTemplateId: [{ required: true, message: '请选择目录模板', trigger: 'change' }],
  productCode: [{ required: true, message: '请输入产品编码', trigger: 'blur' }],
  productName: [{ required: true, message: '请输入产品名称', trigger: 'blur' }],
  classification: [{ required: true, message: '请选择分类', trigger: 'change' }],
  creationReason: [{ validator: (_rule, value, callback) => {
    if (!projectProductResubmitRequestId.value && !String(value || '').trim()) callback(new Error('请填写新建申请原因'))
    else callback()
  }, trigger: 'blur' }],
  resubmissionReason: [{ validator: (_rule, value, callback) => {
    if (projectProductResubmitRequestId.value && !String(value || '').trim()) callback(new Error('请填写重提说明'))
    else callback()
  }, trigger: 'blur' }]
}

const productStatusOptions = [
  { label: '在研(N)', value: 'N' },
  { label: '在售(S)', value: 'S' },
  { label: '已取消(C)', value: 'C' }
]

const dataSourceOptions = [
  { label: '瑛泰产品', value: '瑛泰产品' }
]

const productCatalogQuickFilterDefinitions: TableQuickFilterDefinition[] = [
  {
    key: 'keyword',
    label: '关键词',
    type: 'text',
    queryParamKey: 'keyword',
    placeholder: '产品、编码、持证人'
  },
  {
    key: 'categoryLevel1',
    label: '产品类别 I',
    type: 'text',
    queryParamKey: 'categoryLevel1',
    placeholder: '产品类别 I'
  },
  {
    key: 'categoryLevel2',
    label: '产品类别 II',
    type: 'text',
    queryParamKey: 'categoryLevel2',
    placeholder: '产品类别 II'
  },
  {
    key: 'productSequence',
    label: '产品序号',
    type: 'text',
    queryParamKey: 'productSequence',
    placeholder: '产品序号'
  },
  {
    key: 'product',
    label: '产品',
    type: 'text',
    queryParamKey: 'product',
    placeholder: '产品'
  },
  {
    key: 'productStatus',
    label: '产品状态',
    type: 'select',
    queryParamKey: 'productStatus',
    options: productStatusOptions
  },
  {
    key: 'dataSource',
    label: '数据来源',
    type: 'select',
    queryParamKey: 'dataSource',
    options: dataSourceOptions
  },
  {
    key: 'productCode',
    label: '产品编码',
    type: 'text',
    queryParamKey: 'productCode',
    placeholder: '产品编码'
  },
  {
    key: 'projectName',
    label: '项目名称',
    type: 'text',
    queryParamKey: 'projectName',
    placeholder: '项目名称'
  },
  {
    key: 'projectCode',
    label: '项目代码',
    type: 'text',
    queryParamKey: 'projectCode',
    placeholder: '项目代码'
  },
  {
    key: 'registrationCertificateName',
    label: '注册证名称',
    type: 'text',
    queryParamKey: 'registrationCertificateName',
    placeholder: '注册证名称'
  },
  {
    key: 'registrationCertificateNumber',
    label: '注册证号',
    type: 'text',
    queryParamKey: 'registrationCertificateNumber',
    placeholder: '注册证号'
  },
  {
    key: 'certificateHolder',
    label: '持证人',
    type: 'text',
    queryParamKey: 'certificateHolder',
    placeholder: '持证人'
  },
  {
    key: 'registrationPlace',
    label: '注册地',
    type: 'text',
    queryParamKey: 'registrationPlace',
    placeholder: '注册地'
  },
  {
    key: 'effectiveDate',
    label: '生效日期',
    type: 'text',
    queryParamKey: 'effectiveDate',
    placeholder: '生效日期'
  },
  {
    key: 'expiryDate',
    label: '有效期至',
    type: 'text',
    queryParamKey: 'expiryDate',
    placeholder: '有效期至'
  },
  {
    key: 'classification',
    label: '分类',
    type: 'text',
    queryParamKey: 'classification',
    placeholder: '分类'
  },
  {
    key: 'registrationInfoLink',
    label: '注册证信息链接',
    type: 'text',
    queryParamKey: 'registrationInfoLink',
    placeholder: '注册证信息链接'
  },
  {
    key: 'remark',
    label: '备注',
    type: 'text',
    queryParamKey: 'remark',
    placeholder: '备注'
  }
]

const PRODUCT_CATALOG_ACTION_PANEL_WIDTH = 248

const productCatalogDefaultColumns: UserTableColumnDefinition[] = [
  { key: 'categoryLevel1', label: '产品类别 I', minWidth: 180 },
  { key: 'categoryLevel2', label: '产品类别 II', minWidth: 180 },
  { key: 'productSequence', label: '产品序号', minWidth: 100 },
  { key: 'product', label: '产品', minWidth: 220 },
  { key: 'dataSource', label: '数据来源', minWidth: 120 },
  { key: 'productCode', label: '产品编码', minWidth: 120 },
  { key: 'projectName', label: '项目名称', minWidth: 180, sortable: 'custom' },
  { key: 'projectCode', label: '项目代码', minWidth: 120, sortable: 'custom' },
  { key: 'batchRecordTotalRecognitionJson', label: '批记录识别资料', width: 140 },
  { key: 'classification', label: '分类', minWidth: 120 },
  { key: 'registrationCertificateName', label: '注册证名称', minWidth: 220 },
  { key: 'registrationCertificateNumber', label: '注册证号', minWidth: 180 },
  { key: 'certificateHolder', label: '持证人', minWidth: 160 },
  { key: 'registrationPlace', label: '注册地', minWidth: 120 },
  { key: 'effectiveDate', label: '生效日期', width: 120 },
  { key: 'expiryDate', label: '有效期至', width: 120 },
  { key: 'productStatus', label: '产品状态', width: 120 },
  { key: 'registrationInfoLink', label: '注册证信息链接', minWidth: 150 },
  { key: 'remark', label: '备注', minWidth: 220 },
  {
    key: 'actions',
    label: '操作',
    width: PRODUCT_CATALOG_ACTION_PANEL_WIDTH,
    hideable: false,
    business: false
  }
]

const {
  columns: productCatalogColumns,
  saving: productCatalogColumnSaving,
  isColumnVisible: isProductCatalogColumnVisible,
  getColumnWidthString: getProductCatalogColumnWidthString,
  getColumnMinWidthString: getProductCatalogColumnMinWidthString,
  handleHeaderDragend: handleProductCatalogHeaderDragend,
  saveConfig: saveProductCatalogColumnConfig,
  resetConfig: resetProductCatalogColumnConfig
} = useUserTableColumns('dcc.productCatalog.main', productCatalogDefaultColumns)

const getProductCatalogActionColumnWidthString = () => {
  return String(PRODUCT_CATALOG_ACTION_PANEL_WIDTH)
}

type DccProductCatalogPageQuery = DccProductCatalogPageReqVO & {
  pageNo: number
  pageSize: number
}

type ProductCatalogSortChange = {
  prop?: string
  order?: 'ascending' | 'descending' | null
}

const productCatalogSortState = ref<ProductCatalogSortChange>({})
const PRODUCT_CATALOG_SERVER_SORT_FIELDS = new Set(['projectName', 'projectCode'])

const queryParams = reactive<DccProductCatalogPageQuery>({
  pageNo: 1,
  pageSize: 10,
  keyword: undefined,
  categoryLevel1: undefined,
  categoryLevel2: undefined,
  productSequence: undefined,
  product: undefined,
  productStatus: undefined,
  dataSource: undefined,
  productCode: undefined,
  projectName: undefined,
  projectCode: undefined,
  registrationCertificateName: undefined,
  registrationCertificateNumber: undefined,
  certificateHolder: undefined,
  registrationPlace: undefined,
  effectiveDate: undefined,
  expiryDate: undefined,
  classification: undefined,
  registrationInfoLink: undefined,
  remark: undefined,
  projectCodeNotBlank: undefined,
  sortField: undefined,
  sortOrder: undefined
})

const formData = ref<DccProductCatalogUpdateReqVO>({
  dataSource: '瑛泰产品',
  originalRowNo: 0,
  categoryLevel1: '',
  categoryLevel2: '',
  productSequence: '',
  product: '',
  productCode: '',
  projectName: '',
  projectCode: '',
  registrationCertificateName: '',
  registrationCertificateNumber: '',
  certificateHolder: '',
  registrationPlace: '',
  effectiveDate: '',
  expiryDate: '',
  classification: '',
  registrationInfoLink: '',
  productStatus: '',
  remark: ''
})

const formRules = reactive<FormRules>({
  dataSource: [{ required: true, message: '数据来源不能为空', trigger: 'change' }],
  product: [{ required: true, message: '产品不能为空', trigger: 'blur' }]
})

const resetFormData = () => {
  formData.value = {
    dataSource: '瑛泰产品',
    originalRowNo: 0,
    categoryLevel1: '',
    categoryLevel2: '',
    productSequence: '',
    product: '',
    productCode: '',
    projectName: '',
    projectCode: '',
    registrationCertificateName: '',
    registrationCertificateNumber: '',
    certificateHolder: '',
    registrationPlace: '',
    effectiveDate: '',
    expiryDate: '',
    classification: '',
    registrationInfoLink: '',
    productStatus: '',
    remark: ''
  }
  formRef.value?.resetFields()
}

const resetProjectProductForm = () => {
  projectProductResubmitRequestId.value = undefined
  projectProductRejectReason.value = ''
  projectProductForm.projectName = ''
  projectProductForm.projectCode = ''
  projectProductForm.projectLeader = ''
  projectProductForm.projectLeaderUserId = undefined
  projectProductForm.folderTemplateId = undefined
  projectProductForm.defaultAttributes = emptyAttributes()
  projectProductError.value = ''
  projectProductForm.productCode = ''
  projectProductForm.productName = ''
  projectProductForm.classification = '一类'
  projectProductForm.remark = ''
  projectProductForm.resubmissionReason = ''
  projectProductForm.creationReason = ''
  projectProductFormRef.value?.resetFields()
}

const projectRequestAccess = () => ({
  query: checkPermi(['dcc:project-code:query']),
  review: checkPermi(['dcc:project-code:review']),
  update: checkPermi(['dcc:project-code:update']),
  admin: userStore.getUser.username === 'admin'
})
const projectProductActorScope = () => JSON.stringify([
  userStore.getUser.id, userStore.getUser.username, getVisitTenantId() || getTenantId(),
  projectRequestAccess(), checkPermi(['dcc:project-code:create'])
])
const canPerformProjectAction = (row: DccProjectProductCreateRespVO, action: 'review' | 'approve' | 'retry') =>
  canHandleProjectRequest(row, userStore.getUser.id, action, projectRequestAccess())

const loadProjectProductRequests = async () => {
  const sequence = ++projectProductRequestReadSequence
  const dialog = projectProductDialogSequence
  const actor = projectProductActorScope()
  const requestId = projectProductExactRequestId.value
  const current = () => sequence === projectProductRequestReadSequence && dialog === projectProductDialogSequence
    && actor === projectProductActorScope() && projectProductDialogVisible.value
    && requestId === projectProductExactRequestId.value
  projectProductRequestsLoading.value = true
  projectProductError.value = ''
  try {
    if (!projectRequestAccess().query) throw new Error('当前账号没有项目申请查询权限')
    const [rows, templates] = await Promise.all([
      requestId ? getDccProjectProductRequest(requestId).then(row => [row]) : getDccProjectProductRequests(),
      getFolderTemplates()
    ])
    if (!current()) return
    folderTemplates.value = templates
    projectProductRequests.value = rows
    projectProductExpandedRequestIds.value = requestId ? [requestId] : []
  } catch (cause) {
    if (!current()) return
    projectProductRequests.value = []
    projectProductExpandedRequestIds.value = []
    projectProductError.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (dialog === projectProductDialogSequence && actor !== projectProductActorScope()) closeProjectProductRequestEntry()
    else if (current()) projectProductRequestsLoading.value = false
  }
}

const openProjectProductDialog = async (mode: 'create' | 'records' = 'create', requestId?: string) => {
  const sequence = ++projectProductDialogSequence
  const actor = projectProductActorScope()
  const current = () => sequence === projectProductDialogSequence && actor === projectProductActorScope()
    && projectProductDialogVisible.value
  projectProductRequestReadSequence++
  projectProductExactRequestId.value = requestId
  projectProductExpandedRequestIds.value = []
  projectProductRequests.value = []
  projectProductActionReason.value = ''
  resetProjectProductForm()
  projectProductMode.value = mode
  projectProductDialogVisible.value = true
  projectProductLoading.value = true
  reviewerConfiguration.value = undefined
  try {
    if (!projectRequestAccess().query || (mode === 'create' && !checkPermi(['dcc:project-code:create'])))
      throw new Error('当前账号没有本次项目申请操作权限')
    if (mode === 'records') { await loadProjectProductRequests(); return }
    const [users, templates] = await Promise.all([getSimpleUserList(), getFolderTemplates()])
    if (!current()) return
    projectLeaderUsers.value = users
    folderTemplates.value = templates
  } catch (cause) {
    if (current()) projectProductError.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (sequence === projectProductDialogSequence && actor !== projectProductActorScope()) closeProjectProductRequestEntry()
    else if (current()) projectProductLoading.value = false
  }
}

const closeProjectProductRequestEntry = () => {
  projectProductDialogSequence++
  projectProductRequestReadSequence++
  projectProductDialogVisible.value = false
  projectProductActionReason.value = ''
  projectProductExactRequestId.value = undefined
  projectProductRequests.value = []
  projectProductExpandedRequestIds.value = []
  projectProductLoading.value = false
  projectProductRequestsLoading.value = false
}

const consumeProjectProductRequestRoute = async () => {
  const query = route.query
  if (route.path !== '/mdm/product-catalog' || (query.requestId == null && query.requestOpen == null)) {
    if (projectProductExactRequestId.value) { projectProductDialogVisible.value = false; closeProjectProductRequestEntry() }
    return
  }
  try {
    if (Object.keys(query).some(key => !['requestId', 'requestOpen', 'from'].includes(key)))
      throw new Error('项目申请入口参数无效')
    if (query.from === 'project-code' && query.requestId == null
      && (query.requestOpen === 'create' || query.requestOpen === 'records')) {
      await openProjectProductDialog(query.requestOpen)
      return
    }
    if (typeof query.requestId !== 'string' || query.requestOpen !== 'records'
      || (query.from !== 'approval-center' && query.from !== 'notification' && query.from !== 'project-code')) throw new Error('项目申请入口参数无效')
    if (projectProductDialogVisible.value && projectProductMode.value === 'records'
      && projectProductExactRequestId.value === dccProjectProductRequestIdentity(query.requestId)) return
    await openProjectProductDialog('records', dccProjectProductRequestIdentity(query.requestId))
  } catch (cause) {
    closeProjectProductRequestEntry()
    projectProductMode.value = 'records'
    projectProductDialogVisible.value = true
    projectProductError.value = cause instanceof Error ? cause.message : String(cause)
  }
}

const editRejectedProjectProduct = async (row: DccProjectProductCreateRespVO) => {
  const actor = projectProductActorScope()
  try {
    if (!checkPermi(['dcc:project-code:create']) || !projectRequestAccess().query)
      throw new Error('当前账号没有重新提交项目申请的权限')
    const restored = restoreRejectedProjectProductForm(row, userStore.getUser.id)
    if (projectProductMode.value === 'records') {
      const expected = projectProductDialogSequence + 1
      await openProjectProductDialog('create')
      if (expected !== projectProductDialogSequence || !projectProductDialogVisible.value || projectProductError.value) return
    }
    if (actor !== projectProductActorScope() || projectProductMode.value !== 'create') return
    Object.assign(projectProductForm, restored, { resubmissionReason: '', creationReason: '' })
    projectProductResubmitRequestId.value = row.id
    projectProductRejectReason.value = row.rejectReason || '历史未记录'
    projectProductError.value = ''
    projectProductFormRef.value?.clearValidate()
  } catch (cause) {
    if (actor === projectProductActorScope()) projectProductError.value = cause instanceof Error ? cause.message : String(cause)
  }
}

const submitProjectProductRequest = async () => {
  if (projectProductLoading.value || !projectProductDialogVisible.value || projectProductMode.value !== 'create') return
  const sequence = projectProductDialogSequence
  const actor = projectProductActorScope()
  const entryPath = route.path
  let entryQuery = JSON.stringify(route.query)
  const current = () => sequence === projectProductDialogSequence && actor === projectProductActorScope()
    && projectProductDialogVisible.value && route.path === entryPath
    && JSON.stringify(route.query) === entryQuery
  projectProductLoading.value = true
  projectProductError.value = ''
  try {
    if (!projectRequestAccess().query || !checkPermi(['dcc:project-code:create'])) throw new Error('当前账号没有提交项目申请的权限')
    // 提供回调使字段校验失败返回 false；其他异常仍由外层正常报告。
    const valid = await projectProductFormRef.value?.validate(() => {})
    if (!valid) projectProductError.value = '请完善标红的必填信息'
    if (!valid || !current() || projectProductMode.value !== 'create') return
    validateAttributes(projectProductForm.defaultAttributes)
    const rejectedRequestId = projectProductResubmitRequestId.value
    const reason = rejectedRequestId ? projectProductForm.resubmissionReason : projectProductForm.creationReason
    if (!reason?.trim() || reason.length > 500) throw new Error(rejectedRequestId ? '请填写有效重提说明' : '请填写有效新建申请原因')
    const payload = JSON.parse(JSON.stringify(projectProductForm))
    const directory = () => JSON.stringify([
      projectLeaderUsers.value.filter(row => String(row.id) === String(payload.projectLeaderUserId)),
      folderTemplates.value.filter(row => String(row.id) === String(payload.folderTemplateId))
    ])
    const selectedDirectory = directory()
    const sameInput = () => current() && projectProductMode.value === 'create'
      && rejectedRequestId === projectProductResubmitRequestId.value && selectedDirectory === directory()
      && JSON.stringify(payload) === JSON.stringify(projectProductForm)
    const first = rejectedRequestId ? requireProjectReviewerRole(await getDccProjectReviewerRole()) : undefined
    if (!sameInput()) throw new Error('申请或账号上下文已变化，请重新确认')
    reviewerConfiguration.value = first
    await confirmProjectProductApplication(payload, projectLeaderUsers.value, folderTemplates.value, first, Boolean(rejectedRequestId), projectConfirmationContext)
    if (!sameInput()) throw new Error('申请或账号上下文已变化，请重新确认')
    if (rejectedRequestId) {
      const fresh = requireProjectReviewerRole(await getDccProjectReviewerRole())
      if (!sameInput()) throw new Error('申请或账号上下文已变化，请重新确认')
      reviewerConfiguration.value = fresh
      if (JSON.stringify(fresh) !== JSON.stringify(first)) throw new Error('项目审核员角色或候选已变化，请重新确认')
    }
    const createdId = rejectedRequestId
      ? await resubmitDccProjectProductRequest(rejectedRequestId, payload)
      : await createDccProjectProductRequest(payload)
    if (!sameInput()) return
    projectProductMode.value = 'records'
    projectProductExactRequestId.value = dccProjectProductRequestIdentity(createdId)
    projectProductRequests.value = []
    const targetQuery = {
      requestOpen: 'records', requestId: projectProductExactRequestId.value, from: 'project-code'
    }
    let navigationFailure
    try {
      navigationFailure = await router.replace({ path: '/mdm/product-catalog', query: targetQuery })
    } catch (cause) {
      throw new Error('申请已保存，但定位切换失败，请勿重复创建：' + (cause instanceof Error ? cause.message : String(cause)))
    }
    if (navigationFailure) throw new Error('申请已保存，但定位切换失败，请勿重复创建')
    if (route.path !== '/mdm/product-catalog' || Object.keys(route.query).length !== 3
      || Object.entries(targetQuery).some(([key, value]) => route.query[key] !== value)) return
    entryQuery = JSON.stringify(route.query)
    if (!current()) return
    await loadProjectProductRequests()
    if (!current()) return
    if (projectProductError.value) projectProductError.value = (rejectedRequestId ? '申请已提交，但读取最新申请失败：' : '项目及产品已创建，但读取创建记录失败：') + projectProductError.value
    else if (rejectedRequestId) message.success('申请已提交给项目审核员')
    else {
      const created = projectProductRequests.value.find(row => row.id === String(createdId))
      if (created?.reviewContract !== 'DIRECT_CREATE_V1' || created.status !== 'COMPLETED'
        || !created.generatedProjectCodeId || !created.generatedProductCatalogId || !created.relationId)
        throw new Error('新建回执未确认项目及产品已完成，请核对创建记录')
      message.success('项目及产品已创建，无需审核')
      await getList()
    }
  } catch (cause) {
    if (current() && cause !== 'cancel' && cause !== 'close')
      projectProductError.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (sequence === projectProductDialogSequence && actor !== projectProductActorScope()) closeProjectProductRequestEntry()
    else if (current()) projectProductLoading.value = false
  }
}



const handleProjectProductRetry = async (row: DccProjectProductCreateRespVO) => {
  if (projectProductRequestsLoading.value || projectProductLoading.value || !projectProductDialogVisible.value) return
  if (!canPerformProjectAction(row, 'retry')) { projectProductError.value = '当前账号不具备本申请的重试资格'; return }
  const sequence = projectProductDialogSequence
  const actor = projectProductActorScope()
  const current = () => sequence === projectProductDialogSequence && actor === projectProductActorScope() && projectProductDialogVisible.value
  const reason = window.prompt('请输入本次重试写入原因', projectProductActionReason.value)
  if (reason === null) return
  projectProductActionReason.value = reason.trim()
  if (!reason.trim() || reason.length > 500) { projectProductError.value = '请填写有效重试写入原因'; return }
  if (!current() || !canPerformProjectAction(row, 'retry')) return
  projectProductRequestsLoading.value = true
  projectProductError.value = ''
  try {
    const saved = await retryDccProjectProductRequestWrite(row.id, { reason: reason.trim() })
    if (!current()) return
    projectProductExactRequestId.value = saved.id
    projectProductRequests.value = [saved]
    await loadProjectProductRequests()
    if (!current()) return
    if (projectProductError.value) projectProductError.value = '重试结果已保存，但读取最新申请失败：' + projectProductError.value
    else if (saved.status === 'WRITE_FAILED') projectProductError.value = saved.writeErrorMessage || '项目建档仍然失败，请核对原因'
    else message.success('已重新写入')
  } catch (cause) {
    if (current()) projectProductError.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (sequence === projectProductDialogSequence && actor !== projectProductActorScope()) closeProjectProductRequestEntry()
    else if (current()) projectProductRequestsLoading.value = false
  }
}

const PRODUCT_CATALOG_TREE_PAGE_SIZE = 200
const PRODUCT_CATALOG_UNCLASSIFIED = '未分类'
const PRODUCT_CATALOG_UNNAMED = '未命名产品'

type DccProductCatalogTreeOption = {
  treeNodeId: string
  nodeType: 'all' | 'categoryLevel1' | 'categoryLevel2' | 'product'
  label: string
  detailCount: number
  categoryLevel1?: string | null
  categoryLevel2?: string | null
  product?: string | null
  children: DccProductCatalogTreeOption[]
}

const createProductCatalogAllTreeNode = (
  detailCount = 0,
  children: DccProductCatalogTreeOption[] = []
): DccProductCatalogTreeOption => ({
  treeNodeId: 'all',
  nodeType: 'all',
  label: '全部产品',
  detailCount,
  children
})

const productCatalogFlatRows = ref<DccProductCatalogRespVO[]>([])
const treeList = ref<DccProductCatalogTreeOption[]>([createProductCatalogAllTreeNode()])
const selectedProductCatalogTreeNode = ref<DccProductCatalogTreeOption>(
  createProductCatalogAllTreeNode()
)

const selectedProductCatalogRows = computed<DccProductCatalogRespVO[]>(() =>
  productCatalogFlatRows.value.filter((row) =>
    matchesProductCatalogTreeSelection(row, selectedProductCatalogTreeNode.value)
  )
)

const pagedProductCatalogRows = computed(() => selectedProductCatalogRows.value.slice(
  (queryParams.pageNo - 1) * queryParams.pageSize,
  queryParams.pageNo * queryParams.pageSize
))

watch([selectedProductCatalogRows, () => queryParams.pageSize], () => {
  queryParams.pageNo = 1
})

const getList = async () => {
  loading.value = true
  try {
    const rows = await getAllProductCatalogRows()
    productCatalogFlatRows.value = rows
    const nextTreeList = buildProductCatalogTree(rows)
    treeList.value = nextTreeList
    selectedProductCatalogTreeNode.value =
      findProductCatalogTreeNode(nextTreeList, selectedProductCatalogTreeNode.value.treeNodeId) ||
      nextTreeList[0] ||
      createProductCatalogAllTreeNode()
  } finally {
    loading.value = false
  }
}

const getAllProductCatalogRows = async (): Promise<DccProductCatalogRespVO[]> => {
  const baseQuery = buildProductCatalogTreeQuery()
  const firstPage = await getProductCatalogPage(baseQuery)
  const rows = [...firstPage.list]
  const totalRows = firstPage.total || rows.length
  let pageNo = 2
  while (rows.length < totalRows) {
    const nextPage = await getProductCatalogPage({ ...baseQuery, pageNo })
    if (nextPage.list.length === 0) {
      throw new Error('产品目录分页返回数量与总数不一致，无法构建完整树')
    }
    rows.push(...nextPage.list)
    pageNo += 1
  }
  return rows
}

const buildProductCatalogTreeQuery = (): DccProductCatalogPageReqVO => ({
  ...queryParams,
  pageNo: 1,
  pageSize: PRODUCT_CATALOG_TREE_PAGE_SIZE
})

const buildProductCatalogTree = (
  rows: DccProductCatalogRespVO[]
): DccProductCatalogTreeOption[] => {
  const level1Nodes: DccProductCatalogTreeOption[] = []
  const nodeMap = new Map<string, DccProductCatalogTreeOption>()

  for (const row of rows) {
    const categoryLevel1 = normalizeTreeLabel(row.categoryLevel1, PRODUCT_CATALOG_UNCLASSIFIED)
    const categoryLevel2 = normalizeTreeLabel(row.categoryLevel2, PRODUCT_CATALOG_UNCLASSIFIED)
    const product = normalizeTreeLabel(row.product, PRODUCT_CATALOG_UNNAMED)
    const level1Key = `categoryLevel1:${row.dataSource}:${categoryLevel1}`
    const level2Key = `categoryLevel2:${row.dataSource}:${categoryLevel1}:${categoryLevel2}`
    const productKey = `product:${row.dataSource}:${categoryLevel1}:${categoryLevel2}:${product}`

    const level1Node = ensureProductCatalogTreeNode(nodeMap, level1Nodes, {
      treeNodeId: level1Key,
      nodeType: 'categoryLevel1',
      label: categoryLevel1,
      categoryLevel1
    })
    const level2Node = ensureProductCatalogTreeNode(nodeMap, level1Node.children || [], {
      treeNodeId: level2Key,
      nodeType: 'categoryLevel2',
      label: categoryLevel2,
      categoryLevel1,
      categoryLevel2
    })
    const productNode = ensureProductCatalogTreeNode(nodeMap, level2Node.children || [], {
      treeNodeId: productKey,
      nodeType: 'product',
      label: product,
      categoryLevel1,
      categoryLevel2,
      product
    })
    level1Node.detailCount += 1
    level2Node.detailCount += 1
    productNode.detailCount += 1
  }

  return [createProductCatalogAllTreeNode(rows.length, level1Nodes)]
}

type ProductCatalogBranchNodeInput = Omit<DccProductCatalogTreeOption, 'detailCount' | 'children'>

const ensureProductCatalogTreeNode = (
  nodeMap: Map<string, DccProductCatalogTreeOption>,
  siblings: DccProductCatalogTreeOption[],
  input: ProductCatalogBranchNodeInput
): DccProductCatalogTreeOption => {
  const existing = nodeMap.get(input.treeNodeId)
  if (existing) {
    return existing
  }
  const node: DccProductCatalogTreeOption = {
    treeNodeId: input.treeNodeId,
    nodeType: input.nodeType,
    label: input.label,
    detailCount: 0,
    categoryLevel1: input.categoryLevel1 || null,
    categoryLevel2: input.categoryLevel2 || null,
    product: input.product || null,
    children: []
  }
  nodeMap.set(input.treeNodeId, node)
  siblings.push(node)
  return node
}

const findProductCatalogTreeNode = (
  nodes: DccProductCatalogTreeOption[],
  treeNodeId: string
): DccProductCatalogTreeOption | undefined => {
  for (const node of nodes) {
    if (node.treeNodeId === treeNodeId) {
      return node
    }
    const childNode = findProductCatalogTreeNode(node.children || [], treeNodeId)
    if (childNode) {
      return childNode
    }
  }
  return undefined
}

const handleProductCatalogTreeNodeClick = (node: DccProductCatalogTreeOption) => {
  selectedProductCatalogTreeNode.value = node
}

const normalizeTreeLabel = (value: string | null | undefined, defaultValue: string) => {
  const normalized = value?.trim()
  return normalized || defaultValue
}

const matchesProductCatalogTreeSelection = (
  row: DccProductCatalogRespVO,
  selectedNode: DccProductCatalogTreeOption
) => {
  if (selectedNode.nodeType === 'all') {
    return true
  }
  const rowCategoryLevel1 = normalizeTreeLabel(row.categoryLevel1, PRODUCT_CATALOG_UNCLASSIFIED)
  if (rowCategoryLevel1 !== selectedNode.categoryLevel1) {
    return false
  }
  if (selectedNode.nodeType === 'categoryLevel1') {
    return true
  }
  const rowCategoryLevel2 = normalizeTreeLabel(row.categoryLevel2, PRODUCT_CATALOG_UNCLASSIFIED)
  if (rowCategoryLevel2 !== selectedNode.categoryLevel2) {
    return false
  }
  if (selectedNode.nodeType === 'categoryLevel2') {
    return true
  }
  return normalizeTreeLabel(row.product, PRODUCT_CATALOG_UNNAMED) === selectedNode.product
}

const productCatalogQuickFilter = useTableQuickFilter(
  'dcc.productCatalog.main',
  productCatalogQuickFilterDefinitions,
  queryParams,
  getList
)

const handleProductCatalogSortChange = ({ prop, order }: ProductCatalogSortChange) => {
  queryParams.pageNo = 1
  const sortField = prop || ''
  if (!order || !PRODUCT_CATALOG_SERVER_SORT_FIELDS.has(sortField)) {
    queryParams.sortField = undefined
    queryParams.sortOrder = undefined
    getList()
    return
  }
  queryParams.sortField = sortField
  queryParams.sortOrder = order === 'ascending' ? 'asc' : 'desc'
  getList()
}

const copyProductCatalogBatchRecordTotalRecognitionJson = async (row: DccProductCatalogRespVO) => {
  const { copy, copied, isSupported } = useClipboard({
    legacy: true,
    source: row.batchRecordTotalRecognitionJson || ''
  })
  if (!isSupported) {
    message.error('当前浏览器不支持复制')
    return
  }
  await copy()
  if (unref(copied)) {
    message.success('批记录识别资料已复制')
  }
}

const resetBindingForm = () => {
  bindingProjectCodeSearchSequence++
  bindingProjectCodeLoading.value = false
  bindingProjectCodeOptions.value = []
  bindingFormData.projectCodeId = undefined
  bindingFormData.registrationCertificateId = undefined
  bindingFormData.relationRemark = ''
  bindingCertificateOptions.value = []
  bindingFormRef.value?.resetFields()
}

const openBinding = async (row: DccProductCatalogRespVO) => {
  bindingRow.value = row
  bindingRelations.value = []
  resetBindingForm()
  bindingVisible.value = true
  bindingRelations.value = await getDccDataRelationsByProductCatalogId(row.id)
  if (row.projectCodeId) {
    bindingFormData.projectCodeId = row.projectCodeId
    if (!row.registrationCertificateId && canMaintainBindings.value && canQueryBindingCertificates.value) {
      await handleBindingProjectCodeChange(row.projectCodeId)
    }
    bindingFormData.registrationCertificateId = row.registrationCertificateId || undefined
  } else if (canMaintainBindings.value) {
    await searchBindingProjectCodes(row.projectCode || '')
  }
}

const searchBindingProjectCodes = async (projectCode = '') => {
  const sequence = ++bindingProjectCodeSearchSequence
  bindingProjectCodeLoading.value = true
  try {
    const page = await getProjectCodeOptions({ status: 'ENABLE', projectCode: projectCode.trim() || undefined })
    if (sequence === bindingProjectCodeSearchSequence && bindingVisible.value) {
      bindingProjectCodeOptions.value = page
    }
  } finally {
    if (sequence === bindingProjectCodeSearchSequence) bindingProjectCodeLoading.value = false
  }
}

const handleBindingProjectCodeChange = async (projectCodeId: number | string) => {
  bindingFormData.registrationCertificateId = undefined
  bindingCertificateOptions.value = []
  if (!projectCodeId || !canMaintainBindings.value || !canQueryBindingCertificates.value) return
  bindingCertificateLoading.value = true
  try {
    const page = await getRegistrationCertificatePage({ pageNo: 1, pageSize: 200, projectCodeId, status: 'CURRENT' })
    bindingCertificateOptions.value = page.list
  } finally {
    bindingCertificateLoading.value = false
  }
}

const removeBindings = async () => {
  if (bindingLoading.value || !bindingRelations.value.length) return
  await message.confirm('确认解除当前租户与此目录的已有项目及注册证绑定吗？其他租户的绑定不受影响。')
  bindingLoading.value = true
  try {
    for (const relation of [...bindingRelations.value]) {
      await deleteDccDataRelation(relation.id)
      bindingRelations.value = bindingRelations.value.filter((item) => item.id !== relation.id)
    }
    message.success('已解除绑定')
    bindingVisible.value = false
    await getList()
  } finally {
    bindingLoading.value = false
  }
}

const submitBinding = async () => {
  if (!canMaintainBindings.value) throw new Error('当前账号无关联维护权限')
  if (bindingFormData.registrationCertificateId && !canQueryBindingCertificates.value) throw new Error('当前账号无注册证查询权限')
  const valid = await bindingFormRef.value?.validate()
  if (!valid || !bindingRow.value) return
  bindingLoading.value = true
  try {
    await createDccDataRelation({
      productCatalogId: bindingRow.value.id,
      projectCodeId: bindingFormData.projectCodeId!,
      registrationCertificateId: bindingFormData.registrationCertificateId || undefined,
      relationRemark: bindingFormData.relationRemark.trim() || undefined
    })
    message.success(bindingFormData.registrationCertificateId ? '绑定成功，产品目录已同步注册证数据' : '产品与项目关联成功')
    bindingVisible.value = false
    await getList()
  } finally {
    bindingLoading.value = false
  }
}

const openLinkedProjectCode = (row: DccProductCatalogRespVO) => {
  if (!row.projectCodeId) {
    message.error('当前产品目录缺少绑定的项目代码，无法跳转')
    return
  }
  router.push({
    path: '/mdm/project-code',
    query: { projectCodeId: String(row.projectCodeId) }
  })
}

const openLinkedRegistrationCertificate = (row: DccProductCatalogRespVO) => {
  if (!row.registrationCertificateId || !canOpenCertificate(row.registrationCertificateId)) {
    message.error('当前注册证未绑定或当前账号未获详情页查询授权')
    return
  }
  router.push({
    path: '/mdm/registration-certificate/detail/' + String(row.registrationCertificateId),
    query: {
      projectCodeId: row.projectCodeId ? String(row.projectCodeId) : undefined
    }
  })
}

const openForm = (type: 'create' | 'update', row?: DccProductCatalogRespVO) => {
  formVisible.value = true
  formType.value = type
  resetFormData()
  if (type === 'update' && row) {
    formData.value = {
      dataSource: row.dataSource,
      originalRowNo: row.originalRowNo,
      categoryLevel1: row.categoryLevel1 || '',
      categoryLevel2: row.categoryLevel2 || '',
      productSequence: row.productSequence || '',
      product: row.product || '',
      productCode: row.productCode || '',
      projectName: row.projectName || '',
      projectCode: row.projectCode || '',
      registrationCertificateName: row.registrationCertificateName || '',
      registrationCertificateNumber: row.registrationCertificateNumber || '',
      certificateHolder: row.certificateHolder || '',
      registrationPlace: row.registrationPlace || '',
      effectiveDate: row.effectiveDate || '',
      expiryDate: row.expiryDate || '',
      classification: row.classification || '',
      registrationInfoLink: row.registrationInfoLink || '',
      productStatus: row.productStatus || '',
      remark: row.remark || ''
    }
  }
}

const buildSavePayload = (): DccProductCatalogSaveReqVO => ({
  dataSource: formData.value.dataSource,
  categoryLevel1: formData.value.categoryLevel1,
  categoryLevel2: formData.value.categoryLevel2,
  productSequence: formData.value.productSequence,
  product: formData.value.product,
  productCode: formData.value.productCode,
  projectName: formData.value.projectName,
  projectCode: formData.value.projectCode,
  registrationCertificateName: formData.value.registrationCertificateName,
  registrationCertificateNumber: formData.value.registrationCertificateNumber,
  certificateHolder: formData.value.certificateHolder,
  registrationPlace: formData.value.registrationPlace,
  effectiveDate: formData.value.effectiveDate,
  expiryDate: formData.value.expiryDate,
  classification: formData.value.classification,
  registrationInfoLink: formData.value.registrationInfoLink,
  productStatus: formData.value.productStatus,
  remark: formData.value.remark
})

const submitForm = async () => {
  const valid = await formRef.value?.validate()
  if (!valid) {
    return
  }
  formLoading.value = true
  try {
    if (formType.value === 'create') {
      await createProductCatalog(buildSavePayload())
      message.success('新增产品目录成功')
    } else {
      await updateProductCatalog({
        ...buildSavePayload(),
        originalRowNo: formData.value.originalRowNo
      })
      message.success('编辑产品目录成功')
    }
    formVisible.value = false
    await getList()
  } finally {
    formLoading.value = false
  }
}

const handleDelete = async (row: DccProductCatalogRespVO) => {
  try {
    await message.delConfirm(`确认删除产品目录“${row.product || row.productCode || row.originalRowNo}”吗？`)
  } catch {
    return
  }
  loading.value = true
  try {
    await deleteProductCatalog(row.dataSource, row.originalRowNo)
    message.success('删除产品目录成功')
    await getList()
  } finally {
    loading.value = false
  }
}

const formatProductStatus = (status?: string | null) => {
  const normalized = status?.trim()
  const labels: Record<string, string> = {
    N: '在研(N)',
    S: '在售(S)',
    C: '已取消(C)'
  }
  if (!normalized) {
    return '-'
  }
  return labels[normalized] || normalized
}

watch(() => [route.path, route.query.requestId, route.query.requestOpen, route.query.from],
  consumeProjectProductRequestRoute, { immediate: true })
watch(projectProductDialogVisible, visible => {
  if (!visible) closeProjectProductRequestEntry()
}, { flush: 'sync' })
watch(projectProductActorScope, () => {
  projectProductDialogVisible.value = false
  closeProjectProductRequestEntry()
}, { flush: 'sync' })
onBeforeUnmount(closeProjectProductRequestEntry)

onMounted(async () => {
  await getList()
})

const listColumnFilterDefinitions0 = computed<ListColumnFilterDefinition[]>(() => [
  {
    key: 'productStatus',
    label: '产品状态',
    type: 'text',
    getValue: (row) => [formatProductStatus(row.productStatus)].join(' ')
  }
])
</script>

<style scoped>
:deep(.dcc-product-catalog-actions .cell) {
  display: flex;
  align-items: center;
  gap: 12px;
  overflow: visible;
  white-space: nowrap;
  text-overflow: clip;
}
:deep(.dcc-product-catalog-actions .el-button) {
  flex: 0 0 auto;
  margin-left: 0;
}
.scheme-d-basic-data-page--dcc-product-catalog,
:global(.dcc-product-catalog-dialog) {
  --scheme-d-primary: #008f86;
  --scheme-d-primary-soft: #e6f5f2;
  --el-color-primary: #008f86;
  --el-color-primary-light-3: #4db1aa;
  --el-color-primary-light-5: #80c7c2;
  --el-color-primary-light-7: #b3ddd9;
  --el-color-primary-light-8: #cce9e7;
  --el-color-primary-light-9: #e6f5f2;
  --el-color-primary-dark-2: #00726b;
  min-width: 0;
}

.scheme-d-basic-data-page--dcc-product-catalog :deep(.el-card__body) {
  padding: 12px !important;
}

.dcc-product-catalog-list-template :deep(.unified-list-template__query-form),
.dcc-product-catalog-list-template :deep(.unified-list-template__toolbar) {
  gap: 8px;
}

.dcc-product-catalog-list-template :deep(.el-form-item) {
  margin-bottom: 8px;
}

.dcc-product-catalog-list-template :deep(.el-table__cell) {
  padding: 5px 0;
}

.dcc-product-catalog-list-template :deep(th.el-table__cell) {
  height: 36px;
  background: #f5f8f9;
  font-size: 12px;
}

.dcc-product-catalog-list-template :deep(td.el-table__cell) {
  height: 38px;
}

.dcc-product-catalog-list-template :deep(.el-tree-node__content) {
  height: 31px;
}

:global(.dcc-product-catalog-dialog) {
  max-width: calc(100vw - 24px);
  max-height: calc(100vh - 48px);
  margin-top: 24px;
  display: flex;
  flex-direction: column;
}

:global(.dcc-product-catalog-dialog .el-dialog__body) {
  overflow: auto;
  min-height: 0;
}

:global(.dcc-product-catalog-dialog .el-form-item) {
  margin-bottom: 12px;
}

:global(.dcc-product-catalog-dialog .el-input__wrapper),
:global(.dcc-product-catalog-dialog .el-select__wrapper) {
  min-height: 32px;
}

:global(.dcc-product-catalog-dialog .el-form-item__label) {
  height: auto;
  min-height: 32px;
  line-height: 20px;
  align-items: center;
}

@media (min-width: 1181px) {
  .dcc-product-catalog-list-template.unified-list-template--single-line-toolbar
    :deep(.unified-list-template__query-form) {
    grid-template-columns: minmax(0, 1fr) auto;
  }

  .dcc-product-catalog-list-template.unified-list-template--single-line-toolbar
    :deep(.unified-list-template__multi-filter) {
    min-width: 0;
  }

  .dcc-product-catalog-list-template.unified-list-template--single-line-toolbar
    :deep(.table-multi-filter),
  .dcc-product-catalog-list-template.unified-list-template--single-line-toolbar
    :deep(.table-multi-filter__tabs-empty) {
    min-width: 0;
  }
}

.dcc-product-catalog-split-layout {
  display: grid;
  grid-template-columns: 238px minmax(0, 1fr);
  gap: 8px;
  height: clamp(420px, calc(100vh - 210px), 720px);
  min-height: 0;
}

.dcc-product-catalog-tree-panel {
  display: flex;
  flex-direction: column;
  min-width: 0;
  padding: 10px;
  overflow: hidden;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
}

.dcc-product-catalog-tree-title {
  margin-bottom: 8px;
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.dcc-product-catalog-tree {
  flex: 1;
  min-height: 0;
  overflow: auto;
}

.dcc-product-catalog-detail-panel {
  display: flex;
  flex-direction: column;
  min-width: 0;
  min-height: 0;
}

.dcc-product-catalog-detail-summary {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  min-height: 32px;
  margin-bottom: 8px;
}

.dcc-product-catalog-detail-summary__title {
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.dcc-product-catalog-detail-summary__count {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.dcc-product-catalog-table-shell {
  flex: 1 1 auto;
  min-height: 0;
}

:deep(.dcc-product-catalog-tree-node) {
  display: inline-flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  min-width: 0;
  gap: 8px;
}

:deep(.dcc-product-catalog-tree-node__label) {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

:deep(.dcc-product-catalog-tree-node__count) {
  flex: 0 0 auto;
  padding: 0 6px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  background-color: var(--el-fill-color-light);
  border-radius: 999px;
}

@media (max-width: 700px) {
  .dcc-product-catalog-list-template :deep(.el-table__cell.el-table-fixed-column--right) {
    position: static !important;
  }

  .dcc-product-catalog-list-template :deep(.unified-list-template__toolbar .el-button) {
    margin-left: 0;
  }

  .dcc-product-catalog-split-layout {
    grid-template-columns: minmax(0, 1fr);
    grid-template-rows: 194px minmax(360px, 1fr);
    height: 620px;
  }

  .dcc-product-catalog-list-template :deep(.unified-list-template__query-form) {
    display: flex;
    flex-direction: column;
    align-items: stretch;
  }

  .dcc-product-catalog-list-template :deep(.unified-list-template__toolbar),
  .dcc-product-catalog-list-template :deep(.table-multi-filter__condition-row),
  .dcc-product-catalog-list-template :deep(.el-pagination) {
    flex-wrap: wrap;
    justify-content: flex-start;
    height: auto;
    gap: 8px;
  }

  .dcc-product-catalog-list-template :deep(.el-form-item__content) {
    min-width: 0;
    max-width: 100%;
  }

  :global(.dcc-product-catalog-dialog .el-col-12) {
    flex: 0 0 100%;
    max-width: 100%;
  }


  .dcc-product-catalog-list-template :deep(.table-multi-filter-field) {
    flex-wrap: wrap;
    width: 100%;
    min-width: 0;
    max-width: 100%;
  }

  .dcc-product-catalog-list-template :deep(.table-multi-filter-field__value) {
    flex: 1 1 180px;
    width: auto;
    min-width: 0;
    max-width: 100%;
  }

  .dcc-product-catalog-list-template :deep(.table-multi-filter-field__operator),
  .dcc-product-catalog-list-template :deep(.table-multi-filter__field-select) {
    min-width: 0;
    max-width: 100%;
  }

  .dcc-product-catalog-list-template :deep(.el-pager) {
    display: flex;
    flex-wrap: wrap;
    max-width: 100%;
  }

  .dcc-product-catalog-detail-summary__title,
  :global(.dcc-product-catalog-dialog .el-form-item__content),
  :global(.dcc-product-catalog-dialog .el-descriptions__content) {
    min-width: 0;
    overflow-wrap: anywhere;
  }

  :global(.dcc-product-catalog-dialog .el-select) {
    max-width: 100%;
  }
}

:deep(.dcc-product-catalog-resizable-table .el-table__header-wrapper th.el-table__cell) {
  position: relative;
}

:deep(.dcc-product-catalog-resizable-table .el-table__header-wrapper th.el-table__cell::after) {
  position: absolute;
  top: 0;
  right: 0;
  z-index: 2;
  width: 8px;
  height: 100%;
  content: '';
  cursor: col-resize;
  border-right: 2px solid transparent;
}

:deep(.dcc-product-catalog-resizable-table .el-table__header-wrapper th.el-table__cell:hover::after) {
  border-right-color: var(--el-color-primary);
}

</style>
