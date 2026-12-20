package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyCatalog;
import cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyTable;
import java.util.*;
import static cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyTable.of;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;

/** Explicit business data only. Never copy sync jobs, outbound connection settings or audit decisions. */
public final class BusinessCopyCatalog {
    private static final String USER = "system_users", MASTER = "mdm_product", PROJECT = "dcc_project_code";
    public enum Scope { ACCOUNTS, ERP, PRODUCTS, DEVICES, DOCUMENT_RULES, CERTIFICATES, SHOWROOM, EDHR }
    private final List<ErpTenantCopyTable> tables = new ArrayList<>();

    static List<ErpTenantCopyTable> select(Set<Scope> scopes) {
        require(scopes.contains(Scope.ACCOUNTS), "新租户必须复制组织、账号与业务权限");
        var plan = new BusinessCopyCatalog();
        if (scopes.contains(Scope.PRODUCTS) || scopes.contains(Scope.ERP) || scopes.contains(Scope.SHOWROOM))
            plan.tables.add(of(MASTER,"产品主数据"));
        if (scopes.contains(Scope.PRODUCTS)) plan.products();
        if (scopes.contains(Scope.ERP)) plan.erp();
        if (scopes.contains(Scope.DEVICES)) plan.devices();
        if (scopes.contains(Scope.DOCUMENT_RULES)) plan.documents();
        if (scopes.contains(Scope.PRODUCTS) && scopes.contains(Scope.DOCUMENT_RULES)) {
            plan.tables.add(of("dcc_project_file_template_item","项目文件模板","file_type_taxonomy_id","dcc_file_type_taxonomy","project_code_id",PROJECT));
        }
        if (scopes.contains(Scope.CERTIFICATES)) {
            require(scopes.containsAll(Set.of(Scope.PRODUCTS,Scope.DOCUMENT_RULES)),"注册证需要同时选择产品项目与文控分类");
            plan.certificates();
        }
        if (scopes.contains(Scope.SHOWROOM)) plan.showroom();
        return plan.tables.stream().map(BusinessCopyCatalog::withAsset).toList();
    }

    private static ErpTenantCopyTable withAsset(ErpTenantCopyTable t) {
        String field = switch (t.table()) {
            case "showroom_company_revision", "showroom_product_revision", "showroom_award_revision" -> "cover_image";
            case "showroom_hall" -> "canvas_background_image_url";
            case "mes_pro_process" -> "sop_file_url";
            case "erp_purchase_order", "erp_sale_order", "erp_purchase_in", "erp_purchase_return", "erp_sale_out",
                    "erp_sale_return", "erp_stock_check", "erp_stock_in", "erp_stock_out", "erp_stock_move" -> "file_url";
            default -> null;
        };
        if (field == null) return t;
        var refs = new LinkedHashMap<>(t.references());
        refs.put(field,"@url");
        return new ErpTenantCopyTable(t.table(), t.label(), t.predicate(), refs, t.resets());
    }

    private void products() {
        tables.addAll(List.of(
            of(PROJECT,"项目", "product_master_id",MASTER,"project_leader_user_id",USER)
                    .where("s.library_scope='PROJECT'").reset("last_import_batch_id",null),
            of("dcc_project_code_alias_mapping","项目别名","project_code_id",PROJECT),
            of("dcc_project_access_rule","项目访问权限","dcc_project_code_id",PROJECT,"subject_id","@subject"),
            of("dcc_product_catalog","产品目录"),
            of("dcc_data_relation","已确认产品项目关系","product_catalog_id","dcc_product_catalog","project_code_id",PROJECT,"confirmed_by",USER)
                    .reset("registration_certificate_id",null),
            of("dcc_product_visibility_group","产品可见组","dept_id","system_dept"),
            of("dcc_product_visibility_group_member","产品组人员","group_id","dcc_product_visibility_group","user_id",USER),
            of("dcc_product_visibility_group_product","产品组产品","group_id","dcc_product_visibility_group","product_master_id",MASTER),
            of("dcc_folder_template","文件夹模板","edited_by_user_id",USER),
            of("dcc_project_folder","项目文件夹","project_code_id",PROJECT,"parent_id","dcc_project_folder","source_template_id","dcc_folder_template")
                    .where("EXISTS (SELECT 1 FROM dcc_project_code p WHERE p.id=s.project_code_id AND p.tenant_id=s.tenant_id AND p.deleted=0 AND p.library_scope='PROJECT')"),
            of("dcc_project_product_create_request","产品项目关联来源","applicant_user_id",USER,"reviewer_user_id",USER,
                    "approver_user_id",USER,"generated_project_code_id",PROJECT,"generated_product_catalog_id","dcc_product_catalog",
                    "previous_request_id","dcc_project_product_create_request","project_leader_user_id",USER,"folder_template_id","dcc_folder_template",
                    "write_operator_user_id",USER,"configured_reviewer_user_id",USER,"reviewer_role_id","system_role")
                    .where("EXISTS (SELECT 1 FROM dcc_project_product_relation r WHERE r.tenant_id=s.tenant_id AND r.request_id=s.id AND r.deleted=0)")
                    .reset("relation_id",null),
            of("dcc_project_product_relation","产品与项目关系","request_id","dcc_project_product_create_request",
                    "project_code_id",PROJECT,"product_catalog_id","dcc_product_catalog")
        ));
    }

