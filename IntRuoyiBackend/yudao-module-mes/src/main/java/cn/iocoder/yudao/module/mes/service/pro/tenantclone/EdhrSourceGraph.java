package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.erp.service.tenantcopy.LocalEdhrTenantProvisioner.Destination;
import cn.iocoder.yudao.module.infra.enums.config.PasswordMaxAgeConfig;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteSnapshotCanonicalizer;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRowCopy.number;

/** Closed dependency graph for one imported, unstarted order and its active production route. */
final class EdhrSourceGraph {
    private static final String USER="system_users", ROUTE="mes_pro_route", VERSION="mes_pro_route_version",
            STEP="mes_pro_route_process", PROCESS="mes_pro_process", STATION="mes_md_workstation",
            ITEM="mes_md_item", ORDER="mes_pro_work_order", PROJECT="dcc_project_code",
            QA="mes_qa_inspection_regulation", QA_VERSION="mes_qa_inspection_regulation_version",
            SCHEDULE="mes_pro_route_schedule_config", CALENDAR="mes_pro_schedule_calendar_rule";
    private static final String CONFIG_KEYS="('mes.edhr.release.dossier.requirements','mes.edhr.recordbook.global.enabled','system.user.password-max-age-days')";
    record Table(String name,List<Map<String,Object>> rows,Map<String,String> references,Set<String> clear) {}
    private final List<Table> tables=new ArrayList<>();
    private final Map<String,List<String>> columns = new LinkedHashMap<>();
    private final JdbcTemplate db;
    private final long source,route,version,qa,qaVersion;
    private final EdhrRecipe recipe;
    private final String signature;
    private final List<Map<String,Object>> schedules;
    private final int authorizations, passwordMaxAge;

