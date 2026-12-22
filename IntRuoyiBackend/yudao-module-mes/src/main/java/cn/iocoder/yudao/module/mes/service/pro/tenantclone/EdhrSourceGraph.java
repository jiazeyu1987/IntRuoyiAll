package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.module.system.enums.permission.RoleCodeEnum;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteSnapshotCanonicalizer;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.*;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRowCopy.number;

/** An active production route, optionally with a selected unstarted order. */
final class EdhrSourceGraph extends EdhrSourceTables {
    private static final String USER="system_users", ROUTE="mes_pro_route", VERSION="mes_pro_route_version",
            STEP="mes_pro_route_process", PROCESS="mes_pro_process", STATION="mes_md_workstation",
            ITEM="mes_md_item", ORDER="mes_pro_work_order", PROJECT="dcc_project_code",
            QA_VERSION="mes_qa_inspection_regulation_version",
            SCHEDULE="mes_pro_route_schedule_config", CALENDAR="mes_pro_schedule_calendar_rule";
    private static final String CONFIG_KEYS="('mes.edhr.release.dossier.requirements','mes.edhr.recordbook.global.enabled')";
    record Table(String name,List<Map<String,Object>> rows,Map<String,String> references,Set<String> clear,
                 Set<String> custom, BiFunction<Map<String,Object>,EdhrRecipe.Ids,Map<String,Object>> transform) {
        Table(String name,List<Map<String,Object>> rows,Map<String,String> references,Set<String> clear) {
            this(name,rows,references,clear,Set.of(),(row,ids) -> Map.of());
        }
        Map<String,Object> values(Map<String,Object> row,EdhrRecipe.Ids ids) {
            var result=transform.apply(row,ids);
            require(result.keySet().equals(custom),"缺少专用字段映射："+name);
            return result;
        }
    }
    private final Map<String,List<String>> columns = new LinkedHashMap<>();
    private final long route,version;
    private final EdhrRecipe recipe;
    private final String identityJson, identityHash;
    private final String signature;
    private final List<Map<String,Object>> schedules;
    private final int configCount;
    final Set<String> sopUrls=new TreeSet<>();

