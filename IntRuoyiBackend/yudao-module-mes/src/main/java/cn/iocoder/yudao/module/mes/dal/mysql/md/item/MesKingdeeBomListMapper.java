package cn.iocoder.yudao.module.mes.dal.mysql.md.item;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListParentRespVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesKingdeeBomListDO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.*;

@Mapper
public interface MesKingdeeBomListMapper extends BaseMapperX<MesKingdeeBomListDO> {

    default int deleteTenantRow(Long id, Long tenantId) {
        return delete(new LambdaQueryWrapperX<MesKingdeeBomListDO>()
                .eq(MesKingdeeBomListDO::getId, id).apply("tenant_id = {0}", tenantId));
    }

    default MesKingdeeBomListDO selectTenantRow(Long id, Long tenantId, boolean lock) {
        var query = new LambdaQueryWrapperX<MesKingdeeBomListDO>()
                .eq(MesKingdeeBomListDO::getId, id).apply("tenant_id = {0}", tenantId);
        if (lock) query.last("FOR UPDATE");
        return selectOne(query);
    }

    default int updateBusiness(Long id, Long tenantId,
            cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListUpdateReqVO request) {
        return update(new MesKingdeeBomListDO(), new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<MesKingdeeBomListDO>()
                .eq(MesKingdeeBomListDO::getId, id).apply("tenant_id = {0}", tenantId)
                .set(MesKingdeeBomListDO::getChildMaterialCode, request.getChildMaterialCode())
                .set(MesKingdeeBomListDO::getChildMaterialName, request.getChildMaterialName())
                .set(MesKingdeeBomListDO::getChildMaterialSpecification, request.getChildMaterialSpecification())
                .set(MesKingdeeBomListDO::getChildUnitName, request.getChildUnitName())
                .set(MesKingdeeBomListDO::getNumerator, request.getNumerator())
                .set(MesKingdeeBomListDO::getDenominator, request.getDenominator()));
    }

    default java.util.Set<String> deletedLineKeys(String fid) {
        return selectDeletedLineKeys(TenantContextHolder.getRequiredTenantId(), fid);
    }

    @Select("""
            SELECT source_line_key FROM mes_kingdee_bom_list WHERE tenant_id = #{tenantId}
              AND source_form_id = 'ENG_BOM' AND source_fid = #{fid} AND deleted = 1
            """)
    java.util.Set<String> selectDeletedLineKeys(@Param("tenantId") Long tenantId, @Param("fid") String fid);

    default boolean hasLocalVersion(String number) {
        return selectCount(new LambdaQueryWrapperX<MesKingdeeBomListDO>()
                .eq(MesKingdeeBomListDO::getSourceFormId, "LOCAL_MANUAL")
                .eq(MesKingdeeBomListDO::getBomNumber, number)) > 0;
    }

    default Long countBySourceFid(String fid) {
        return selectCount(MesKingdeeBomListDO::getSourceFid, fid);
    }

    @org.apache.ibatis.annotations.Delete("DELETE FROM mes_kingdee_bom_list WHERE source_fid = #{fid} AND deleted = 0 AND source_form_id = 'ENG_BOM'")
    int deleteBySourceFid(@org.apache.ibatis.annotations.Param("fid") String fid);

    static LambdaQueryWrapper<MesKingdeeBomListDO> filteredLines(MesKingdeeBomListPageReqVO reqVO) {
        return apply(reqVO, new LambdaQueryWrapperX<MesKingdeeBomListDO>()
                .eqIfPresent(MesKingdeeBomListDO::getParentMaterialCode, reqVO.getSyncCode())
                .likeIfPresent(MesKingdeeBomListDO::getBomNumber, reqVO.getBomNumber())
                .likeIfPresent(MesKingdeeBomListDO::getParentMaterialCode, reqVO.getParentMaterialCode())
                .likeIfPresent(MesKingdeeBomListDO::getParentMaterialName, reqVO.getParentMaterialName())
                .likeIfPresent(MesKingdeeBomListDO::getChildMaterialCode, reqVO.getChildMaterialCode())
                .likeIfPresent(MesKingdeeBomListDO::getChildMaterialName, reqVO.getChildMaterialName())
                .apply("tenant_id = {0}", TenantContextHolder.getRequiredTenantId()), listFilterFields());
    }

