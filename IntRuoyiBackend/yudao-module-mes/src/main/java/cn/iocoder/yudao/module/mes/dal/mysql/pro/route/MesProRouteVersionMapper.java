package cn.iocoder.yudao.module.mes.dal.mysql.pro.route;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Mapper
public interface MesProRouteVersionMapper extends BaseMapperX<MesProRouteVersionDO> {

    String STATUS_ACTIVE = "ACTIVE";
    String STATUS_DRAFT = "DRAFT";
    String STATUS_PENDING_APPROVAL = "PENDING_APPROVAL";
    String STATUS_READY_TO_PUBLISH = "READY_TO_PUBLISH";

    // 新建和复制时的 V1 也是 ACTIVE，只有正式发布才写入发布时间。升版后仍保留发布历史。
    default boolean hasPublishedVersion(Long routeId) {
        return selectCount(new LambdaQueryWrapperX<MesProRouteVersionDO>()
                .eq(MesProRouteVersionDO::getRouteId, routeId)
                .isNotNull(MesProRouteVersionDO::getPublishedTime)) > 0;
    }

    default MesProRouteVersionDO selectActiveByRouteId(Long routeId) {
        return selectOne(new LambdaQueryWrapperX<MesProRouteVersionDO>()
                .eq(MesProRouteVersionDO::getRouteId, routeId)
                .eq(MesProRouteVersionDO::getActive, Boolean.TRUE)
                .eq(MesProRouteVersionDO::getLifecycleStatus, STATUS_ACTIVE));
    }

    @Select("SELECT * FROM mes_pro_route_version "
            + "WHERE deleted = 0 AND route_id = #{routeId} "
            + "AND active = 1 AND lifecycle_status = 'ACTIVE' "
            + "LIMIT 1 FOR UPDATE")
    MesProRouteVersionDO selectActiveByRouteIdForUpdate(Long routeId);

    @Select("SELECT * FROM mes_pro_route_version "
            + "WHERE deleted = 0 AND route_id = #{routeId} "
            + "ORDER BY id FOR UPDATE")
    List<MesProRouteVersionDO> selectListByRouteIdForUpdate(Long routeId);

    @Select("SELECT v.* FROM mes_pro_route_version v "
            + "INNER JOIN mes_pro_route r ON r.id = v.route_id AND r.deleted = b'0' "
            + "WHERE v.deleted = b'0' AND v.active = b'1' AND v.lifecycle_status = 'ACTIVE'")
    List<MesProRouteVersionDO> selectActiveListWithExistingRoutes();

    @Select("SELECT * FROM mes_pro_route_version WHERE deleted = b'0' AND id = #{id} FOR UPDATE")
    MesProRouteVersionDO selectByIdForUpdate(Long id);

    @Select("SELECT CASE WHEN COUNT(*) = 2 "
            + "AND SUM(CASE WHEN IS_NULLABLE = 'NO' THEN 1 ELSE 0 END) = 2 "
            + "THEN 1 ELSE 0 END FROM information_schema.COLUMNS "
            + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'mes_pro_route_version' "
            + "AND COLUMN_NAME IN ('route_snapshot_sha256', 'route_snapshot_format_version')")
    Integer selectSnapshotIdentityEnforcementReady();

    @Select("SELECT * FROM mes_pro_route_version ORDER BY id")
    @InterceptorIgnore(tenantLine = "true")
    List<MesProRouteVersionDO> selectAllPhysicalRows();

    @Update("UPDATE mes_pro_route_version "
            + "SET route_snapshot_sha256 = #{routeSnapshotSha256}, "
            + "route_snapshot_format_version = #{routeSnapshotFormatVersion}, update_time = CURRENT_TIMESTAMP "
            + "WHERE id = #{id}")
    @InterceptorIgnore(tenantLine = "true")
    int updateSnapshotIdentityPhysical(MesProRouteVersionDO update);

