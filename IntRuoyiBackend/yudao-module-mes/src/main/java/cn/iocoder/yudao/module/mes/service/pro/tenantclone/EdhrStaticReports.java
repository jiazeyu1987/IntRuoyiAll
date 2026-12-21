package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;

import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;

/** Jimu identifiers and category identifiers are opaque strings, never numeric business IDs. */
final class EdhrStaticReports {
    private static final Set<String> EXTERNAL=Set.of("sql","sqlstr","apiurl","dbcode","datasource","javascript","script","url","href");
    private final Map<String,String> categories=new LinkedHashMap<>(), reports=new LinkedHashMap<>();
    private final Map<String,String> layouts=new HashMap<>();
    private final Map<String,Long> metadata=new HashMap<>();
    private final Map<String,String> sharedRoots=new HashMap<>();
    private final List<Object> evidence=new ArrayList<>();
    private final JdbcTemplate db;
    private final String source;

    EdhrStaticReports(JdbcTemplate db,long source) {
        this.db=db;
        this.source=Long.toString(source);
    }

    static void checkStatic(JsonNode node) {
        if (node.isArray()) node.forEach(EdhrStaticReports::checkStatic);
        if (node.isObject()) node.fields().forEachRemaining(field -> {
            var value=field.getValue();
            if (EXTERNAL.contains(field.getKey().toLowerCase(Locale.ROOT)))
                require(value.isNull() || value.isTextual() && value.asText().isBlank(),"报表含动态数据源、脚本或外部链接");
            checkStatic(value);
        });
    }

    // The batch-record gateway selects the built-in "电子批记录" root by name and source type,
    // not by its creator tenant. Verify only this public identity via a source-owned report.
    // Never read a different tenant's report, arbitrary category or category contents.
    private boolean sharedRoot(String category,String report) {
        return db.queryForObject("""
                SELECT COUNT(*) FROM jimu_report r JOIN jimu_report_category c ON c.id=r.type
                WHERE r.tenant_id=? AND r.id=? AND r.del_flag=0 AND c.id=? AND c.del_flag=0
                  AND c.name='电子批记录' AND c.source_type='report' AND (c.parent_id='0' OR c.parent_id IS NULL)
                  AND (c.tenant_id IS NULL OR c.tenant_id<>?)
                """,Integer.class,source,report,category,source)==1;
    }

    private Map<String,Object> read(String table,String id) {
        var rows=db.queryForList("SELECT * FROM "+table+" WHERE tenant_id=? AND id=? AND del_flag=0",source,id);
        require(rows.size()==1 && id.equals(rows.get(0).get("id")),(table.equals("jimu_report")?"来源租户缺少有效报表：":"报表分类缺失或不在允许范围：")+id);
        evidence.add(rows.get(0));
        return rows.get(0);
    }

    private void collectCategory(String id,String report,Set<String> visiting) {
        if (categories.containsKey(id)) return;
        require(id!=null && !id.isBlank() && !id.equals("0") && visiting.add(id),"报表分类缺失或存在循环");
        if (report!=null && sharedRoot(id,report)) {
            sharedRoots.put(id,report);
            evidence.add(List.of("电子批记录",id,report));
            categories.put(id,uuid());
            return;
        }
        var row=read("jimu_report_category",id);
        String parent=(String)row.get("parent_id");
        if (parent!=null && !"0".equals(parent)) collectCategory(parent,null,visiting);
        categories.put(id,uuid());
    }

    void collect(Map<String,Object> meta) {
        String id=(String)meta.get("report_id");
        require(id!=null && !id.isBlank(),"报表编号缺失");
        long metadataId=EdhrRowCopy.number(meta,"id");
        if (reports.containsKey(id)) {
            require(Objects.equals(metadata.get(id),metadataId),"不同批记录元数据重复引用同一报表："+id);
            return;
        }
        var row=read("jimu_report",id);
        require(Objects.equals(row.get("type"),meta.get("report_category_id")) && Objects.equals(row.get("code"),meta.get("report_code")),
                "批记录报表分类或编码与正式元数据不符");
        for (String key:List.of("api_url","api_code","api_method","js_str","py_str","thumb"))
            require(Objects.toString(row.get(key),"").isBlank(),"报表包含未支持的动态配置或缩略图："+key);
        require(db.queryForObject("SELECT COUNT(*) FROM jimu_report_db WHERE jimu_report_id=?",Long.class,id)==0,"不复制动态数据源报表");
        require(row.get("json_str") instanceof String,"报表缺少正式内容");
        checkStatic(EdhrRecipe.parse((String)row.get("json_str")));
        layouts.put(id,(String)row.get("json_str"));
        collectCategory((String)row.get("type"),id,new HashSet<>());
        metadata.put(id,metadataId);
        reports.put(id,uuid());
    }