    default PageResult<MesKingdeeBomListParentRespVO> selectPage(MesKingdeeBomListPageReqVO reqVO) {
        var filters = filteredLines(reqVO);
        long offset = (reqVO.getPageNo() - 1L) * reqVO.getPageSize();
        var parents = selectParents(filters, offset, reqVO.getPageSize());
        // 窗口计数在分组之后、分页之前执行。只有越界页没有记录可携带总数。
        if (parents.isEmpty()) {
            return new PageResult<>(parents, offset == 0 ? 0L : countParents(filters));
        }
        return new PageResult<>(parents, parents.get(0).getMatchedParentCount());
    }

    @Select("""
            SELECT parent_material_code, MAX(parent_material_name) AS parent_material_name,
                   COUNT(*) AS line_count, COUNT(*) OVER () AS matched_parent_count
            FROM mes_kingdee_bom_list
            WHERE deleted = 0 AND ${ew.sqlSegment}
            GROUP BY parent_material_code
            ORDER BY MAX(CASE WHEN source_form_id = 'LOCAL_MANUAL' THEN create_time ELSE source_modify_time END) DESC,
                     MAX(id) DESC
            LIMIT #{limit} OFFSET #{offset}
            """)
    List<MesKingdeeBomListParentRespVO> selectParents(@Param("ew") LambdaQueryWrapper<MesKingdeeBomListDO> filters,
                                                       @Param("offset") long offset, @Param("limit") int limit);

    @Select("""
            SELECT COUNT(DISTINCT parent_material_code) FROM mes_kingdee_bom_list
            WHERE deleted = 0 AND ${ew.sqlSegment}
            """)
    long countParents(@Param("ew") LambdaQueryWrapper<MesKingdeeBomListDO> filters);

    default List<MesKingdeeBomListDO> selectDetails(String parentCode, MesKingdeeBomListPageReqVO reqVO) {
        return selectList(filteredLines(reqVO)
                .select(MesKingdeeBomListDO.class, field -> !"rawPayload".equals(field.getProperty()))
                .eq(MesKingdeeBomListDO::getParentMaterialCode, parentCode)
                .orderByAsc(MesKingdeeBomListDO::getBomNumber, MesKingdeeBomListDO::getLineNo,
                        MesKingdeeBomListDO::getId));
    }

    default MesKingdeeBomListDO selectBySourceLine(String sourceFid, String sourceLineKey) {
        return selectOne(new LambdaQueryWrapperX<MesKingdeeBomListDO>()
                .eq(MesKingdeeBomListDO::getSourceFid, sourceFid)
                .eq(MesKingdeeBomListDO::getSourceLineKey, sourceLineKey));
    }


    static java.util.Map<String, cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field> listFilterFields() {
        return java.util.Map.ofEntries(
                java.util.Map.entry("id", number("mes_kingdee_bom_list.id")),
                java.util.Map.entry("sourceFormId", text("mes_kingdee_bom_list.source_form_id")),
                java.util.Map.entry("sourceFid", text("mes_kingdee_bom_list.source_fid")),
                java.util.Map.entry("sourceLineKey", text("mes_kingdee_bom_list.source_line_key")),
                java.util.Map.entry("bomNumber", text("mes_kingdee_bom_list.bom_number")),
                java.util.Map.entry("bomType", text("mes_kingdee_bom_list.bom_type")),
                java.util.Map.entry("documentStatus", text("mes_kingdee_bom_list.document_status")),
                java.util.Map.entry("parentMaterialCode", text("mes_kingdee_bom_list.parent_material_code")),
                java.util.Map.entry("parentMaterialName", text("mes_kingdee_bom_list.parent_material_name")),
                java.util.Map.entry("parentMaterialSpecification", text("mes_kingdee_bom_list.parent_material_specification")),
                java.util.Map.entry("parentQuantity", number("mes_kingdee_bom_list.parent_quantity")),
                java.util.Map.entry("lineNo", number("mes_kingdee_bom_list.line_no")),
                java.util.Map.entry("childMaterialCode", text("mes_kingdee_bom_list.child_material_code")),
                java.util.Map.entry("childMaterialName", text("mes_kingdee_bom_list.child_material_name")),
                java.util.Map.entry("childMaterialSpecification", text("mes_kingdee_bom_list.child_material_specification")),
                java.util.Map.entry("childUnitName", text("mes_kingdee_bom_list.child_unit_name")),
                java.util.Map.entry("numerator", number("mes_kingdee_bom_list.numerator")),
                java.util.Map.entry("denominator", number("mes_kingdee_bom_list.denominator")),
                java.util.Map.entry("sourceModifyTime", dateTime("mes_kingdee_bom_list.source_modify_time")),
                java.util.Map.entry("lastSyncTime", dateTime("mes_kingdee_bom_list.last_sync_time")),
                java.util.Map.entry("createTime", dateTime("mes_kingdee_bom_list.create_time")));
    }
}
