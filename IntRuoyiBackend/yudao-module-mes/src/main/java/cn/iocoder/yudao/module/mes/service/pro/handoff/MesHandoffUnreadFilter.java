package cn.iocoder.yudao.module.mes.service.pro.handoff;

import cn.iocoder.yudao.module.mes.dal.mysql.pro.handoff.MesHandoffExecutionScope;
import cn.iocoder.yudao.module.system.dal.mysql.notify.NotifyMessageMapper;
import org.springframework.stereotype.Component;

/** 仅让失效的执行交接退出未读提醒；保留原消息、已读事实和 QA、放行通知。 */
@Component
public class MesHandoffUnreadFilter implements NotifyMessageMapper.UnreadFilter {
    private static final String SQL = """
            NOT EXISTS (
                SELECT 1 FROM mes_active_order_handoff_delivery d
                JOIN mes_active_order_handoff_task h ON h.id=d.handoff_task_id AND h.tenant_id=d.tenant_id AND h.deleted=0
                WHERE system_tenant_notify_message.template_code='%s'
                  AND d.tenant_id=system_tenant_notify_message.tenant_id AND d.deleted=0
                  AND d.user_id=system_tenant_notify_message.user_id
                  AND d.business_key=system_tenant_notify_message.business_key
                  AND h.task_type IN %s AND h.notification_only=0
                  AND (h.status<>'TODO' OR NOT %s))
            """.formatted(MesActiveOrderHandoffContract.TEMPLATE, MesHandoffExecutionScope.EXECUTION_TYPES_SQL,
                    MesHandoffExecutionScope.ALIASED_CURRENT_SQL);

    @Override
    public String sql() {
        return SQL;
    }
}