    // Match MesProBatchRecordReportServiceImpl.toCellRulesRespVO without calling its mutating read path.
    String layoutHash(String id) {
        require(layouts.containsKey(id),"联动目标缺少报表布局："+id);
        var root=com.alibaba.fastjson.JSON.parseObject(layouts.get(id));
        require(root.get("rows") instanceof com.alibaba.fastjson.JSONObject,"联动目标报表布局无效："+id);
        var layout=new com.alibaba.fastjson.JSONObject(true);
        layout.put("rows",root.getJSONObject("rows"));
        layout.put("cols",root.getJSONObject("cols"));
        layout.put("merges",root.getJSONArray("merges"));
        return DigestUtil.sha256Hex(layout.toJSONString());
    }

    private static String uuid() { return UUID.randomUUID().toString().replace("-",""); }
    String report(Object old) {
        require(reports.containsKey(old),"报表未纳入正式版本："+old);
        return reports.get(old);
    }
    Map<String,Object> mapped(Map<String,Object> row) {
        String id=report(row.get("report_id"));
        return Map.of("report_id",id,"report_code","EBR_"+id,"report_category_id",categories.get(row.get("report_category_id")),
                "sample_key",DigestUtil.sha256Hex(id+"|"+row.get("sample_key")));
    }
    List<Object> evidence() { return evidence; }

    void insert(long target,long actor) {
        String tenant=Long.toString(target);
        require(!source.equals(tenant) && (reports.isEmpty() || tenant.length()<=10),"报表目标租户编号无效");
        categories.forEach((old,id) -> {
            if (sharedRoots.containsKey(old)) {
                require(sharedRoot(old,sharedRoots.get(old)),"电子批记录公共分类关联已变化");
                require(db.update("""
                        INSERT INTO jimu_report_category(id,name,parent_id,iz_leaf,source_type,create_by,update_by,tenant_id,del_flag,sort_no)
                        VALUES (?,'电子批记录','0',1,'report',?,?,?,0,99)
                        """,id,actor,actor,tenant)==1,"目标电子批记录分类创建失败");
                return;
            }
            var parents=db.queryForList("SELECT parent_id FROM jimu_report_category WHERE tenant_id=? AND id=? AND del_flag=0",String.class,source,old);
            require(parents.size()==1,"分类已变更");
            String parent=parents.get(0);
            require(parent==null || "0".equals(parent) || categories.containsKey(parent),"缺少上级分类");
            require(db.update("""
                    INSERT INTO jimu_report_category(id,name,parent_id,iz_leaf,source_type,create_by,update_by,tenant_id,del_flag,sort_no)
                    SELECT ?,name,?,iz_leaf,source_type,?,?,?,0,sort_no FROM jimu_report_category
                    WHERE tenant_id=? AND id=? AND del_flag=0 AND (parent_id=? OR (parent_id IS NULL AND ? IS NULL))
                    """,id,"0".equals(parent)?"0":categories.get(parent),actor,actor,tenant,source,old,parent,parent)==1,"报表分类复制失败");
        });
        reports.forEach((old,id) -> {
            String category=db.queryForObject("SELECT type FROM jimu_report WHERE tenant_id=? AND id=? AND del_flag=0",String.class,source,old);
            require(categories.containsKey(category),"报表分类已变更");
            require(db.update("""
                    INSERT INTO jimu_report(id,code,name,note,status,type,json_str,create_by,update_by,del_flag,template,view_count,
                        css_str,tenant_id,update_count,submit_form,is_multi_sheet)
                    SELECT ?,?,name,note,status,?,json_str,?,?,0,template,0,css_str,?,0,submit_form,is_multi_sheet FROM jimu_report
                    WHERE tenant_id=? AND id=? AND del_flag=0 AND type=?
                    """,id,"EBR_"+id,categories.get(category),actor,actor,tenant,source,old,category)==1,"静态批记录报表复制失败");
        });
    }
}
