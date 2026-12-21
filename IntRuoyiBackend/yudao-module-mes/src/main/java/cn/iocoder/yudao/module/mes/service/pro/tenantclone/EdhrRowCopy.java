package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.module.erp.service.tenantcopy.BusinessTenantProvisioner.Destination;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;

import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;

/** One transaction, one new tenant. The only identifiers used in SQL are from the internal table plan / DB schema. */
final class EdhrRowCopy implements EdhrRecipe.Ids {
    private final JdbcTemplate db;
    private final long source;
    private final long target;
    private final String actor;
    private final Map<String,String> files;
    private final Map<String,Map<Long,Long>> ids = new HashMap<>();

    EdhrRowCopy(JdbcTemplate db, long source, Destination destination, long actor) {
        this(db,source,destination,actor,Map.of());
    }

    EdhrRowCopy(JdbcTemplate db, long source, Destination destination, long actor,Map<String,String> files) {
        this.files=files;
        this.db=db; this.source=source; this.target=destination.tenant(); this.actor=String.valueOf(actor);
        require(source!=target && target>0,"来源和目标必须不同");
        ids.putAll(destination.identities());
    }

    @Override public String file(String url) {
        String mapped=files.get(url);
        require(mapped!=null && !mapped.isBlank() && !mapped.equals(url),"工序 SOP 未独立复制");
        return mapped;
    }

    @Override public long get(String table,long id) {
        Long value=ids.getOrDefault(table,Map.of()).get(id);
        require(value!=null,"缺少目标关联："+table+" #"+id);
        return value;
    }

    static List<String> fields(JdbcTemplate db, EdhrSourceGraph.Table table) {
        String name = table.name();
        List<String> names=db.queryForList("""
                SELECT column_name FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=?
                AND column_name<>'id' AND generation_expression='' ORDER BY ordinal_position""",String.class,name);
        require(names.containsAll(List.of("tenant_id","deleted")) && names.containsAll(table.references().keySet())
                && names.containsAll(table.clear()) && names.containsAll(table.custom()),"复制表结构不匹配："+name);
        if (name.equals("mes_pro_work_order")) {
            require(names.containsAll(List.of("output_accounting_status", "output_accounting_reason")),
                    "工单表缺少产量核算字段，无法加入活跃订单及回写上市放行结果，请先执行 20261220_mes_pro_work_order_output_accounting 迁移");
        }
        for (String col:names) {
            if (col.endsWith("_id") || col.endsWith("_ids") || col.endsWith("_by")) {
                require(Set.of("source_form_id","source_entry_id","tenant_id").contains(col)
                        || table.custom().contains(col) || table.references().containsKey(col) || table.clear().contains(col),"未定义关联："+name+"."+col);
            }
        }
        return names.stream().filter(c -> !Set.of("signature_credential_generation", "signature_credential_version").contains(c)).toList();
    }

    private static final String PROFILE = "mes_pro_process_pool_team_employee_profile";

    static String reference(String type, long ref, Map<String, Map<Long,Long>> known) {
        if (!type.equals("employee")) return type;
        // A scope holds either a formal system user or a temporary employee profile.
        boolean user = known.get("system_users").containsKey(ref);
        boolean profile = known.get(PROFILE).containsKey(ref);
        require(user != profile, "班组员工身份缺失或不唯一：" + ref);
        return user ? "system_users" : PROFILE;
    }

    void write(EdhrSourceGraph.Table table, List<String> fields) {
        String name=table.name();
        Map<Long,Long> assigned=new HashMap<>();
        require(ids.putIfAbsent(name,assigned)==null,"重复的复制表："+name);
        if (table.rows().isEmpty()) return;
        String insert="INSERT INTO `"+name+"` ("+fields.stream().map(c -> "`"+c+"`").collect(Collectors.joining(","))+") SELECT ";
        for (var row:table.rows()) {
            long old=number(row,"id");
            var values=new ArrayList<Object>();
            var expressions=new ArrayList<String>();
            var mapped=table.values(row,this);
            for (var col:fields) {
                if (table.clear().contains(col)) { expressions.add("NULL"); continue; }
                if (col.equals("tenant_id")) values.add(target);
                else if (mapped.containsKey(col)) values.add(mapped.get(col));
                else if (col.equals("creator") || col.equals("updater")) values.add(actor);
                else if (table.references().containsKey(col) && row.get(col)!=null && number(row,col)>0) {
                    long ref=number(row,col);
                    values.add(get(reference(table.references().get(col), ref, ids), ref));
                } else { expressions.add("s.`"+col+"`"); continue; }
                expressions.add("?");
            }
            values.add(source); values.add(old);
            String sql=insert+String.join(",",expressions)+" FROM `"+name+"` s WHERE s.tenant_id=? AND s.id=? AND s.deleted=0";
            var keys=new GeneratedKeyHolder();
            int n=db.update(connection -> {
                var statement=connection.prepareStatement(sql,new String[]{"id"});
                for(int i=0;i<values.size();i++) statement.setObject(i+1,values.get(i));
                return statement;
            },keys);
            require(n==1 && keys.getKey()!=null && keys.getKey().longValue()>0,"复制条数异常："+name);
            assigned.put(old,keys.getKey().longValue());
        }
        // Tenant creation already created the QMS and GENERAL libraries. Only PROJECT rows are cloned.
        String scope = name.equals("dcc_project_code") ? " AND library_scope='PROJECT'" : "";
        require(assigned.size()==table.rows().size() && Objects.equals(db.queryForObject(
                "SELECT COUNT(*) FROM `"+name+"` WHERE tenant_id=? AND deleted=0" + scope,Integer.class,target),assigned.size()),
                "目标条数与来源不一致："+name);
    }
    static long number(Map<String,Object> row,String field) {
        require(row.get(field) instanceof Number,"缺少编号："+field);
        return ((Number)row.get(field)).longValue();
    }
}