    private void erp() {
        tables.add(of("erp_account","结算账户"));
        for (var table : ErpTenantCopyCatalog.tables()) {
            // Here we own the complete order ledgers, not just orders imported by Kingdee.
            tables.add(switch (table.table()) {
                case "erp_purchase_order" -> of(table.table(),table.label(),"supplier_id","erp_supplier","account_id","erp_account");
                case "erp_sale_order" -> of(table.table(),table.label(),"customer_id","erp_customer","account_id","erp_account","sale_user_id",USER);
                case "erp_purchase_order_items", "erp_sale_order_items" -> new ErpTenantCopyTable(table.table(),table.label(),"1=1",table.references(),Map.of());
                case "mes_md_item" -> of(table.table(),table.label(),"unit_measure_id","mes_md_unit_measure","item_type_id","mes_md_item_type","product_master_id",MASTER);
                case "mes_pro_work_order" -> table.reset("output_accounting_status",null,"output_accounting_reason",null,"batch_code",null);
                default -> table;
            });
        }
        tables.add(of("mes_md_item_batch_config","物料批次配置","item_id","mes_md_item"));
        tables.add(of("mes_md_product_bom","生产物料清单","item_id","mes_md_item","bom_item_id","mes_md_item"));
        for (String type : List.of("purchase_in","purchase_return","sale_out","sale_return")) {
            boolean sale = type.startsWith("sale");
            String party = sale ? "customer" : "supplier", order = sale ? "erp_sale_order" : "erp_purchase_order";
            String name = "erp_" + type;
            tables.add(sale ? of(name,"销售出退库",party+"_id","erp_"+party,"order_id",order,"account_id","erp_account","sale_user_id",USER)
                    : of(name,"采购入退库",party+"_id","erp_"+party,"order_id",order,"account_id","erp_account"));
            tables.add(of(name+"_items","出入库明细",type.substring(type.indexOf('_')+1)+"_id",name,"order_item_id",order+"_items",
                    "warehouse_id","erp_warehouse","product_id","erp_product","product_unit_id","erp_product_unit"));
        }
        tables.addAll(List.of(of("erp_stock_in","其他入库","supplier_id","erp_supplier"),
                of("erp_stock_out","其他出库","customer_id","erp_customer"),of("erp_stock_move","调拨"),of("erp_stock_check","盘点")));
        for (String type : List.of("in","out","check"))
            tables.add(of("erp_stock_"+type+"_item","库存单明细",type+"_id","erp_stock_"+type,"warehouse_id","erp_warehouse",
                    "product_id","erp_product","product_unit_id","erp_product_unit"));
        tables.addAll(List.of(
            of("erp_stock_move_item","调拨明细","move_id","erp_stock_move","from_warehouse_id","erp_warehouse","to_warehouse_id","erp_warehouse",
                    "product_id","erp_product","product_unit_id","erp_product_unit"),
            of("erp_stock_record","库存流水","warehouse_id","erp_warehouse","product_id","erp_product","biz_id","@stock","biz_item_id","@stock"),
            of("erp_finance_payment","付款单","finance_user_id",USER,"supplier_id","erp_supplier","account_id","erp_account"),
            of("erp_finance_payment_item","付款单明细","payment_id","erp_finance_payment","biz_id","@payment"),
            of("erp_finance_receipt","收款单","finance_user_id",USER,"customer_id","erp_customer","account_id","erp_account"),
            of("erp_finance_receipt_item","收款单明细","receipt_id","erp_finance_receipt","biz_id","@receipt")
        ));
    }

