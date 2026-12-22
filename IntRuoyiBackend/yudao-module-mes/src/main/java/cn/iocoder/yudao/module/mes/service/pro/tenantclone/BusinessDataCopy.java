package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.service.tenantcopy.BusinessTenantProvisioner.Destination;
import cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyEngine;
import cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyTable;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.BusinessCopyCatalog.Scope;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;

final class BusinessDataCopy {
    private final JdbcTemplate db;
    private final long source;
    private final Set<Scope> scopes;
    private final ErpTenantCopyEngine engine;
    private final BusinessCopyFiles assets;
    final int sopFiles;
    private final Map<String,Long> counts = new LinkedHashMap<>();
    private final Set<String> retain = new HashSet<>();
    private final List<Link> links = new ArrayList<>();
    private final List<Map<String,Object>> certificateProducts;
    private final List<Map<String,Object>> handling;
    final String fingerprint;

    private record Link(String table, String field, String referenced, String reverse, List<Map<String,Object>> rows) {}

    BusinessDataCopy(JdbcTemplate db, long source, Set<Scope> scopes,EdhrPlan graph) {
        this.db=db;
        this.source=source;
        this.scopes=scopes;
        var tables=BusinessCopyCatalog.select(scopes);
        engine=new ErpTenantCopyEngine(db,tables);
        engine.validateSchema();
        engine.validateProductionMaterials(source);
        if (scopes.contains(Scope.DOCUMENT_RULES)) {
            require(db.queryForObject("""
                    SELECT COUNT(*) FROM bpm_business_approval_policy WHERE tenant_id=? AND deleted=0 AND status='PUBLISHED'
                    AND system_code='DCC' AND object_type='CONTROLLED_FILE' AND
                    ((form_slots_json IS NOT NULL AND JSON_LENGTH(form_slots_json)>0) OR
                     (policy_mode='BPM_REQUIRED' AND process_definition_key NOT IN
                       ('dcc-controlled-file-upload','dcc-controlled-file-revision','dcc-controlled-file-obsolete')))""", Integer.class,source)==0,
                    "文控审批策略依赖自定义表单或非内置流程，不能独立复制");
        }
        var summary=new LinkedHashMap<String,Object>();
        for (var table:tables) {
            var stamp=db.queryForMap("SELECT COUNT(*) AS n,MAX(s.id) AS last_id,MAX(s.update_time) AS last_change,"
                    +"BIT_XOR(CRC32(CONCAT_WS(':',s.id,s.update_time))) AS revision FROM "+table.table()
                    +" s WHERE s.tenant_id=? AND s.deleted=0 AND "+table.predicate(),source);
            counts.put(table.table(),EdhrRowCopy.number(stamp,"n"));
            summary.put(table.table(),stamp);
            // Dynamic discriminator references and circular back-links also need target identity maps.
            if (table.table().matches("erp_(purchase|sale|stock)_(order|in|out|return|check|move)(_items?)?")) retain.add(table.table());
        }
        if (count("mes_md_production_line")>0) require(db.queryForObject("""
                SELECT COUNT(*) FROM (SELECT index_name FROM information_schema.statistics
                WHERE table_schema=DATABASE() AND table_name='mes_md_production_line' AND non_unique=0 AND index_name<>'PRIMARY'
                GROUP BY index_name HAVING SUM(column_name='tenant_id')=0 AND SUM(column_name IN ('name','code'))>0) conflicts""",Integer.class)==0,
                "产线编号或名称仍为全局唯一，请先执行租户产线唯一索引迁移");
        assets=new BusinessCopyFiles(db,source,tables);
        sopFiles=graph==null ? 0 : graph.includeAttachments(assets);
        if (scopes.contains(Scope.PRODUCTS)) {
            link("dcc_project_product_create_request","relation_id","dcc_project_product_relation","request_id",
                    "EXISTS (SELECT 1 FROM dcc_project_product_relation r WHERE r.tenant_id=s.tenant_id AND r.request_id=s.id AND r.deleted=0)");
            retain.addAll(Set.of("dcc_data_relation","dcc_project_product_relation","dcc_product_catalog","dcc_project_code"));
        }
        if (scopes.contains(Scope.SHOWROOM)) {
            for (String entity:List.of("product","company","award"))
                link("showroom_"+entity,"current_revision_id","showroom_"+entity+"_revision",entity+"_id","1=1");
        }
        if (scopes.contains(Scope.CERTIFICATES)) {
            validateApprovers(source);
            handling=db.queryForList("SELECT responsible_user_id,project_upload_days,renewal_days,configured_by,configured_at FROM dcc_registration_handling_config WHERE tenant_id=?",source);
            String cert="dcc_registration_certificate";
            link(cert,"current_version_id",cert+"_version","certificate_id","s.status='ACTIVE'");
            link(cert,"current_snapshot_id",cert+"_snapshot",null,"s.status='ACTIVE'");
            require(counts.get(cert).equals(counts.get(cert+"_version")) && counts.get(cert).equals(counts.get(cert+"_snapshot")),
                    "有效注册证缺少唯一的当前版本或快照");
            link("dcc_data_relation","registration_certificate_id",cert,null,"1=1");
            certificateProducts=db.queryForList("""
                    SELECT p.product_catalog_id,p.certificate_id,p.project_code_id,p.product_code,p.product_name,p.state,p.created_by,p.created_at
                    FROM dcc_registration_certificate_product p JOIN dcc_registration_certificate c
                    ON c.tenant_id=p.tenant_id AND c.id=p.certificate_id AND c.deleted=0 AND c.status='ACTIVE'
                    WHERE p.tenant_id=? ORDER BY p.certificate_id,p.product_catalog_id""",source);
        } else {
            handling=List.of();
            certificateProducts=List.of();
            if (scopes.contains(Scope.PRODUCTS)) require(db.queryForObject("SELECT COUNT(*) FROM dcc_data_relation WHERE tenant_id=? AND deleted=0 AND registration_certificate_id>0",Integer.class,source)==0,
                    "产品项目关系指向注册证，请同时选择注册证");
        }
        validateBindings(tables);
        fingerprint=DigestUtil.sha256Hex(JsonUtils.toJsonString(List.of(scopes,summary,assets.snapshot(),links,certificateProducts,handling)));
    }