    default MesProRouteVersionDO selectByRouteIdAndVersionNo(Long routeId, String versionNo) {
        return selectOne(new LambdaQueryWrapperX<MesProRouteVersionDO>()
                .eq(MesProRouteVersionDO::getRouteId, routeId)
                .eq(MesProRouteVersionDO::getVersionNo, versionNo));
    }

    default List<MesProRouteVersionDO> selectListByRouteId(Long routeId) {
        return selectList(new LambdaQueryWrapperX<MesProRouteVersionDO>()
                .eq(MesProRouteVersionDO::getRouteId, routeId)
                .orderByDesc(MesProRouteVersionDO::getId));
    }

    default List<MesProRouteVersionDO> selectListByRouteIds(Collection<Long> routeIds) {
        if (routeIds == null || routeIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<MesProRouteVersionDO>()
                .in(MesProRouteVersionDO::getRouteId, routeIds)
                .orderByDesc(MesProRouteVersionDO::getId));
    }

    default List<MesProRouteVersionDO> selectSopVersions(Collection<Long> routeIds, boolean history) {
        if (routeIds.isEmpty()) return List.of();
        return selectList(new LambdaQueryWrapperX<MesProRouteVersionDO>()
                .in(MesProRouteVersionDO::getRouteId, routeIds)
                .eq(MesProRouteVersionDO::getLifecycleStatus, history ? "SUPERSEDED" : "ACTIVE")
                .orderByDesc(MesProRouteVersionDO::getPublishedTime, MesProRouteVersionDO::getId));
    }

    default MesProRouteVersionDO selectOpenCandidateByRouteId(Long routeId) {
        return selectOne(new LambdaQueryWrapperX<MesProRouteVersionDO>()
                .eq(MesProRouteVersionDO::getRouteId, routeId)
                .eq(MesProRouteVersionDO::getActive, Boolean.FALSE)
                .in(MesProRouteVersionDO::getLifecycleStatus,
                        List.of(STATUS_DRAFT, STATUS_PENDING_APPROVAL, STATUS_READY_TO_PUBLISH))
                .orderByDesc(MesProRouteVersionDO::getId));
    }

    default Long countOpenCandidatesByRouteId(Long routeId) {
        return selectCount(new LambdaQueryWrapperX<MesProRouteVersionDO>()
                .eq(MesProRouteVersionDO::getRouteId, routeId)
                .eq(MesProRouteVersionDO::getActive, Boolean.FALSE)
                .in(MesProRouteVersionDO::getLifecycleStatus,
                        List.of(STATUS_DRAFT, STATUS_PENDING_APPROVAL, STATUS_READY_TO_PUBLISH)));
    }

    default MesProRouteVersionDO selectByApprovalProcessInstanceId(String approvalProcessInstanceId) {
        return selectOne(new LambdaQueryWrapperX<MesProRouteVersionDO>()
                .eq(MesProRouteVersionDO::getApprovalProcessInstanceId, approvalProcessInstanceId));
    }

    default int updateApprovalFieldsToDraft(Long id) {
        return update(null, new LambdaUpdateWrapper<MesProRouteVersionDO>()
                .eq(MesProRouteVersionDO::getId, id)
                .set(MesProRouteVersionDO::getLifecycleStatus, STATUS_DRAFT)
                .set(MesProRouteVersionDO::getSubmittedBy, null)
                .set(MesProRouteVersionDO::getSubmittedTime, null)
                .set(MesProRouteVersionDO::getApprovalProcessInstanceId, null));
    }

    default int deactivateById(Long id) {
        return update(null, new LambdaUpdateWrapper<MesProRouteVersionDO>()
                .eq(MesProRouteVersionDO::getId, id)
                .set(MesProRouteVersionDO::getActive, Boolean.FALSE));
    }

    @Select("SELECT version_no FROM mes_pro_route_version "
            + "WHERE deleted = b'0' AND route_id = #{routeId} "
            + "ORDER BY CAST(SUBSTRING_INDEX(version_no, 'V', -1) AS UNSIGNED) DESC, id DESC "
            + "LIMIT 1")
    String selectMaxVersionNoByRouteId(Long routeId);

}