    EdhrSourceGraph(JdbcTemplate db, MesProRouteSnapshotCanonicalizer canonical, long source, String code, String routeCode) {
        this.db=db; this.source=source;
        var order=one(ORDER,"code=? AND order_source_type=2 AND business_status='6' AND status=1 AND temporary_frozen=0 AND quantity>0 AND quantity_produced=0 AND quantity_changed=0 "
                +"AND quantity_scheduled=0 AND finish_date IS NULL AND cancel_date IS NULL AND client_id IS NULL AND vendor_id IS NULL AND release_decision_id IS NULL AND released_at IS NULL AND released_by IS NULL",code);
        long work=number(order,"id");
        require(find("mes_pro_process_pool_active_order","work_order_id=?",work).isEmpty(),"请选用尚未加入活跃订单的生产订单");
        var routeRow=one(ROUTE,"code=? AND node_type='FLOW' AND status=0",routeCode);
        route=number(routeRow,"id");
        var published=one(VERSION,"route_id=? AND active=1 AND lifecycle_status='ACTIVE'",route);
        version=number(published,"id");
        var projectBinding=one("mes_pro_route_dcc_project_binding","route_id=?",route);
        long project=number(projectBinding,"dcc_project_code_id");
        var projectRow=one(PROJECT,"id=?",project);
        var regulation=one(QA,"dcc_project_code_id=?",project);
        require("MES_QA".equals(regulation.get("owner_module")), "项目未绑定 MES 检验规程");
        qa=number(regulation,"id"); qaVersion=number(regulation,"current_version_id");
        var qaRow=one(QA_VERSION,"regulation_id=? AND id=? AND lifecycle_status='PUBLISHED'",qa,qaVersion);
        recipe=new EdhrRecipe(canonical,route,(String)published.get("route_snapshot_json"),(String)published.get("route_snapshot_sha256"),
                (String)qaRow.get("snapshot_json"));
        require(recipe.items().contains(number(order,"product_id")),"生产订单产品与发布版路线不匹配");
        one("mes_pro_route_product","route_id=? AND item_id=?",route,number(order,"product_id"));
        require(find("mes_pro_route_flow_process_batch_record","route_id=?",route).isEmpty(),"不能省略路线正式表单关系");
        require(find("mes_pro_route_product_bom","route_id=?",route).isEmpty(),"不能省略工艺路线的产品 BOM");
        require(find("mes_qa_common_regulation_product_binding","product_dcc_project_code_id=?",project).isEmpty(),"存在未纳入的通用规程关联");
        require(projectRow.get("batch_record_total_recognition_json")==null,"项目含批记录识别配置，不能作为独立路线");
        var materialRows=find("mes_kingdee_production_material_list","work_order_id=?",work);
        var bom=find("mes_pro_work_order_bom","work_order_id=?",work);
        require(!materialRows.isEmpty(),"生产订单没有生产用料清单");
        var itemIds=new TreeSet<>(recipe.items());
        itemIds.addAll(refs(materialRows,"child_material_id")); itemIds.addAll(refs(materialRows,"product_id"));
        itemIds.addAll(refs(bom,"item_id"));
        var items=find(ITEM,"id IN "+in(itemIds));
        require(items.size()==itemIds.size(),"工序或订单引用了缺失的物料");
        var masters=refs(items,"product_master_id"); masters.addAll(refs(List.of(projectRow),"product_master_id"));
        add("mdm_product",find("mdm_product","id IN "+in(masters)),Map.of());
        add(PROJECT,List.of(projectRow),Map.of("product_master_id","mdm_product","project_leader_user_id",USER),"last_import_batch_id");
        add("mes_md_unit_measure",find("mes_md_unit_measure","1=1"),Map.of("primary_id","mes_md_unit_measure"));
        add("mes_md_item_type",find("mes_md_item_type","1=1"),Map.of("parent_id","mes_md_item_type"));
        add(ITEM,items,Map.of("unit_measure_id","mes_md_unit_measure","item_type_id","mes_md_item_type","product_master_id","mdm_product"));
        add("erp_product_unit",find("erp_product_unit","1=1"),Map.of());
        add("erp_product_category",find("erp_product_category","1=1"),Map.of("parent_id","erp_product_category"));
        add("erp_product",find("erp_product","bar_code IN (SELECT code FROM mes_md_item WHERE tenant_id=? AND deleted=0 AND id IN "+in(itemIds)+")",source),
                Map.of("category_id","erp_product_category","unit_id","erp_product_unit"));
        add(ORDER,List.of(order),Map.of("product_id",ITEM,"parent_id",ORDER),"client_id","vendor_id","release_decision_id","released_by","released_at");
        add("mes_kingdee_production_order_sync_record",List.of(one("mes_kingdee_production_order_sync_record","work_order_id=?",work)),Map.of("work_order_id",ORDER));
        add("mes_pro_work_order_bom",bom,Map.of("work_order_id",ORDER,"item_id",ITEM));
        add("mes_kingdee_production_material_list",materialRows,Map.of("work_order_id",ORDER,"work_order_bom_id","mes_pro_work_order_bom","product_id",ITEM,"child_material_id",ITEM));
        for (String kind:List.of("pick","replenishment")) {
            String header="erp_kingdee_production_"+kind+"_list", fk="production_"+kind+"_list_id";
            var lines=find(header+"_item","production_order_no=?",code);
            require(!kind.equals("pick") || !lines.isEmpty(),"缺少该订单的真实领料单");
            add(header,find(header,"id IN "+in(refs(lines,fk))),Map.of());
            add(header+"_item",lines,Map.of(fk,header));
        }
        var steps=find(STEP,"route_id=?",route);
        require(!steps.isEmpty(),"缺少工序");
        require(find("mes_pro_route_process_loss_reason", "route_process_id IN " + in(refs(steps,"id"))).isEmpty(),
                "不能省略工序损耗原因");
        var stations=find(STATION,"id IN "+in(refs(steps,"workstation_id")));
        require(find("mes_md_workstation_machine","workstation_id IN "+in(refs(stations,"id"))).isEmpty(),"该工作站另有设备关联，不能省略");
        add("mes_md_workshop",find("mes_md_workshop","id IN "+in(refs(stations,"workshop_id"))),Map.of("charge_user_id",USER));
        add(PROCESS,find(PROCESS,"id IN "+in(refs(steps,"process_id"))),Map.of());
        add(STATION,stations,Map.of("workshop_id","mes_md_workshop","process_id",PROCESS,"production_line_id","mes_md_production_line",
                "warehouse_id","mes_wm_warehouse","location_id","mes_wm_warehouse_location","area_id","mes_wm_warehouse_area"));
        add(ROUTE,List.of(routeRow),Map.of("parent_id",ROUTE));
        add("mes_pro_route_product",find("mes_pro_route_product","route_id=?",route),Map.of("route_id",ROUTE,"item_id",ITEM));
        add("mes_pro_route_dcc_project_binding",List.of(projectBinding),Map.of("route_id",ROUTE,"dcc_project_code_id",PROJECT));
        add(STEP,steps,Map.of("route_id",ROUTE,"process_id",PROCESS,"workstation_id",STATION,"next_process_id",PROCESS,"batch_record_report_id","mes_pro_batch_record_report"));
        for(String name:List.of("mes_pro_route_process_flow_layout","mes_pro_route_process_flow_boundary_edge"))
            add(name,find(name,"route_id=?",route),Map.of("route_id",ROUTE,"route_process_id",STEP));
        add("mes_pro_route_process_flow_edge",find("mes_pro_route_process_flow_edge","route_id=?",route),Map.of("route_id",ROUTE,"source_route_process_id",STEP,"target_route_process_id",STEP));
        add("mes_pro_route_flow_config",find("mes_pro_route_flow_config","route_id=?",route),Map.of("route_id",ROUTE));
        add("mes_pro_route_flow_process_config",find("mes_pro_route_flow_process_config","route_id=?",route),Map.of("route_id",ROUTE,
                "route_process_id",STEP,"route_flow_config_id","mes_pro_route_flow_config","batch_record_report_id","mes_pro_batch_record_report"));
        add(VERSION,List.of(published),Map.of("route_id",ROUTE,"last_saved_by",USER,"submitted_by",USER,"published_by",USER),
                "source_route_version_id","approval_process_instance_id","change_summary_json","validation_result_json");
        schedules=find(SCHEDULE,"route_version_id=?",version);
        add(CALENDAR,find(CALENDAR,"id IN "+in(refs(schedules,"calendar_rule_id"))),Map.of());
        add(SCHEDULE,schedules,Map.of("route_version_id",VERSION,"item_id",ITEM,"route_process_id",STEP,"calendar_rule_id",CALENDAR),"copied_from_config_id");
        add(QA,List.of(regulation),Map.of("dcc_project_code_id",PROJECT,"product_id",ITEM,"route_id",ROUTE,"route_version_id",VERSION,
                "route_process_id",STEP,"process_id",PROCESS),"current_version_id");
        add(QA_VERSION,List.of(qaRow),Map.of("regulation_id",QA));
        add("mes_qa_inspection_regulation_process",find("mes_qa_inspection_regulation_process","regulation_version_id=?",qaVersion),Map.of("regulation_version_id",QA_VERSION));
        var checks=find("mes_qa_inspection_regulation_item","regulation_version_id=?",qaVersion);
        require(!checks.isEmpty(),"QA 未配置检验项目");
        add("mes_qa_inspection_regulation_item",checks,Map.of("regulation_version_id",QA_VERSION,"qa_process_id","mes_qa_inspection_regulation_process"));
        add("mes_pro_process_pool_team_device",find("mes_pro_process_pool_team_device","1=1"),Map.of("leader_user_id",USER));
        add("mes_pro_process_pool_team_employee_profile",find("mes_pro_process_pool_team_employee_profile","1=1"),Map.of("leader_user_id",USER,"system_user_id",USER));
        add("mes_pro_process_pool_team_leader_scope",find("mes_pro_process_pool_team_leader_scope","1=1"),Map.of("leader_user_id",USER,
                "employee_user_id","employee","work_order_id",ORDER,"process_id",PROCESS,"workstation_id",STATION,"production_line_id",ROUTE,"equipment_id","mes_pro_process_pool_team_device"));
        authorizations=db.queryForObject("""
                SELECT COUNT(*) FROM dcc_electronic_signature_authorization a JOIN system_users u
                ON u.tenant_id=a.tenant_id AND u.id=a.user_id AND u.deleted=0 WHERE a.tenant_id=? AND a.deleted=0""",Integer.class,source);
        var configs=find("infra_tenant_config","config_key IN "+CONFIG_KEYS);
        require(configs.size()==3,"缺少来源放行、记录本或密码期限配置");
        validateGraph();
        int maxAge = PasswordMaxAgeConfig.parseRequired((String) configs.stream()
                .filter(c -> PasswordMaxAgeConfig.KEY.equals(c.get("config_key"))).findFirst().orElseThrow().get("value"));
        validateParticipants(source, recipe.leaders(), maxAge);
        passwordMaxAge = maxAge;
        signature=DigestUtil.sha256Hex(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(List.of(tables.stream().map(Table::rows).toList(),configs,authorizations,columns)));
    }