    EdhrSourceGraph(JdbcTemplate db, MesProRouteSnapshotCanonicalizer canonical, long source, String code,
                    Map<String,Object> routeRow, boolean deviceScope, EdhrStaticReports reports, Set<Long> selectedRoutes,Set<Long> selectedSteps,Map<String,Map<Long,Long>> organization) {
        super(db,source);
        var order=code==null ? null : one(ORDER,"code=? AND order_source_type=2 AND business_status='6' AND status=1 AND temporary_frozen=0 AND quantity>0 AND quantity_produced=0 AND quantity_changed=0 "
                +"AND quantity_scheduled=0 AND finish_date IS NULL AND cancel_date IS NULL AND client_id IS NULL AND vendor_id IS NULL AND release_decision_id IS NULL AND released_at IS NULL AND released_by IS NULL",code);
        Long work=order==null ? null : number(order,"id");
        if (order!=null) require(find("mes_pro_process_pool_active_order","work_order_id=?",work).isEmpty(),"请选用尚未加入活跃订单的生产订单");
        route=number(routeRow,"id");
        var published=one(VERSION,"route_id=? AND active=1 AND lifecycle_status='ACTIVE'",route);
        version=number(published,"id");
        var projectBindings=find("mes_pro_route_dcc_project_binding","route_id=?",route);
        var projects=find(PROJECT,"id IN "+in(refs(projectBindings,"dcc_project_code_id")));
        for (var project:projects) {
            // Recognition stores names and business codes, not route/step database identities.
            if (project.get("batch_record_total_recognition_json")!=null)
                EdhrRecipe.parse((String)project.get("batch_record_total_recognition_json"));
        }
        recipe=new EdhrRecipe(canonical,route,(String)published.get("route_snapshot_json"),(String)published.get("route_snapshot_sha256"));
        if (order!=null) {
            require(recipe.items().contains(number(order,"product_id")),"生产订单产品与发布版路线不匹配");
            one("mes_pro_route_product","route_id=? AND item_id=?",route,number(order,"product_id"));
        }
        var productBoms=find(EdhrRecipe.BOM,"route_id=?",route);
        var inspections=new EdhrInspections(this,refs(projects,"id"),recipe.machines);
        List<Map<String,Object>> materialRows=order==null ? List.of() : find("mes_kingdee_production_material_list","work_order_id=?",work);
        List<Map<String,Object>> bom=order==null ? List.of() : find("mes_pro_work_order_bom","work_order_id=?",work);
        require(order==null || !materialRows.isEmpty(),"生产订单没有生产用料清单");
        var itemIds=new TreeSet<>(recipe.items());
        itemIds.addAll(refs(materialRows,"child_material_id")); itemIds.addAll(refs(materialRows,"product_id"));
        itemIds.addAll(refs(bom,"item_id"));
        itemIds.addAll(refs(productBoms,"product_id"));
        itemIds.addAll(refs(productBoms,"item_id"));
        var items=find(ITEM,"id IN "+in(itemIds));
        require(items.size()==itemIds.size(),"工序或订单引用了缺失的物料");
        var masters=refs(items,"product_master_id"); masters.addAll(refs(projects,"product_master_id"));
        add("mdm_product",find("mdm_product","id IN "+in(masters)),Map.of());
        add(PROJECT,projects,Map.of("product_master_id","mdm_product","project_leader_user_id",USER),"last_import_batch_id");
        add("mes_md_unit_measure",find("mes_md_unit_measure","1=1"),Map.of("primary_id","mes_md_unit_measure"));
        add("mes_md_item_type",find("mes_md_item_type","1=1"),Map.of("parent_id","mes_md_item_type"));
        add(ITEM,items,Map.of("unit_measure_id","mes_md_unit_measure","item_type_id","mes_md_item_type","product_master_id","mdm_product"));
        // A route BOM refers to the product's own material list. ERP, when selected, owns the same rows.
        String materialBom="mes_md_product_bom";
        add(materialBom,productBoms.isEmpty() ? List.of() : find(materialBom,
                "EXISTS (SELECT 1 FROM mes_pro_route_product_bom b WHERE b.tenant_id=? AND b.deleted=0 AND b.route_id=? "+
                "AND b.product_id=mes_md_product_bom.item_id AND b.item_id=mes_md_product_bom.bom_item_id)",source,route),
                Map.of("item_id",ITEM,"bom_item_id",ITEM));
        add("erp_product_unit",find("erp_product_unit","1=1"),Map.of());
        add("erp_product_category",find("erp_product_category","1=1"),Map.of("parent_id","erp_product_category"));
        add("erp_product",find("erp_product","bar_code IN (SELECT code FROM mes_md_item WHERE tenant_id=? AND deleted=0 AND id IN "+in(itemIds)+")",source),
                Map.of("category_id","erp_product_category","unit_id","erp_product_unit"));
        if (order!=null) {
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
        }
        var steps=find(STEP,"route_id=?",route);
        var stations=find(STATION,"id IN "+in(refs(steps,"workstation_id")));
        require(deviceScope || find("mes_md_workstation_machine","workstation_id IN "+in(refs(stations,"id"))).isEmpty(),"该工作站另有设备关联，请同时选择车间、工位、设备与分组");
        String equipment="mes_qa_inspection_regulation_item_equipment", group="mes_pqc_item_equipment_config",
                numbers="mes_pqc_item_equipment_number_config";
        String versions=in(inspections.versionIds());
        var inspectionEquipment=find(equipment,"regulation_version_id IN "+versions);
        var groups=find(group,"item_code IN (SELECT item_code FROM mes_qa_inspection_regulation_item WHERE tenant_id=? AND regulation_version_id IN "+versions+" AND deleted=0)",source);
        var groupNumbers=find(numbers,"config_id IN "+in(refs(groups,"id")));
        Set<Long> machines=new TreeSet<>(recipe.machines);
        for (var list:List.of(inspectionEquipment,groups,groupNumbers)) machines.addAll(refs(list,"equipment_id"));
        require(deviceScope || machines.isEmpty(),"共享设备或检验设备依赖设备资料，请同时选择车间、工位、设备与分组");
        var machinery=find(EdhrRecipe.MACHINE,"id IN "+in(machines));
        require(machinery.size()==machines.size(),"共享设备或检验设备已不存在");
        var workshops=refs(stations,"workshop_id"); workshops.addAll(recipe.workshops); workshops.addAll(refs(machinery,"workshop_id"));
        add(EdhrRecipe.WORKSHOP,find(EdhrRecipe.WORKSHOP,"id IN "+in(workshops)),Map.of("charge_user_id",USER));
        add(EdhrRecipe.MACHINE_TYPE,machines.isEmpty() ? List.of() : find(EdhrRecipe.MACHINE_TYPE,"1=1"),Map.of("parent_id",EdhrRecipe.MACHINE_TYPE));
        add(EdhrRecipe.MACHINE,machinery,Map.of("machinery_type_id",EdhrRecipe.MACHINE_TYPE,"workshop_id",EdhrRecipe.WORKSHOP));
        var processIds=refs(steps,"process_id");
        processIds.addAll(recipe.bomProcesses);
        processIds.addAll(refs(productBoms,"process_id"));
        add(new Table(PROCESS,find(PROCESS,"id IN "+in(processIds)),Map.of(),Set.of(),Set.of("sop_file_url"),
                (row,ids) -> Collections.singletonMap("sop_file_url",EdhrRecipe.sop((String)row.get("sop_file_url"),ids))));
        add(STATION,stations,Map.of("workshop_id","mes_md_workshop","process_id",PROCESS,"production_line_id","mes_md_production_line",
                "warehouse_id","mes_wm_warehouse","location_id","mes_wm_warehouse_location","area_id","mes_wm_warehouse_area"));
        var hierarchy=new LinkedList<Map<String,Object>>();
        Set<Long> visited=new HashSet<>();
        var node=routeRow;
        while (true) {
            require(visited.add(number(node,"id")),"工艺路线目录存在循环");
            hierarchy.addFirst(node);
            if (node.get("parent_id")==null || number(node,"parent_id")==0) break;
            node=one(ROUTE,"id=? AND node_type='GROUP'",number(node,"parent_id"));
        }
        add(ROUTE,hierarchy,Map.of("parent_id",ROUTE));
        add("mes_pro_route_product",find("mes_pro_route_product","route_id=?",route),Map.of("route_id",ROUTE,"item_id",ITEM));
        add(EdhrRecipe.BOM,productBoms,Map.of("route_id",ROUTE,"process_id",PROCESS,"product_id",ITEM,"item_id",ITEM));
        add("mes_pro_route_dcc_project_binding",projectBindings,Map.of("route_id",ROUTE,"dcc_project_code_id",PROJECT));
        add(recipe.forms.legacy(STEP,steps,Map.of("route_id",ROUTE,"process_id",PROCESS,"workstation_id",STATION,"next_process_id",PROCESS)));
        for(String name:List.of("mes_pro_route_process_flow_layout","mes_pro_route_process_flow_boundary_edge"))
            add(name,find(name,"route_id=?",route),Map.of("route_id",ROUTE,"route_process_id",STEP));
        add("mes_pro_route_process_flow_edge",find("mes_pro_route_process_flow_edge","route_id=?",route),Map.of("route_id",ROUTE,"source_route_process_id",STEP,"target_route_process_id",STEP));
        add("mes_pro_route_flow_config",find("mes_pro_route_flow_config","route_id=?",route),Map.of("route_id",ROUTE));
        var processConfigs=find(EdhrForms.CONFIG,"route_id=?",route);
        add(recipe.forms.legacy(EdhrForms.CONFIG,processConfigs,Map.of("route_id",ROUTE,
                "route_process_id",STEP,"route_flow_config_id","mes_pro_route_flow_config")));
        recipe.forms.collect(this,reports,route,processConfigs,selectedSteps,selectedRoutes);
        recipe.forms.collectPolicies(this,version);
        add(VERSION,List.of(published),Map.of("route_id",ROUTE,"last_saved_by",USER,"submitted_by",USER,"published_by",USER),
                "source_route_version_id","approval_process_instance_id","change_summary_json","validation_result_json");
        schedules=find(SCHEDULE,"route_version_id=?",version);
        add(CALENDAR,find(CALENDAR,"id IN "+in(refs(schedules,"calendar_rule_id"))),Map.of());
        add(SCHEDULE,schedules,Map.of("route_version_id",VERSION,"item_id",ITEM,"route_process_id",STEP,"calendar_rule_id",CALENDAR),"copied_from_config_id");
        inspections.collect(this);
        add(equipment,inspectionEquipment,Map.of("regulation_version_id",QA_VERSION,"equipment_id",EdhrRecipe.MACHINE));
        add(group,groups,Map.of("equipment_id",EdhrRecipe.MACHINE));
        add(numbers,groupNumbers,Map.of("equipment_id",EdhrRecipe.MACHINE,"config_id",group));
        add("mes_pro_process_pool_team_device",find("mes_pro_process_pool_team_device","1=1"),Map.of("leader_user_id",USER));
        recipe.production.collect(this,refs(steps,"id"),version,db,source);
        var snapshots=db.queryForList("SELECT identities_json,identities_sha256 FROM mes_pro_route_device_identity_snapshot WHERE tenant_id=? AND route_version_id=?",source,version);
        require(snapshots.size()==1,"正式路线设备身份快照缺失或不唯一");
        identityJson=(String)snapshots.get(0).get("identities_json");
        identityHash=(String)snapshots.get(0).get("identities_sha256");
        add("mes_pro_process_pool_team_employee_profile",find("mes_pro_process_pool_team_employee_profile","1=1"),Map.of("leader_user_id",USER,"system_user_id",USER));
        add("mes_pro_process_pool_team_leader_scope",find("mes_pro_process_pool_team_leader_scope","1=1"),Map.of("leader_user_id",USER,
                "employee_user_id","employee","work_order_id",ORDER,"process_id",PROCESS,"workstation_id",STATION,"production_line_id",ROUTE,"equipment_id","mes_pro_process_pool_team_device"));
        var configs=find("infra_tenant_config","config_key IN "+CONFIG_KEYS);
        configCount=configs.size();
        recipe.bindProjections(tables);
        validateGraph(selectedRoutes,selectedSteps,organization);
        signature=DigestUtil.sha256Hex(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(List.of(tables.stream().map(Table::rows).toList(),configs,columns,identityHash,recipe.production.evidence(),recipe.forms.policyEvidence(),recipe.forms.historicalScopes())));
    }

