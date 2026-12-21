package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrSourceGraph.Table;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;

/** Only internal table names and predicates. Every lookup is scoped to one source tenant. */
class EdhrSourceTables {
    final JdbcTemplate db;
    final long source;
    final List<Table> tables=new ArrayList<>();

    EdhrSourceTables(JdbcTemplate db,long source) {
        this.db=db;
        this.source=source;
    }

    List<Map<String,Object>> find(String name,String predicate,Object... values) {
        var args=new ArrayList<Object>(); args.add(source); Collections.addAll(args,values);
        // Profile credentials are copied only within SQL. They must not enter previews, logs or Java objects.
        String fields=name.equals("mes_pro_process_pool_team_employee_profile") ? "id,leader_user_id,system_user_id,employee_type,update_time" : "*";
        return db.queryForList("SELECT "+fields+" FROM `"+name+"` WHERE tenant_id=? AND deleted=0 AND "+predicate+" ORDER BY id",args.toArray());
    }
    Map<String,Object> one(String table,String where,Object... args) {
        var rows=find(table,where,args);
        require(rows.size()==1,"需要唯一有效记录："+table+"，实际 "+rows.size()+" 条");
        return rows.get(0);
    }
    void add(Table table) { tables.add(table); }
    void add(String table,List<Map<String,Object>> rows,Map<String,String> refs,String... clear) {
        tables.add(new Table(table,rows,refs,Set.of(clear)));
    }
}