    private void devices() {
        tables.addAll(List.of(
            of("mes_md_workshop","车间","charge_user_id",USER), of("mes_pro_process","工序"),
            of("mes_cal_plan","日历计划"),of("mes_cal_plan_shift","班次","plan_id","mes_cal_plan"),
            of("mes_cal_team","班组"),of("mes_cal_team_member","班组成员","team_id","mes_cal_team","user_id",USER),
            of("mes_cal_plan_team","排班","plan_id","mes_cal_plan","team_id","mes_cal_team"),
            of("mes_md_production_line","产线","workshop_id","mes_md_workshop","calendar_plan_id","mes_cal_plan"),
            of("mes_wm_warehouse","仓库","charge_user_id",USER),of("mes_wm_warehouse_location","库区","warehouse_id","mes_wm_warehouse"),
            of("mes_wm_warehouse_area","库位","location_id","mes_wm_warehouse_location"),
            of("mes_md_workstation","工作站","workshop_id","mes_md_workshop","process_id","mes_pro_process","production_line_id","mes_md_production_line",
                    "warehouse_id","mes_wm_warehouse","location_id","mes_wm_warehouse_location","area_id","mes_wm_warehouse_area"),
            of("mes_md_workstation_worker","工位岗位","workstation_id","mes_md_workstation","post_id","system_post"),
            of("mes_dv_machinery_type","设备类型","parent_id","mes_dv_machinery_type"),
            of("mes_dv_machinery","设备","machinery_type_id","mes_dv_machinery_type","workshop_id","mes_md_workshop"),
            of("mes_dv_machinery_process","设备工序","machinery_id","mes_dv_machinery","process_id","mes_pro_process"),
            of("mes_md_workstation_machine","工位设备","workstation_id","mes_md_workstation","machinery_id","mes_dv_machinery"),
            of("mes_pro_process_pool_team_device","班组设备","leader_user_id",USER),
            of("mes_pro_process_pool_team_process_device","设备分组","leader_user_id",USER,"device_id","mes_pro_process_pool_team_device","process_id","mes_pro_process")
        ));
    }

    private void documents() {
        String category="dcc_file_category", directory="dcc_file_directory";
        tables.addAll(List.of(
            of("bpm_business_approval_policy","受控文件业务审批策略").where("s.system_code='DCC' AND s.object_type='CONTROLLED_FILE' AND s.status='PUBLISHED'"),
            of("dcc_admin_full_config_managed_scope","文控管理范围"),
            of("dcc_electronic_signature_image","当前签名图片","user_id",USER,"uploaded_by",USER,"file_id","infra_file")
                    .where("s.active=1 AND s.image_status='ACTIVE'").reset("referenced_count",0),
            of("dcc_approval_position","审批职位"),of("dcc_position_assignment","审批人员","position_id","dcc_approval_position","system_post_id","system_post","user_id",USER),
            of("dcc_file_type_taxonomy","文件分类体系","parent_id","dcc_file_type_taxonomy"),
            of(category,"文件分类","parent_id",category,"file_type_taxonomy_id","dcc_file_type_taxonomy"),
            of(directory,"文控目录","parent_id",directory),
            of("dcc_category_directory_binding","分类目录绑定","category_id",category,"directory_id",directory),
            of("dcc_directory_access_rule","目录访问规则","directory_id",directory,"subject_id","@subject"),
            of("dcc_file_category_match_rule","分类匹配","category_id",category),
            of("dcc_file_category_permission_rule","分类权限","category_id",category,"subject_id","@subject"),
            of("dcc_category_view_matrix_rule","查看权限","category_id",category,"subject_id","@subject"),
            of("dcc_file_category_training_rule","分类培训","category_id",category,"department_id","system_dept"),
            of("dcc_file_category_distribution_rule","分类分发","category_id",category,"department_id","system_dept"),
            of("dcc_category_approval_route","审批路线","category_id",category),
            of("dcc_category_approval_route_node","审批节点","route_id","dcc_category_approval_route","candidate_source_id","@candidate",
                    "candidate_source_ids","@candidate","subject_id","@subject"),
            of("dcc_approval_print_template","审批打印模板","template_file_id","infra_file")
        ));
    }