    static Map<String,Map<Long,Long>> organization(JdbcTemplate db,long source) {
        Map<String,Map<Long,Long>> known = new HashMap<>();
        Map<Long,Long> users = new HashMap<>();
        for (long user : db.queryForList("SELECT id FROM system_users WHERE tenant_id=? AND deleted=0", Long.class, source)) {
            users.put(user, user);
        }
        known.put(USER, users);
        Map<Long,Long> roles=new HashMap<>();
        for (var role:db.queryForList("SELECT id,code FROM system_role WHERE tenant_id=? AND deleted=0",source)) {
            if (!RoleCodeEnum.isAdminRole(role.get("code").toString().trim().toLowerCase(Locale.ROOT)))
                roles.put(number(role,"id"),number(role,"id"));
        }
        known.put("system_role",roles);
        Map<Long,Long> departments=new HashMap<>();
        for (long id:db.queryForList("SELECT id FROM system_dept WHERE tenant_id=? AND deleted=0",Long.class,source))
            departments.put(id,id);
        known.put("system_dept",departments);
        return known;
    }

    // Resolve in INSERT order. Only an explicit permission object can point at another selected step.
    private void validateGraph(Set<Long> selectedRoutes,Set<Long> selectedSteps,Map<String,Map<Long,Long>> organization) {
        var known=new HashMap<>(organization);
        EdhrRecipe.Ids lookup = new EdhrRecipe.Ids() {
            @Override public long get(String table,long id) {
                require(known.getOrDefault(table, Map.of()).containsKey(id), "未包含来源关联：" + table + " #" + id);
                return id;
            }
            @Override public String file(String url) {
                sopUrls.add(url);
                return url;
            }
        };
        for (var table : tables) {
            Map<Long,Long> seen = new HashMap<>();
            require(known.putIfAbsent(table.name, seen) == null, "重复的复制表：" + table.name);
            if (table.rows.isEmpty()) continue;
            columns.put(table.name, EdhrRowCopy.fields(db, table));
            for (var row : table.rows) {
                if (table.name.equals(EdhrForms.SCOPE)) {
                    table.values(row,(type,id) -> STEP.equals(type) && selectedSteps.contains(id) ? id : lookup.get(type,id));
                } else table.values(row,lookup);
                table.references.forEach((field, type) -> {
                    if (row.get(field) == null) return;
                    long ref = number(row, field);
                    // All selected routes are inserted together before their shared batch versions.
                    if (table.name.equals(EdhrForms.VERSION) && field.equals("route_id")) {
                        require(selectedRoutes.contains(ref),"批记录版本引用了范围外的路线："+ref);
                        return;
                    }
                    if (ref > 0) lookup.get(EdhrRowCopy.reference(type, ref, known), ref);
                });
                long id = number(row, "id");
                require(seen.put(id, id) == null, "来源记录重复：" + table.name);
            }
        }
        recipe.publish(lookup, version, scheduleIds(lookup));
        EdhrInspections.validate(tables,lookup);
        recipe.production.identities(identityJson,identityHash,lookup);
    }

