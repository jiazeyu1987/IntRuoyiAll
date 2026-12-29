package cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListGroupRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesKingdeeProductionMaterialListPageReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesKingdeeProductionMaterialListDO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

/**
 * ERP 生产用料清单同步明细 Mapper
 *
 * @author Codex
 */
@Mapper
public interface MesKingdeeProductionMaterialListMapper extends BaseMapperX<MesKingdeeProductionMaterialListDO> {

    // Display and filtering read the same once-per-bill summary. Do not inline
    // a correlated aggregation here: contains/eq would repeat it for every bill.
    String PRODUCTION_ORDER_SUMMARY_SQL = "order_summaries.production_order_summary";
    com.fasterxml.jackson.databind.ObjectMapper GROUP_FILTER_JSON = new com.fasterxml.jackson.databind.ObjectMapper()
            .enable(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    boolean hasDeleteDependencies(@Param("tenantId") Long tenantId, @Param("sourceBillNo") String sourceBillNo);

    // 整单删除后唯一索引仍保留原业务键。同步时按本租户的删除标记跳过整单，避免重复插入或只恢复部分明细。
    default java.util.Set<String> deletedSourceBills(Collection<String> billNos) {
        if (billNos.isEmpty()) return java.util.Set.of();
        return selectDeletedSourceBills(
                cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId(), billNos);
    }

    @org.apache.ibatis.annotations.Select("""
            <script>
            SELECT DISTINCT source_bill_no FROM mes_kingdee_production_material_list
            WHERE tenant_id = #{tenantId} AND deleted = 1 AND source_bill_no IN
            <foreach collection="billNos" item="billNo" open="(" separator="," close=")">#{billNo}</foreach>
            </script>
            """)
    java.util.Set<String> selectDeletedSourceBills(@Param("tenantId") Long tenantId,
                                                  @Param("billNos") Collection<String> billNos);

    default java.util.Set<String> localSourceBills(Collection<String> billNos) {
        if (billNos.isEmpty()) return java.util.Set.of();
        return selectLocalSourceBills(
                cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.getRequiredTenantId(), billNos);
    }

    @org.apache.ibatis.annotations.Select("""
            <script>
            SELECT DISTINCT source_bill_no FROM mes_kingdee_production_material_list
            WHERE tenant_id = #{tenantId} AND deleted = 0 AND source_form_id = 'LOCAL_MANUAL' AND source_bill_no IN
            <foreach collection="billNos" item="billNo" open="(" separator="," close=")">#{billNo}</foreach>
            </script>
            """)
    java.util.Set<String> selectLocalSourceBills(@Param("tenantId") Long tenantId,
                                                @Param("billNos") Collection<String> billNos);

    default int softDeleteBill(Long tenantId, String sourceBillNo) {
        return delete(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<MesKingdeeProductionMaterialListDO>()
                .eq("tenant_id", tenantId).eq("source_bill_no", sourceBillNo));
    }

    int refreshWorkOrderLinks(@Param("tenantId") Long tenantId);

    default List<MesKingdeeProductionMaterialListDO> selectBillForEdit(Long tenantId, String sourceBillNo,
                                                                      boolean forUpdate) {
        var query = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<MesKingdeeProductionMaterialListDO>()
                .eq("tenant_id", tenantId).eq("source_bill_no", sourceBillNo).orderByAsc("id");
        if (forUpdate) query.last("FOR UPDATE");
        return selectList(query);
    }

    default int updateEditableFields(Long tenantId, String sourceBillNo,
            cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.kingdee.MesProductionMaterialListUpdateReqVO.Detail detail) {
        // 显式 set 保证清空日期、图号、分子和分母也实际落库。
        var update = new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<MesKingdeeProductionMaterialListDO>()
                .eq("tenant_id", tenantId).eq("source_bill_no", sourceBillNo).eq("id", detail.getId())
                .set("required_quantity", detail.getRequiredQuantity()).set("numerator", detail.getNumerator())
                .set("denominator", detail.getDenominator()).set("demand_time", detail.getDemandTime())
                .set("drawing_number", detail.getDrawingNumber());
        return update(new MesKingdeeProductionMaterialListDO(), update);
    }


    IPage<MesKingdeeProductionMaterialListGroupRespVO> selectGroupPage(
            IPage<MesKingdeeProductionMaterialListGroupRespVO> page,
            @Param("reqVO") MesKingdeeProductionMaterialListPageReqVO reqVO,
            @Param("ew") com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> filters,
            @Param("billFilters") com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> billFilters);

    Long selectGroupCount(@Param("reqVO") MesKingdeeProductionMaterialListPageReqVO reqVO,
            @Param("ew") com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> filters,
            @Param("billFilters") com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> billFilters);

    class GroupPageRow extends MesKingdeeProductionMaterialListGroupRespVO {
        @com.fasterxml.jackson.annotation.JsonIgnore
        private long matchedBillCount;

        public long getMatchedBillCount() { return matchedBillCount; }
        public void setMatchedBillCount(long matchedBillCount) { this.matchedBillCount = matchedBillCount; }
    }

    class OrderBillFilters extends com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> {
        private final List<String> orderFragments = new java.util.ArrayList<>();

        public List<String> getOrderFragments() {
            return orderFragments;
        }
    }

    List<MesKingdeeProductionMaterialListGroupRespVO> selectGroupList(
            @Param("reqVO") MesKingdeeProductionMaterialListPageReqVO reqVO,
            @Param("ew") com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> filters,
            @Param("billFilters") com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> billFilters);

    List<MesKingdeeProductionMaterialListDO> selectGroupProductionOrders(
            @Param("sourceBillNos") Collection<String> sourceBillNos);

    static boolean filtersProductionOrderSummary(
            com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> filters) {
        // Inspect only the server-owned SQL expression. User values are bound parameters.
        return filters.getSqlSegment().contains(PRODUCTION_ORDER_SUMMARY_SQL);
    }

    default PageResult<MesKingdeeProductionMaterialListDO> selectPage(
            MesKingdeeProductionMaterialListPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<MesKingdeeProductionMaterialListDO>()
                .eqIfPresent(MesKingdeeProductionMaterialListDO::getSourceBillNo, reqVO.getSyncCode())
                .likeIfPresent(MesKingdeeProductionMaterialListDO::getSourceBillNo, reqVO.getSourceBillNo())
                .likeIfPresent(MesKingdeeProductionMaterialListDO::getProductCode, reqVO.getProductCode())
                .eqIfPresent(MesKingdeeProductionMaterialListDO::getProductionOrderNo, reqVO.getProductionOrderNo())
                .likeIfPresent(MesKingdeeProductionMaterialListDO::getChildMaterialCode, reqVO.getChildMaterialCode())
                .likeIfPresent(MesKingdeeProductionMaterialListDO::getChildMaterialName, reqVO.getChildMaterialName())
                .betweenIfPresent(MesKingdeeProductionMaterialListDO::getSourceModifyTime, reqVO.getSourceModifyTime())
                .betweenIfPresent(MesKingdeeProductionMaterialListDO::getLastSyncTime, reqVO.getLastSyncTime())
                .orderByDesc(MesKingdeeProductionMaterialListDO::getSourceModifyTime)
                .orderByDesc(MesKingdeeProductionMaterialListDO::getId));
    }

