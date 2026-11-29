package cn.iocoder.yudao.module.mes.service.md.item.sync;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ProductSnapshotStore {
    private final JdbcTemplate jdbc;
    private static final String TABLE = "erp_kingdee_product_snapshot";
    private Long tenant() { return TenantContextHolder.getRequiredTenantId(); }

    public Set<String> failedErpKeys(Long run) {
        return new HashSet<>(jdbc.queryForList("SELECT DISTINCT source_code FROM erp_kingdee_sync_failure WHERE tenant_id=? AND run_id=? AND stage IN ('PRODUCT','MATERIAL_READ') AND deleted=0",String.class,tenant(),run));
    }
    public boolean exists(Long run,String stage) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM "+TABLE+" WHERE tenant_id=? AND run_id=? AND stage=? AND ordinal_no=0",Integer.class,tenant(),run,stage)==1;
    }
    // Publish the complete stage atomically; an interrupted fetch or insert cannot expose a prefix.
    @Transactional(propagation=Propagation.REQUIRES_NEW,rollbackFor=Exception.class)
    public void save(Long run,String stage,List<String> payloads) {
        var args = new ArrayList<Object[]>(501);
        args.add(new Object[]{tenant(),run,stage,0,String.valueOf(payloads.size())});
        for (int i=0;i<payloads.size();i++) {
            args.add(new Object[]{tenant(),run,stage,i+1,payloads.get(i)});
            if(args.size()>=500) { insert(args); args.clear(); }
        }
        if(!args.isEmpty()) insert(args);
    }
    private void insert(List<Object[]> args) {
        jdbc.batchUpdate("INSERT INTO "+TABLE+" (tenant_id,run_id,stage,ordinal_no,payload) VALUES (?,?,?,?,?)",args);
    }
    public void discardCompleted(Long run) {
        jdbc.update("DELETE FROM "+TABLE+" WHERE tenant_id=? AND run_id=?",tenant(),run);
    }

    public List<String> read(Long run,String stage) {
        var rows = jdbc.queryForList("SELECT payload FROM "+TABLE+" WHERE tenant_id=? AND run_id=? AND stage=? ORDER BY ordinal_no",String.class,tenant(),run,stage);
        if(rows.isEmpty() || Integer.parseInt(rows.get(0))!=rows.size()-1) throw new IllegalStateException("物料快照不完整");
        return rows.subList(1,rows.size());
    }
}