    private void certificates() {
        String certificate="dcc_registration_certificate", version=certificate+"_version", snapshot=certificate+"_snapshot";
        String current="SELECT c.current_version_id FROM dcc_registration_certificate c WHERE c.tenant_id=s.tenant_id AND c.deleted=0 AND c.status='ACTIVE'";
        tables.addAll(List.of(
            of("mdm_enterprise","企业主体"),
            of("mdm_role_company_scope","角色企业权限","company_id","mdm_enterprise","role_id","system_role"),
            of("mdm_user_company_scope","用户企业权限","company_id","mdm_enterprise","user_id",USER),
            of(certificate,"有效注册证","owner_company_id","mdm_enterprise","product_master_id",MASTER,"project_code_id",PROJECT)
                    .where("s.status='ACTIVE'").reset("current_version_id",null,"current_snapshot_id",null,"pending_version_id",null),
            of(version,"注册证当前版本","certificate_id",certificate,"formalized_by",USER,"voided_by",USER)
                    .where("s.id IN ("+current+")").reset("base_snapshot_id",null),
            of(snapshot,"当前注册证快照","version_id",version,"facts_json","@certificateJson","entrusted_enterprises_json","@certificateJson")
                    .where("s.id IN (SELECT c.current_snapshot_id FROM dcc_registration_certificate c WHERE c.tenant_id=s.tenant_id AND c.deleted=0 AND c.status='ACTIVE')")
                    .reset("source_change_id",null),
            of(snapshot+"_entrusted","受托企业","snapshot_id",snapshot,"enterprise_id","mdm_enterprise")
                    .where("s.snapshot_id IN (SELECT c.current_snapshot_id FROM dcc_registration_certificate c WHERE c.tenant_id=s.tenant_id AND c.deleted=0 AND c.status='ACTIVE')"),
            of(certificate+"_file","注册证正式附件","owner_id",version,"infra_file_id","infra_file","bound_by",USER,
                    "dcc_project_code_id",PROJECT,"file_type_taxonomy_id","dcc_file_type_taxonomy")
                    .where("s.owner_type='VERSION' AND s.status='BOUND' AND s.owner_id IN ("+current+")"),
            of(certificate+"_reminder_config","注册证提醒人员","threshold_recipient_user_ids_json","@users").reset("enabled",false)
        ));
    }

    private void showroom() {
        tables.addAll(List.of(
            of("showroom_keyword","展厅关键词"),of("showroom_hall","展厅"),
            of("showroom_company","展厅企业").reset("current_revision_id",null),
            of("showroom_product","展厅产品","product_master_id",MASTER).reset("current_revision_id",null),
            of("showroom_award","展厅奖项").reset("current_revision_id",null),
            of("showroom_company_revision","企业版本","company_id","showroom_company","submitted_by",USER,"approved_by",USER),
            of("showroom_award_revision","奖项版本","award_id","showroom_award","submitted_by",USER,"approved_by",USER),
            of("showroom_product_revision","产品版本","product_id","showroom_product","owner_company_id","showroom_company","submitted_by",USER,"approved_by",USER),
            of("showroom_product_revision_attachment","展厅附件","product_id","showroom_product","product_revision_id","showroom_product_revision","file_id","infra_file"),
            of("showroom_product_revision_relation","产品关联","product_revision_id","showroom_product_revision","related_product_id","showroom_product"),
            of("showroom_hall_item","展厅展项","hall_id","showroom_hall","item_id","@exhibit"),
            of("showroom_hall_product","展厅产品布局","hall_id","showroom_hall","product_id","showroom_product"),
            of("showroom_product_frozen_hall_mapping","冻结展项","product_id","showroom_product","hall_id","showroom_hall")
        ));
    }
}