    // A role in a package is not evidence that an eligible person can actually take the task.
    private void validateParticipants(long tenant, Set<Long> leaders, int maxAge) {
        Map<String, Set<Long>> available = new HashMap<>();
        var accounts = db.queryForList("""
                SELECT r.code,u.id,u.status,
                    (u.status=0 AND u.login_locked=0 AND u.password_credential_status='ACTIVE'
                     AND DATE_ADD(u.password_update_time,INTERVAL ? DAY)>CURRENT_TIMESTAMP
                     AND a.electronic_signature_enabled=1 AND a.authorization_state='ENABLED'
                     AND (a.locked_until IS NULL OR a.locked_until<=CURRENT_TIMESTAMP)) AS ready
                FROM system_role r
                JOIN system_user_role ur ON ur.tenant_id=r.tenant_id AND ur.role_id=r.id AND ur.deleted=0
                JOIN system_users u ON u.tenant_id=r.tenant_id AND u.id=ur.user_id AND u.deleted=0
                JOIN dcc_electronic_signature_authorization a ON a.tenant_id=u.tenant_id AND a.user_id=u.id AND a.deleted=0
                WHERE r.tenant_id=? AND r.deleted=0 AND r.status=0
                """, maxAge, tenant);
        for (var account : accounts) {
            String code = (String) account.get("code");
            if (MesProductionReleaseRoleCodes.isAllowed(code)) {
                require(number(account,"status") == 0, "放行候选人中有停用人员：" + code);
            }
            if (number(account,"ready") == 1) {
                available.computeIfAbsent(code, ignored -> new HashSet<>()).add(number(account,"id"));
            }
        }
        for (String code : List.of(MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER,
                MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE)) {
            require(available.containsKey(code), "没有可直接登录并签署的放行人员：" + code);
        }
        var scopes = db.queryForList("""
                SELECT leader_type,leader_user_id,employee_user_id FROM mes_pro_process_pool_team_leader_scope
                WHERE tenant_id=? AND deleted=0 AND enabled=1 AND scope_type='EMPLOYEE'
                """, tenant);
        for (String team : List.of("production", "pqc")) {
            Set<Long> supervisors = available.getOrDefault(team + "_leader_permission", Set.of());
            Set<Long> employees = available.getOrDefault(team + "_permission", Set.of());
            require(scopes.stream().anyMatch(row -> team.equalsIgnoreCase((String) row.get("leader_type"))
                    && supervisors.contains(number(row,"leader_user_id"))
                    && (!team.equals("production") || leaders.contains(number(row,"leader_user_id")))
                    && employees.contains(number(row,"employee_user_id"))),
                    "没有可直接登录并签署的组长与班组成员：" + team);
        }
    }