    // Check document, certificate, device and showroom references before creating a tenant or uploading files.
    // The ERP import has millions of static line references; only its polymorphic ledgers need this second pass.
    private void validateBindings(List<ErpTenantCopyTable> tables) {
        var predicates = new HashMap<String,String>();
        for (var table : tables) predicates.put(table.table(), table.predicate());
        for (String type : List.of("system_users", "system_dept", "system_post", "system_role")) predicates.put(type, "1=1");
        var rules = BusinessReferences.rules();
        for (var table : tables) {
            if (count(table.table()) == 0) continue;
            var refs = new LinkedHashMap<>(table.references());
            refs.values().removeAll(Set.of("infra_file", "@url"));
            if (table.table().startsWith("erp_") || table.table().startsWith("mes_kingdee_")
                    || Set.of("mes_md_item", "mes_md_item_type", "mes_md_item_batch_config", "mes_md_product_bom",
                            "mes_md_unit_measure", "mes_pro_work_order", "mes_pro_work_order_bom").contains(table.table()))
                refs.values().removeIf(type -> !type.startsWith("@"));
            if (refs.isEmpty()) continue;
            long cursor = 0;
            while (true) {
                var rows = db.queryForList("SELECT s.* FROM " + table.table() + " s WHERE s.tenant_id=? AND s.deleted=0 AND s.id>? AND "
                        + table.predicate() + " ORDER BY s.id LIMIT 500", source, cursor);
                if (rows.isEmpty()) break;
                var needed = new HashMap<String,Set<Long>>();
                for (var row : rows) {
                    cursor = EdhrRowCopy.number(row,"id");
                    refs.forEach((field,type) -> {
                        if (row.get(field) == null) return;
                        if (type.startsWith("@")) {
                            rules.get(type).remap(row,field,(target,id) -> {
                                needed.computeIfAbsent(target,k -> new HashSet<>()).add(id);
                                return id;
                            });
                        } else {
                            long id = EdhrRowCopy.number(row,field);
                            if (id != 0) needed.computeIfAbsent(type,k -> new HashSet<>()).add(id);
                        }
                    });
                }
                needed.forEach((target,ids) -> {
                    require(predicates.containsKey(target), table.label()+"依赖未勾选的业务范围："+target);
                    String sql = "SELECT s.id" + (target.equals("system_role") ? ",s.code" : "") + " FROM " + target
                            + " s WHERE s.tenant_id=? AND s.deleted=0 AND " + predicates.get(target)
                            + " AND s.id IN (" + String.join(",", Collections.nCopies(ids.size(), "?")) + ")";
                    var args = new ArrayList<Object>();
                    args.add(source);
                    args.addAll(ids);
                    var matches = db.queryForList(sql,args.toArray());
                    require(matches.size() == ids.size(), table.label()+"存在已删除或超出复制范围的关联："+target);
                    if (target.equals("system_role")) for (var match : matches)
                        require(!RoleCodeEnum.isAdminRole(match.get("code").toString().strip().toLowerCase(Locale.ROOT)),
                                table.label()+"引用了不能复制的管理角色");
                });
                if (rows.size() < 500) break;
            }
        }
    }