    private Map<Long,Long> scheduleIds(EdhrRecipe.Ids ids) {
        Map<Long,Long> result = new HashMap<>();
        for (var row : schedules) {
            long step = number(row, "route_process_id");
            require(result.put(step, ids.get(SCHEDULE, number(row,"id"))) == null, "工序排产配置不唯一");
        }
        return result;
    }

    static Set<Long> refs(List<Map<String,Object>> rows,String field) {
        Set<Long> result=new TreeSet<>();
        for (var row:rows) if (row.get(field)!=null && number(row,field)>0) result.add(number(row,field));
        return result;
    }
    static String in(Set<Long> ids) {
        return ids.isEmpty()?"(NULL)":ids.stream().map(String::valueOf).collect(Collectors.joining(",","(",")"));
    }
    int slots() { return recipe.forms.slots(); }
    int records() { return recipe.forms.records(); }
    String fingerprint() { return signature; }
    List<Table> tables() { return List.copyOf(tables); }
    List<String> fields(String table) { return columns.get(table); }
    EdhrProduction production() { return recipe.production; }
    void validateHistoricalScopes(List<Map<String,Object>> bindings) { recipe.forms.validateHistoricalScopes(bindings); }

    void publish(EdhrRowCopy rows,long target,long actor) {
        long newVersion=rows.get(VERSION,version);
        var published=recipe.publish(rows,newVersion,scheduleIds(rows));
        recipe.forms.copyPolicies(db,rows,source,target,actor,newVersion);
        require(db.update("UPDATE mes_pro_route_version SET route_snapshot_json=?,route_snapshot_sha256=? WHERE tenant_id=? AND id=? AND route_id=?",
                published.json(),published.digest(),target,newVersion,rows.get(ROUTE,route))==1,"正式路线写入失败");
        String identities=recipe.production.identities(identityJson,identityHash,rows);
        require(db.update("""
                INSERT INTO mes_pro_route_device_identity_snapshot(tenant_id,route_version_id,identities_json,identities_sha256,capture_source,captured_by)
                SELECT ?,?,?,?,capture_source,? FROM mes_pro_route_device_identity_snapshot
                WHERE tenant_id=? AND route_version_id=? AND identities_sha256=? AND identities_sha256=SHA2(identities_json,256)""",
                target,newVersion,identities,DigestUtil.sha256Hex(identities),actor,source,version,identityHash)==1,"设备身份快照已变化");
    }

    void copySettings(long target) {
        db.update("""
                INSERT INTO infra_tenant_config(tenant_id,category,type,name,config_key,value,visible,remark,creator,updater)
                SELECT ?,s.category,s.type,s.name,s.config_key,s.value,s.visible,s.remark,s.creator,s.updater FROM infra_tenant_config s
                WHERE s.tenant_id=? AND s.deleted=0 AND s.config_key IN """ + CONFIG_KEYS + " ON DUPLICATE KEY UPDATE value=s.value",target,source);
        require(db.queryForObject("SELECT COUNT(*) FROM infra_tenant_config s JOIN infra_tenant_config d ON d.config_key=s.config_key "
                +"AND d.tenant_id=? AND d.deleted=0 AND d.value=s.value WHERE s.tenant_id=? AND s.deleted=0 AND s.config_key IN "+CONFIG_KEYS,
                Integer.class,target,source)==configCount,"副本业务配置核验失败");
    }
}