    default List<MesKingdeeProductionMaterialListDO> selectBySourceLines(
            Collection<MesKingdeeProductionMaterialListDO> keys) {
        List<MesKingdeeProductionMaterialListDO> keyList = new java.util.ArrayList<>(keys);
        List<MesKingdeeProductionMaterialListDO> result = new java.util.ArrayList<>();
        // Bound expression depth: the configured JSQLParser serialization cache overflows on 1000 ORs.
        for (int offset = 0; offset < keyList.size(); offset += 100) {
            List<MesKingdeeProductionMaterialListDO> batch = keyList.subList(offset, Math.min(offset + 100, keyList.size()));
            LambdaQueryWrapperX<MesKingdeeProductionMaterialListDO> query = new LambdaQueryWrapperX<>();
            // Existing payloads can be large; deduplication/backfill needs only these columns.
            query.select(MesKingdeeProductionMaterialListDO::getId,
                    MesKingdeeProductionMaterialListDO::getSourceBillNo,
                    MesKingdeeProductionMaterialListDO::getProductionOrderNo,
                    MesKingdeeProductionMaterialListDO::getProductionOrderLineNo,
                    MesKingdeeProductionMaterialListDO::getChildMaterialCode,
                    MesKingdeeProductionMaterialListDO::getDrawingNumber,
                    MesKingdeeProductionMaterialListDO::getDemandTime,
                    MesKingdeeProductionMaterialListDO::getSourceCreateTime);
            query.and(group -> batch.forEach(key -> group.or(line -> line
                    .eq(MesKingdeeProductionMaterialListDO::getSourceBillNo, key.getSourceBillNo())
                    .eq(MesKingdeeProductionMaterialListDO::getProductionOrderNo, key.getProductionOrderNo())
                    .eq(MesKingdeeProductionMaterialListDO::getProductionOrderLineNo, key.getProductionOrderLineNo())
                    .eq(MesKingdeeProductionMaterialListDO::getChildMaterialCode, key.getChildMaterialCode()))));
            result.addAll(selectList(query));
        }
        return result;
    }

