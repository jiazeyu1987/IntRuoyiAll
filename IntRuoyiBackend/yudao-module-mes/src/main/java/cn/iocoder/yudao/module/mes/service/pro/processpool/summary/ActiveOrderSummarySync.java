package cn.iocoder.yudao.module.mes.service.pro.processpool.summary;

import lombok.RequiredArgsConstructor;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.plugin.Interceptor;
import org.apache.ibatis.plugin.Intercepts;
import org.apache.ibatis.plugin.Invocation;
import org.apache.ibatis.plugin.Signature;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.Statement;
import java.util.regex.Pattern;

/** The triggers identify affected keys, including old and new owners of moved allocations.
 * Register once per physical Spring transaction, not once per row or nested service call. */
@Component
@RequiredArgsConstructor
@Intercepts({
        @Signature(type = StatementHandler.class, method = "update", args = Statement.class),
        @Signature(type = StatementHandler.class, method = "batch", args = Statement.class)
})
public class ActiveOrderSummarySync implements Interceptor {
    private static final Pattern SOURCE = Pattern.compile("(?i)\\b(?:mes_pro_process_pool_(?:active_order|"
            + "active_order_process_snapshot|active_order_release_application|report_allocation|order_process_completion|"
            + "work_order_abnormal|submission_review|event)|mes_pqc_inspection_task|"
            + "mes_pro_edhr_nonconformance_review|mes_pro_work_order|mes_md_item|mes_pro_route(?:_version)?|"
            + "mes_qa_inspection_regulation(?:_version|_process|_item)?|dcc_project_code|system_users)\\b");
    private final ObjectProvider<ActiveOrderSummaryWriter> writer;

    @Override
    public Object intercept(Invocation invocation) throws Throwable {
        var handler = (StatementHandler) invocation.getTarget();
        if (!SOURCE.matcher(handler.getBoundSql().getSql()).find()) return invocation.proceed();
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            if (TransactionSynchronizationManager.getSynchronizations().stream().noneMatch(Sync.class::isInstance)) {
                TransactionSynchronizationManager.registerSynchronization(new Sync());
            }
            return invocation.proceed();
        }
        // An autocommit statement has no beforeCommit hook. Finish its committed keys before returning.
        var statement = (Statement) invocation.getArgs()[0];
        if (!statement.getConnection().getAutoCommit() || invocation.getMethod().getName().equals("batch")) {
            throw new IllegalStateException("批量更新活跃订单来源必须在 Spring 事务内执行");
        }
        Object result = invocation.proceed();
        if (result instanceof Integer count && count > 0) {
            try (var query = statement.getConnection().createStatement(); var rs = query.executeQuery(
                    "SELECT CONNECTION_ID() FROM mes_pro_active_order_dirty WHERE writer=CONNECTION_ID() LIMIT 1")) {
                if (rs.next()) writer.getObject().flushCommitted(rs.getLong(1));
            }
        }
        return result;
    }

    private final class Sync implements TransactionSynchronization {
        @Override
        public void beforeCommit(boolean readOnly) {
            writer.getObject().flushCurrentTransaction();
        }
    }
}