    // Resolve in the same order as INSERTs, including self-referencing department-like trees.
    private void validateGraph() {
        Map<String,Map<Long,Long>> known = new HashMap<>();
        Map<Long,Long> users = new HashMap<>();
        for (long user : db.queryForList("SELECT id FROM system_users WHERE tenant_id=? AND deleted=0", Long.class, source)) {
            users.put(user, user);
        }
        known.put(USER, users);
        require(users.keySet().containsAll(recipe.leaders()), "工序开始生产组长不存在");
        require(authorizations == users.size(), "来源账号缺少签名授权记录");
        EdhrRecipe.Ids lookup = (table, id) -> {
            require(known.getOrDefault(table, Map.of()).containsKey(id), "未包含来源关联：" + table + " #" + id);
            return id;
        };
        for (var table : tables) {
            Map<Long,Long> seen = new HashMap<>();
            require(known.putIfAbsent(table.name, seen) == null, "重复的复制表：" + table.name);
            if (table.rows.isEmpty()) continue;
            columns.put(table.name, EdhrRowCopy.fields(db, table));
            for (var row : table.rows) {
                table.references.forEach((field, type) -> {
                    if (row.get(field) == null) return;
                    long ref = number(row, field);
                    if (ref > 0) lookup.get(EdhrRowCopy.reference(type, ref, known), ref);
                });
                long id = number(row, "id");
                require(seen.put(id, id) == null, "来源记录重复：" + table.name);
            }
        }
        recipe.publish(lookup, version, scheduleIds(lookup));
        recipe.qa(lookup);
        require(db.queryForObject("SELECT COUNT(*) FROM mes_pro_route_device_identity_snapshot WHERE tenant_id=? "
                + "AND route_version_id=? AND JSON_LENGTH(identities_json)=0 AND identities_sha256=SHA2(identities_json,256)",
                Integer.class, source, version) == 1, "设备身份快照缺失或存在未映射的设备");
    }