    default MesKingdeeProductionMaterialListDO selectBySourceLine(String sourceBillNo, String productionOrderNo,
                                                                  Integer productionOrderLineNo,
                                                                  String childMaterialCode) {
        return selectOne(new LambdaQueryWrapperX<MesKingdeeProductionMaterialListDO>()
                .eq(MesKingdeeProductionMaterialListDO::getSourceBillNo, sourceBillNo)
                .eq(MesKingdeeProductionMaterialListDO::getProductionOrderNo, productionOrderNo)
                .eq(MesKingdeeProductionMaterialListDO::getProductionOrderLineNo, productionOrderLineNo)
                .eq(MesKingdeeProductionMaterialListDO::getChildMaterialCode, childMaterialCode));
    }

    default List<MesKingdeeProductionMaterialListDO> selectListByProductionOrderNo(String productionOrderNo) {
        return selectList(new LambdaQueryWrapperX<MesKingdeeProductionMaterialListDO>()
                .eq(MesKingdeeProductionMaterialListDO::getProductionOrderNo, productionOrderNo)
                .orderByAsc(MesKingdeeProductionMaterialListDO::getProductionOrderLineNo)
                .orderByAsc(MesKingdeeProductionMaterialListDO::getId));
    }

    default List<MesKingdeeProductionMaterialListDO> selectListByProductCode(String productCode) {
        return selectList(new LambdaQueryWrapperX<MesKingdeeProductionMaterialListDO>()
                .eq(MesKingdeeProductionMaterialListDO::getProductCode, productCode)
                .orderByAsc(MesKingdeeProductionMaterialListDO::getProductionOrderNo)
                .orderByAsc(MesKingdeeProductionMaterialListDO::getProductionOrderLineNo)
                .orderByAsc(MesKingdeeProductionMaterialListDO::getId));
    }

    default List<MesKingdeeProductionMaterialListDO> selectListByWorkOrderId(Long workOrderId) {
        return selectList(new LambdaQueryWrapperX<MesKingdeeProductionMaterialListDO>()
                .eq(MesKingdeeProductionMaterialListDO::getWorkOrderId, workOrderId)
                .orderByAsc(MesKingdeeProductionMaterialListDO::getId));
    }

    default List<MesKingdeeProductionMaterialListDO> selectListByWorkOrderIds(Collection<Long> workOrderIds) {
        return selectList(new LambdaQueryWrapperX<MesKingdeeProductionMaterialListDO>()
                .inIfPresent(MesKingdeeProductionMaterialListDO::getWorkOrderId, workOrderIds)
                .orderByAsc(MesKingdeeProductionMaterialListDO::getWorkOrderId)
                .orderByAsc(MesKingdeeProductionMaterialListDO::getId));
    }

    default List<MesKingdeeProductionMaterialListDO> selectListBySourceBillNo(String sourceBillNo) {
        return selectList(new LambdaQueryWrapperX<MesKingdeeProductionMaterialListDO>()
                .eq(MesKingdeeProductionMaterialListDO::getSourceBillNo, sourceBillNo)
                .orderByAsc(MesKingdeeProductionMaterialListDO::getProductionOrderLineNo)
                .orderByAsc(MesKingdeeProductionMaterialListDO::getId));
    }


    static com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> groupFilters(
            MesKingdeeProductionMaterialListPageReqVO reqVO) {
        return groupQueryFilters(reqVO).outerFilters();
    }

    record GroupQueryFilters(com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> outerFilters,
                             com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> billFilters) { }

