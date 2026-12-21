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

    private Map<String,Object> read(String table,String id) {
        var rows=db.queryForList("SELECT * FROM "+table+" WHERE tenant_id=? AND id=? AND del_flag=0",source,id);
        require(rows.size()==1 && id.equals(rows.get(0).get("id")),"正式报表或分类不存在："+id);
        evidence.add(rows.get(0));
        return rows.get(0);
    }

    private void collectCategory(String id,Set<String> visiting) {
        if (categories.containsKey(id)) return;
        require(id!=null && !id.isBlank() && !id.equals("0") && visiting.add(id),"报表分类缺失或存在循环");
        var row=read("jimu_report_category",id);
        String parent=(String)row.get("parent_id");
        if (!"0".equals(parent)) collectCategory(parent,visiting);
        categories.put(id,uuid());
    }

    void collect(Map<String,Object> meta) {
        String id=(String)meta.get("report_id");
        require(id!=null && !id.isBlank() && !reports.containsKey(id),"报表编号缺失或重复");
        var row=read("jimu_report",id);
        require(Objects.equals(row.get("type"),meta.get("report_category_id")) && Objects.equals(row.get("code"),meta.get("report_code")),
                "批记录报表分类或编码与正式元数据不符");
        for (String key:List.of("api_url","api_code","api_method","js_str","py_str","thumb"))
            require(Objects.toString(row.get(key),"").isBlank(),"报表包含未支持的动态配置或缩略图："+key);
        require(db.queryForObject("SELECT COUNT(*) FROM jimu_report_db WHERE jimu_report_id=?",Long.class,id)==0,"不复制动态数据源报表");
        require(row.get("json_str") instanceof String,"报表缺少正式内容");
        checkStatic(EdhrRecipe.parse((String)row.get("json_str")));
        collectCategory((String)row.get("type"),new HashSet<>());
        reports.put(id,uuid());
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
            var parents=db.queryForList("SELECT parent_id FROM jimu_report_category WHERE tenant_id=? AND id=? AND del_flag=0",String.class,source,old);
            require(parents.size()==1,"分类已变更");
            String parent=parents.get(0);
            require("0".equals(parent) || categories.containsKey(parent),"缺少上级分类");
            require(db.update("""
                    INSERT INTO jimu_report_category(id,name,parent_id,iz_leaf,source_type,create_by,update_by,tenant_id,del_flag,sort_no)
                    SELECT ?,name,?,iz_leaf,source_type,?,?,?,0,sort_no FROM jimu_report_category
                    WHERE tenant_id=? AND id=? AND del_flag=0 AND parent_id=?
                    """,id,"0".equals(parent)?"0":categories.get(parent),actor,actor,tenant,source,old,parent)==1,"报表分类复制失败");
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
