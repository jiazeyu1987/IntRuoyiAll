package cn.iocoder.yudao.module.system.dal.mysql.notify;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.*;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.module.system.controller.admin.notify.vo.message.NotifyMessageMyPageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.notify.vo.message.NotifyMessagePageReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.notify.NotifyMessageDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Mapper
public interface NotifyMessageMapper extends BaseMapperX<NotifyMessageDO> {

    default NotifyMessageDO selectByBusinessKey(Long tenantId, String businessKey) {
        return selectOne(new LambdaQueryWrapperX<NotifyMessageDO>()
                .eq(NotifyMessageDO::getTenantId, tenantId)
                .eq(NotifyMessageDO::getBusinessKey, businessKey));
    }

    default NotifyMessageDO selectByBusinessKeyForUpdate(Long tenantId, String businessKey) {
        return selectOne(new LambdaQueryWrapperX<NotifyMessageDO>()
                .eq(NotifyMessageDO::getTenantId, tenantId)
                .eq(NotifyMessageDO::getBusinessKey, businessKey)
                .last("FOR UPDATE"));
    }

    default PageResult<NotifyMessageDO> selectPage(NotifyMessagePageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<NotifyMessageDO>()
                .eqIfPresent(NotifyMessageDO::getUserId, reqVO.getUserId())
                .eqIfPresent(NotifyMessageDO::getUserType, reqVO.getUserType())
                .likeIfPresent(NotifyMessageDO::getTemplateCode, reqVO.getTemplateCode())
                .eqIfPresent(NotifyMessageDO::getTemplateType, reqVO.getTemplateType())
                .betweenIfPresent(NotifyMessageDO::getCreateTime, reqVO.getCreateTime())
                .orderByDesc(NotifyMessageDO::getId));
    }

    /** Module-owned fixed predicates. Apply before count and LIMIT, never rewrite historical messages. */
    interface UnreadFilter {
        String sql();
    }

    default PageResult<NotifyMessageDO> selectPage(NotifyMessageMyPageReqVO reqVO, Long userId, Integer userType,
                                                   List<UnreadFilter> filters) {
        var query = new LambdaQueryWrapperX<NotifyMessageDO>();
        if (Boolean.FALSE.equals(reqVO.getReadStatus())) {
            filters.forEach(filter -> query.apply(filter.sql()));
        }
        return selectPage(reqVO, ListFilterQueryUtils.apply(reqVO, query
                .eqIfPresent(NotifyMessageDO::getReadStatus, reqVO.getReadStatus())
                .betweenIfPresent(NotifyMessageDO::getCreateTime, reqVO.getCreateTime())
                .eq(NotifyMessageDO::getUserId, userId)
                .eq(NotifyMessageDO::getUserType, userType)
                .orderByAsc(NotifyMessageDO::getReadStatus)
                .orderByDesc(NotifyMessageDO::getCreateTime)
                .orderByDesc(NotifyMessageDO::getId), java.util.Map.of(
                    "templateNickname",text("template_nickname"), "templateContent",text("template_content"),
                    "createTime",dateTime("create_time"), "readStatus",text("CASE WHEN read_status=1 THEN 'true' ELSE 'false' END")
                )));
    }

    default int updateListRead(Collection<Long> ids, Long userId, Integer userType) {
        return update(new NotifyMessageDO().setReadStatus(true).setReadTime(LocalDateTime.now()),
                new LambdaQueryWrapperX<NotifyMessageDO>()
                        .in(NotifyMessageDO::getId, ids)
                        .eq(NotifyMessageDO::getUserId, userId)
                        .eq(NotifyMessageDO::getUserType, userType)
                        .eq(NotifyMessageDO::getReadStatus, false));
    }

    default int updateListRead(Long userId, Integer userType) {
        return update(new NotifyMessageDO().setReadStatus(true).setReadTime(LocalDateTime.now()),
                new LambdaQueryWrapperX<NotifyMessageDO>()
                        .eq(NotifyMessageDO::getUserId, userId)
                        .eq(NotifyMessageDO::getUserType, userType)
                        .eq(NotifyMessageDO::getReadStatus, false));
    }

    default List<NotifyMessageDO> selectUnreadListByUserIdAndUserType(Long userId, Integer userType, Integer size,
                                                                      List<UnreadFilter> filters) {
        var query = new QueryWrapperX<NotifyMessageDO>();
        filters.forEach(filter -> query.apply(filter.sql()));
        return selectList(query
                .eq("user_id", userId)
                .eq("user_type", userType)
                .eq("read_status", false)
                .orderByDesc("id").limitN(size));
    }

    /** Dedicated CE effective-event query: ordinary messages cannot displace these reminders. */
    default List<NotifyMessageDO> selectUnreadCeEffectiveMessages(Long tenantId, Long userId, Integer userType) {
        return selectList(new QueryWrapperX<NotifyMessageDO>()
                .eq("tenant_id", tenantId)
                .eq("user_id", userId)
                .eq("user_type", userType)
                .eq("read_status", false)
                .eq("template_code", "DCC_REGISTRATION_CERTIFICATE_BUSINESS_EVENT")
                .apply("JSON_UNQUOTE(JSON_EXTRACT(template_params, '$.certificateTypeName')) = {0}", "CE证书")
                .apply("JSON_UNQUOTE(JSON_EXTRACT(template_params, '$.eventType')) IN ({0}, {1}, {2})",
                        "NEW_CERTIFICATE_FORMALIZED", "RENEWAL_CANDIDATE_ACTIVATED", "CHANGE_APPROVAL_RECORDED")
                .orderByDesc("id"));
    }

    default Long selectUnreadCountByUserIdAndUserType(Long userId, Integer userType, List<UnreadFilter> filters) {
        var query = new LambdaQueryWrapperX<NotifyMessageDO>();
        filters.forEach(filter -> query.apply(filter.sql()));
        return selectCount(query
                .eq(NotifyMessageDO::getReadStatus, false)
                .eq(NotifyMessageDO::getUserId, userId)
                .eq(NotifyMessageDO::getUserType, userType));
    }

}