    static GroupQueryFilters groupQueryFilters(MesKingdeeProductionMaterialListPageReqVO reqVO) {
        var fields = java.util.Map.ofEntries(
                java.util.Map.entry("productCode", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.textCollection("COALESCE(JSON_UNQUOTE(CONCAT(CHAR(34), REPLACE(SUBSTRING(CAST((SELECT JSON_ARRAYAGG(COALESCE(i.product_code, '')) OVER (ORDER BY i.id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0 LIMIT 1) AS CHAR), 3, CHAR_LENGTH(CAST((SELECT JSON_ARRAYAGG(COALESCE(i.product_code, '')) OVER (ORDER BY i.id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0 LIMIT 1) AS CHAR))-4), CONCAT(CHAR(34), ', ', CHAR(34)), ' '), CHAR(34))), '')", "SELECT 1 FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0", "i.product_code")),
                java.util.Map.entry("productionOrderNo", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.textCollection("COALESCE(JSON_UNQUOTE(CONCAT(CHAR(34), REPLACE(SUBSTRING(CAST((SELECT JSON_ARRAYAGG(COALESCE(i.production_order_no, '')) OVER (ORDER BY i.id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0 LIMIT 1) AS CHAR), 3, CHAR_LENGTH(CAST((SELECT JSON_ARRAYAGG(COALESCE(i.production_order_no, '')) OVER (ORDER BY i.id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0 LIMIT 1) AS CHAR))-4), CONCAT(CHAR(34), ', ', CHAR(34)), ' '), CHAR(34))), '')", "SELECT 1 FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0", "i.production_order_no")),
                java.util.Map.entry("childMaterialCode", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.textCollection("COALESCE(JSON_UNQUOTE(CONCAT(CHAR(34), REPLACE(SUBSTRING(CAST((SELECT JSON_ARRAYAGG(COALESCE(i.child_material_code, '')) OVER (ORDER BY i.id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0 LIMIT 1) AS CHAR), 3, CHAR_LENGTH(CAST((SELECT JSON_ARRAYAGG(COALESCE(i.child_material_code, '')) OVER (ORDER BY i.id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0 LIMIT 1) AS CHAR))-4), CONCAT(CHAR(34), ', ', CHAR(34)), ' '), CHAR(34))), '')", "SELECT 1 FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0", "i.child_material_code")),
                java.util.Map.entry("childMaterialName", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.textCollection("COALESCE(JSON_UNQUOTE(CONCAT(CHAR(34), REPLACE(SUBSTRING(CAST((SELECT JSON_ARRAYAGG(COALESCE(i.child_material_name, '')) OVER (ORDER BY i.id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0 LIMIT 1) AS CHAR), 3, CHAR_LENGTH(CAST((SELECT JSON_ARRAYAGG(COALESCE(i.child_material_name, '')) OVER (ORDER BY i.id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0 LIMIT 1) AS CHAR))-4), CONCAT(CHAR(34), ', ', CHAR(34)), ' '), CHAR(34))), '')", "SELECT 1 FROM mes_kingdee_production_material_list i WHERE i.source_bill_no=summary.source_bill_no AND i.tenant_id=summary.tenant_id AND i.deleted=0", "i.child_material_name")),
                java.util.Map.entry("sourceBillNo", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.text("summary.source_bill_no")),
                java.util.Map.entry("lineCount", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.number("summary.line_count")),
                java.util.Map.entry("sourceModifyTime", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.dateTime("summary.source_modify_time")),
                java.util.Map.entry("lastSyncTime", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.dateTime("summary.last_sync_time")),
                java.util.Map.entry("productionOrderSummary", cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.text("CONCAT(COALESCE(" + PRODUCTION_ORDER_SUMMARY_SQL + ", ''), ' ', COALESCE(" + PRODUCTION_ORDER_SUMMARY_SQL + ", '无'), ' ', summary.production_order_count)"))
        );
        var remaining = GROUP_FILTER_JSON.createArrayNode();
        var billFilters = new OrderBillFilters();
        billFilters.setParamAlias("billFilters");
        for (var filter : listFilterNodes(reqVO)) {
            if (isOrderFragmentFilter(filter)) {
                String fragment = filter.get("value").asText().trim().toLowerCase(java.util.Locale.ROOT);
                billFilters.getOrderFragments().add("%" + fragment + "%");
                // Match active rows after selecting candidate bills through the narrow source-key index.
                billFilters.apply("MAX(CASE WHEN LOWER(base.production_order_no) LIKE {0} THEN 1 ELSE 0 END)=1",
                        "%" + fragment + "%");
            }
            else remaining.add(filter);
        }
        var outerRequest = new MesKingdeeProductionMaterialListPageReqVO();
        outerRequest.setListFilters(remaining.toString());
        return new GroupQueryFilters(cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.wrapper(outerRequest, fields),
                billFilters);
    }

    static com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Object> groupBillFilters(
            MesKingdeeProductionMaterialListPageReqVO reqVO) {
        return groupQueryFilters(reqVO).billFilters();
    }

    private static com.fasterxml.jackson.databind.JsonNode listFilterNodes(
            MesKingdeeProductionMaterialListPageReqVO request) {
        var json = GROUP_FILTER_JSON;
        if (request.getListFilters() == null || request.getListFilters().isBlank()) return json.createArrayNode();
        try {
            var filters = json.readTree(request.getListFilters());
            if (filters == null || !filters.isArray()) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                        "列表筛选条件必须是 JSON 数组");
            }
            for (var filter : filters) {
                if (!filter.isObject() || !filter.path("key").isTextual()
                        || !filter.path("operator").isTextual() || !filter.has("value")) {
                    throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                            "列表筛选条件缺少 key、operator 或 value");
                }
            }
            return filters;
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                    "列表筛选条件必须是有效 JSON 数组");
        }
    }

    private static boolean isOrderFragmentFilter(com.fasterxml.jackson.databind.JsonNode filter) {
        if (!"productionOrderSummary".equals(filter.path("key").asText())
                || !"contains".equals(filter.path("operator").asText()) || !filter.path("value").isTextual()) return false;
        String value = filter.get("value").asText().trim();
        // Such a fragment cannot span the display's '、' / space separators or
        // match the numeric count / '无'. Each condition may match a different order.
        return value.matches("[A-Za-z0-9-]+") && value.matches(".*[A-Za-z].*");
    }
}
