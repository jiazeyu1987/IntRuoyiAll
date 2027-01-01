package cn.iocoder.yudao.module.mes.dal.mysql.pro.feedback;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.service.*;
import cn.iocoder.yudao.module.mes.enums.pro.MesProFeedbackStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.*;
import java.util.*;
import static cn.iocoder.yudao.module.bpm.approval.service.ApprovalListFilterSql.*;

/** SQL applies tenant, source-ownership, view-membership, and static filter rules before paging. */
@Mapper
public interface MesFeedbackApprovalQueryMapper {
    // Formal production submissions belong exclusively to report management.
    String FROM = " FROM mes_pro_feedback f ";
    String CREATED = "f.create_time";
    String COMPLETED = "(SELECT MAX(fact.acted_at) FROM " + MesFeedbackApprovalFactMapper.FACTS
            + " fact WHERE fact.tenant_id=f.tenant_id AND fact.feedback_id=f.id AND fact.action IN ('APPROVE','REJECT'))";
    @Select("SELECT COUNT(*)"+FROM+"${ew.customSqlSegment}")
    long count(@Param("ew") QueryWrapper<Long> query);
    @Select("SELECT f.id"+FROM+"${ew.customSqlSegment}")
    List<Long> window(@Param("ew") QueryWrapper<Long> query);

    default QueryWrapperX<Long> query(ApprovalTaskQueryContext context) {
        var q=new QueryWrapperX<Long>();
        q.eq("f.tenant_id",TenantContextHolder.getRequiredTenantId()).eq("f.deleted",false);
        // 两类一线记录均不走旧审批。此处仅排除来源，不将中间工序投影为正式事件。
        q.apply("NOT EXISTS (SELECT 1 FROM mes_pro_process_pool_event e WHERE e.tenant_id=f.tenant_id AND e.deleted=0 AND e.feedback_source_type='MES_PRO_FEEDBACK' AND e.feedback_source_id=f.id AND e.event_type IN ('PRODUCTION_SUBMIT','INTERNAL_SUBMIT'))");
        Long actor=Objects.requireNonNull(context.getLoginUserId(),"APPROVAL_LOGIN_USER_REQUIRED");
        switch(context.getViewType()) {
            case TODO -> { q.eq("f.status",2); if(!context.isGlobalView()) q.eq("f.approve_user_id",actor); }
            case MY_INITIATED -> {
                q.and(states -> states.in("f.status", List.of(2, 3, 4)).or(draft -> draft
                        .eq("f.status", MesProFeedbackStatusEnum.PREPARE.getStatus())
                        .apply("EXISTS (SELECT 1 FROM " + MesFeedbackApprovalFactMapper.FACTS
                                + " fact WHERE fact.tenant_id=f.tenant_id AND fact.feedback_id=f.id"
                                + " AND fact.action='REJECT')")));
                if (!context.isGlobalView()) q.eq("f.feedback_user_id", actor);
            }
            case DONE -> {
                String review = "EXISTS (SELECT 1 FROM " + MesFeedbackApprovalFactMapper.FACTS
                        + " fact WHERE fact.tenant_id=f.tenant_id AND fact.feedback_id=f.id"
                        + " AND fact.action IN ('APPROVE','REJECT')";
                if (context.isGlobalView()) q.apply(review + ")");
                else q.apply(review + " AND fact.actor_id={0})", actor);
            }
            default -> throw new IllegalArgumentException("APPROVAL_VIEW_TYPE_UNSUPPORTED: MES_FEEDBACK");
        }
        if(context.getKeyword()!=null && !context.getKeyword().isEmpty()) q.like("f.code",context.getKeyword());
        var facts=new HashMap<String,String>();
        facts.put("moduleLabel","'生产报工审批'");facts.put("sourceLabel","'生产报工复核任务'");
        facts.put("applicant",userLabel("f.feedback_user_id","f.tenant_id"));
        facts.put("capabilities", "'AUDIT TIMELINE'");
        var params=new PageParam();params.setListFilters(context.getListFilters());
        var all=fields(facts,false);
        var whitelist=new HashMap<String,ListFilterQueryUtils.Field>();
        for(String key:ApprovalListFilterValues.STATIC_KEYS)whitelist.put(key,all.get(key));
        ListFilterQueryUtils.apply(params,q,whitelist);return q;
    }
}
