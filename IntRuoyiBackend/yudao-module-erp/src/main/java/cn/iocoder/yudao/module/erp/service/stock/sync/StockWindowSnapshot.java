package cn.iocoder.yudao.module.erp.service.stock.sync;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryRow;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
@RequiredArgsConstructor
public class StockWindowSnapshot {
    private final JdbcTemplate jdbc;

    public Integer size(long runId) {
        var rows = jdbc.queryForList("select payload from erp_kingdee_stock_snapshot where tenant_id=? and run_id=? and ordinal_no=0",
                String.class, TenantContextHolder.getRequiredTenantId(), runId);
        return rows.isEmpty() ? null : Integer.valueOf(rows.get(0));
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(long runId, List<List<ErpKingdeeInventoryRow>> groups) {
        long tenant = TenantContextHolder.getRequiredTenantId();
        String insert = "insert into erp_kingdee_stock_snapshot(tenant_id,run_id,ordinal_no,payload) values(?,?,?,?)";
        jdbc.update(insert, tenant, runId, 0, Integer.toString(groups.size()));
        for (int i = 0; i < groups.size(); i++) jdbc.update(insert, tenant, runId, i + 1, JsonUtils.toJsonString(groups.get(i)));
    }

    public List<ErpKingdeeInventoryRow> read(long runId, int ordinal) {
        String data = jdbc.queryForObject("select payload from erp_kingdee_stock_snapshot where tenant_id=? and run_id=? and ordinal_no=?",
                String.class, TenantContextHolder.getRequiredTenantId(), runId, ordinal);
        return JsonUtils.parseArray(data, ErpKingdeeInventoryRow.class);
    }
}