    private Map<Long,Long> scheduleIds(EdhrRecipe.Ids ids) {
        Map<Long,Long> result = new HashMap<>();
        for (var row : schedules) {
            long step = number(row, "route_process_id");
            require(result.put(step, ids.get(SCHEDULE, number(row,"id"))) == null, "工序排产配置不唯一");
        }
        return result;
    }

    private List<Map<String,Object>> find(String name,String predicate,Object... values) {
        var args=new ArrayList<Object>(); args.add(source); Collections.addAll(args,values);
        // Profile credentials are copied only within SQL. They must not enter previews, logs or Java objects.
        String fields=name.equals("mes_pro_process_pool_team_employee_profile") ? "id,leader_user_id,system_user_id,employee_type,update_time" : "*";
        return db.queryForList("SELECT "+fields+" FROM `"+name+"` WHERE tenant_id=? AND deleted=0 AND "+predicate+" ORDER BY id",args.toArray());
    }
    private Map<String,Object> one(String table,String where,Object... args) {
        var rows=find(table,where,args);
        require(rows.size()==1,"需要唯一有效记录："+table+"，实际 "+rows.size()+" 条");
        return rows.get(0);
    }
    private void add(String table,List<Map<String,Object>> rows,Map<String,String> refs,String... clear) {
        tables.add(new Table(table,rows,refs,Set.of(clear)));
    }
    private static Set<Long> refs(List<Map<String,Object>> rows,String field) {
        Set<Long> result=new TreeSet<>();
        for (var row:rows) if (row.get(field)!=null && number(row,field)>0) result.add(number(row,field));
        return result;
    }
    private static String in(Set<Long> ids) {
        return ids.isEmpty()?"(NULL)":ids.stream().map(String::valueOf).collect(Collectors.joining(",","(",")"));
    }
    String fingerprint() { return signature; }
    int count(String table) { return tables.stream().filter(t -> t.name.equals(table)).findFirst().orElseThrow().rows.size(); }

    void copy(Destination destination,long actor) {
        var rows=new EdhrRowCopy(db,source,destination,actor);
        for (var table:tables) rows.write(table, columns.get(table.name));
        long target=destination.tenant();
        long newVersion=rows.get(VERSION,version);
        var published=recipe.publish(rows,newVersion,scheduleIds(rows));
        require(db.update("UPDATE mes_pro_route_version SET route_snapshot_json=?,route_snapshot_sha256=? WHERE tenant_id=? AND id=? AND route_id=?",
                published.json(),published.digest(),target,newVersion,rows.get(ROUTE,route))==1,"正式路线写入失败");
        require(db.update("""
                INSERT INTO mes_pro_route_device_identity_snapshot(tenant_id,route_version_id,identities_json,identities_sha256,capture_source,captured_by)
                SELECT ?,?,identities_json,identities_sha256,capture_source,? FROM mes_pro_route_device_identity_snapshot
                WHERE tenant_id=? AND route_version_id=? AND JSON_LENGTH(identities_json)=0 AND identities_sha256=SHA2(identities_json,256)""",
                target,newVersion,actor,source,version)==1,"设备身份快照缺失或存在未映射的设备");
        long newQA=rows.get(QA,qa), newQaVersion=rows.get(QA_VERSION,qaVersion);
        require(db.update("UPDATE mes_qa_inspection_regulation_version SET snapshot_json=? WHERE tenant_id=? AND id=? AND regulation_id=?",
                recipe.qa(rows),target,newQaVersion,newQA)==1,"QA 正式快照写入失败");
        require(db.update("UPDATE mes_qa_inspection_regulation SET current_version_id=? WHERE tenant_id=? AND id=?",newQaVersion,target,newQA)==1,"QA 当前版本写入失败");
        copySettings(target);
        validateParticipants(target, recipe.leaders().stream().map(id -> rows.get(USER,id)).collect(Collectors.toSet()),
                passwordMaxAge);
    }