    private void validateApprovers(long tenant) {
        require(Boolean.TRUE.equals(db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM system_role r
                JOIN system_user_role ur ON ur.tenant_id=r.tenant_id AND ur.role_id=r.id AND ur.deleted=0
                JOIN system_users u ON u.tenant_id=ur.tenant_id AND u.id=ur.user_id AND u.deleted=0 AND u.status=0 AND u.login_locked=0
                JOIN system_role_menu rm ON rm.tenant_id=r.tenant_id AND rm.role_id=r.id AND rm.deleted=0
                JOIN system_menu m ON m.id=rm.menu_id AND m.status=0 AND m.deleted=0
                WHERE r.tenant_id=? AND r.deleted=0 AND r.status=0 AND r.code=? AND m.permission=?)""",Boolean.class,tenant,
                cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalContract.APPROVER_ROLE_CODE,
                cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalContract.UPLOAD_APPROVAL_PERMISSION)),
                "缺少已启用且有注册证上传审批权限的审批人员");
    }

    private void link(String table,String field,String referenced,String reverse,String filter) {
        var rows=db.queryForList("SELECT s.id,s."+field+" AS ref FROM "+table+" s WHERE s.tenant_id=? AND s.deleted=0 AND s."
                +field+" IS NOT NULL AND "+filter+" ORDER BY s.id",source);
        links.add(new Link(table,field,referenced,reverse,rows));
        retain.add(table);
        retain.add(referenced);
    }

    long count(String name) { return counts.getOrDefault(name,0L); }
    int fileCount() { return assets.size(); }
    long total() { return counts.values().stream().mapToLong(Long::longValue).sum()+certificateProducts.size(); }

    void copy(Destination tenant,long operator,FileService files,EdhrPlan graph) {
        long target=tenant.tenant();
        var ids=new HashMap<>(tenant.identities());
        var orderIds = graph == null ? Map.<String, Set<Long>>of() : graph.requiredIds();
        var replacements=assets.copy(files,target,ids);
        var rules=new HashMap<>(BusinessReferences.rules());
        rules.put("@url",(row,col,resolve) -> {
            String value=(String)row.get(col);
            if (value.isBlank()) return value;
            require(replacements.containsKey(value),"文件地址未纳入预检查");
            return replacements.get(value);
        });
        require(engine.copy(source,target,Long.toString(operator),ids,retain,orderIds,rules).equals(counts),"复制条数与预览不一致");
        if (scopes.contains(Scope.DOCUMENT_RULES)) assets.updateImageLinks(target);
        var destination=new Destination(target,ids);
        var lookup=new EdhrRowCopy(db,source,destination,operator);
        for (var link:links) for (var row:link.rows) {
            long id=lookup.get(link.table,EdhrRowCopy.number(row,"id"));
            long ref=lookup.get(link.referenced,EdhrRowCopy.number(row,"ref"));
            String check=link.reverse==null ? "" : " AND r."+link.reverse+"=t.id";
            require(db.update("UPDATE "+link.table+" t JOIN "+link.referenced+" r ON r.tenant_id=t.tenant_id AND r.id=?"+check
                    +" SET t."+link.field+"=r.id WHERE t.tenant_id=? AND t.id=? AND t.deleted=0 AND r.deleted=0", ref,target,id)==1,
                    "双向关联不一致："+link.table+"."+link.field);
        }
        if (scopes.contains(Scope.CERTIFICATES)) {
            validateApprovers(target);
            for (var row:handling) require(db.update("""
                    INSERT INTO dcc_registration_handling_config(tenant_id,responsible_user_id,project_upload_days,renewal_days,configured_by,configured_at)
                    VALUES (?,?,?,?,?,?)""",target,lookup.get("system_users",EdhrRowCopy.number(row,"responsible_user_id")),
                    row.get("project_upload_days"),row.get("renewal_days"),lookup.get("system_users",EdhrRowCopy.number(row,"configured_by")),row.get("configured_at"))==1,
                    "注册证办理人员复制失败");
            require(db.queryForObject("""
                    SELECT COUNT(*) FROM dcc_registration_certificate c JOIN dcc_registration_certificate_snapshot s
                    ON s.id=c.current_snapshot_id AND s.version_id=c.current_version_id AND s.tenant_id=c.tenant_id AND s.deleted=0
                    WHERE c.tenant_id=? AND c.deleted=0""",Long.class,target)==count("dcc_registration_certificate"),"注册证快照与正式版本不一致");
            for (var r:certificateProducts) require(db.update("""
                    INSERT INTO dcc_registration_certificate_product(tenant_id,product_catalog_id,certificate_id,project_code_id,product_code,product_name,state,created_by,created_at)
                    VALUES (?,?,?,?,?,?,?,?,?)""",target,lookup.get("dcc_product_catalog",EdhrRowCopy.number(r,"product_catalog_id")),
                    lookup.get("dcc_registration_certificate",EdhrRowCopy.number(r,"certificate_id")),lookup.get("dcc_project_code",EdhrRowCopy.number(r,"project_code_id")),
                    r.get("product_code"),r.get("product_name"),r.get("state"),EdhrRowCopy.number(r,"created_by")==0 ? 0L : lookup.get("system_users",EdhrRowCopy.number(r,"created_by")),r.get("created_at"))==1,
                    "注册证产品关联写入失败");
        }
        if (graph!=null) graph.copy(destination,operator,replacements);
    }
}