    private void copySettings(long target) {
        db.update("""
                INSERT INTO infra_tenant_config(tenant_id,category,type,name,config_key,value,visible,remark,creator,updater)
                SELECT ?,s.category,s.type,s.name,s.config_key,s.value,s.visible,s.remark,s.creator,s.updater FROM infra_tenant_config s
                WHERE s.tenant_id=? AND s.deleted=0 AND s.config_key IN """ + CONFIG_KEYS + " ON DUPLICATE KEY UPDATE value=s.value",target,source);
        require(db.queryForObject("SELECT COUNT(*) FROM infra_tenant_config s JOIN infra_tenant_config d ON d.config_key=s.config_key "
                +"AND d.tenant_id=? AND d.deleted=0 AND d.value=s.value WHERE s.tenant_id=? AND s.deleted=0 AND s.config_key IN "+CONFIG_KEYS,
                Integer.class,target,source)==3,"副本业务配置核验失败");
        // Tenant creation already provisioned its contact. Never create two grants for one user.
        String matchingAccounts = """
                FROM dcc_electronic_signature_authorization a
                JOIN system_users s ON s.id=a.user_id AND s.tenant_id=a.tenant_id AND s.deleted=0
                JOIN system_users d ON d.tenant_id=? AND d.canonical_username=s.canonical_username AND d.deleted=0
                LEFT JOIN dcc_electronic_signature_authorization g ON g.tenant_id=d.tenant_id AND g.user_id=d.id AND g.deleted=0
                WHERE a.tenant_id=? AND a.deleted=0
                """;
        db.update("""
                UPDATE dcc_electronic_signature_authorization g
                JOIN system_users d ON d.tenant_id=g.tenant_id AND d.id=g.user_id AND d.deleted=0
                JOIN system_users s ON s.tenant_id=? AND s.canonical_username=d.canonical_username AND s.deleted=0
                JOIN dcc_electronic_signature_authorization a ON a.tenant_id=s.tenant_id AND a.user_id=s.id AND a.deleted=0
                SET g.electronic_signature_enabled=a.electronic_signature_enabled,g.authorization_state=a.authorization_state,
                    g.locked_until=a.locked_until,g.lock_reason=a.lock_reason,g.last_failure_at=a.last_failure_at,g.failure_count=a.failure_count
                WHERE g.tenant_id=? AND g.deleted=0
                """, source, target);
        db.update("""
                INSERT INTO dcc_electronic_signature_authorization(tenant_id,user_id,electronic_signature_enabled,authorization_state,
                    locked_until,lock_reason,last_failure_at,failure_count,creator,updater)
                SELECT d.tenant_id,d.id,a.electronic_signature_enabled,a.authorization_state,a.locked_until,a.lock_reason,a.last_failure_at,
                    a.failure_count,d.id,d.id
                """ + matchingAccounts + " AND g.id IS NULL", target, source);
        int matched = db.queryForObject("SELECT COUNT(*) " + matchingAccounts + """
                AND g.id IS NOT NULL AND g.electronic_signature_enabled=a.electronic_signature_enabled
                AND g.authorization_state=a.authorization_state AND g.locked_until <=> a.locked_until
                AND g.lock_reason <=> a.lock_reason AND g.last_failure_at <=> a.last_failure_at AND g.failure_count=a.failure_count
                """, Integer.class, target, source);
        require(matched == authorizations, "签名授权核验失败");
    }
}
