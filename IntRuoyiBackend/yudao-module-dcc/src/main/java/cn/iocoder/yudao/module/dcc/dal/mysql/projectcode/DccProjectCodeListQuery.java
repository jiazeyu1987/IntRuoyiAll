package cn.iocoder.yudao.module.dcc.dal.mysql.projectcode;

import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.Field;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccProjectCodePageReqVO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.List;
import java.util.Map;
import static java.util.Map.entry;
import static cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils.*;

/** SQL read projection for project discovery and the project-code list; no rows are filtered in Java. */
public final class DccProjectCodeListQuery {
    private DccProjectCodeListQuery() {}

    public static QueryWrapper<Object> filter(DccProjectCodePageReqVO request, List<Long> scope,
                                               boolean publicReader, boolean qaVisible) {
        QueryWrapper<Object> query = new QueryWrapper<>();
        if (scope != null) {
            if (scope.isEmpty()) query.apply("1 = 0"); else query.in("q.id", scope);
        }
        if (publicReader) query.eq("q.status", "ENABLE");
        query.eq(request.getProductMasterId() != null, "q.product_master_id", request.getProductMasterId());
        query.like(hasText(request.getProjectName()), "q.project_name", request.getProjectName());
        query.like(hasText(request.getProjectCode()), "q.project_code", request.getProjectCode());
        query.like(hasText(request.getProductCode()), productCodes(), request.getProductCode());
        query.like(hasText(request.getProjectLeader()), "q.project_leader", request.getProjectLeader());
        query.eq(hasText(request.getCategory()), "q.category", request.getCategory());
        query.eq(hasText(request.getPriority()), "q.priority", request.getPriority());
        query.eq(hasText(request.getStatus()), "q.status", request.getStatus());
        if (hasText(request.getKeyword())) {
            String keyword = request.getKeyword().trim();
            query.and(w -> w.like("q.doc_control_no", keyword).or().like("q.project_name", keyword)
                    .or().like("q.project_code", keyword).or().like("q.category", keyword)
                    .or().like("q.project_leader", keyword).or().like("q.project_engineer", keyword)
                    .or().like("q.storage_location", keyword));
        }
        query.eq(request.getRouteConfigured() != null, "q.route_configured", request.getRouteConfigured());
        query.eq(request.getMainBatchRecordConfigured() != null, "q.main_batch_configured", request.getMainBatchRecordConfigured());
        query.eq(request.getQaRegulationConfigured() != null, "q.qa_configured", request.getQaRegulationConfigured());
        if (Boolean.TRUE.equals(request.getRequireDccProductCode())) query.eq("q.valid_dcc_product", 1);
        return ListFilterQueryUtils.apply(request, query, Map.ofEntries(
                entry("docControlNo", text("q.doc_control_no")), entry("primaryCode", text("'无'")),
                entry("projectName", text("q.project_name")), entry("projectCode", text("q.project_code")),
                entry("productCode", textCollection(productCodes(), "SELECT 1" + productCatalogRows(), "c.product_code")),
                entry("projectLeader", text("q.project_leader")),
                entry("category", text("q.category")), entry("associatedFileCount", number("q.associated_file_count")),
                entry("batchRecordTotalRecognitionJson", text("q.batch_record_total_recognition_json")),
                entry("routeStatus", text("q.route_display")), entry("mainBatchRecordStatus", text("q.main_batch_display")),
                entry("qaRegulationStatus", text(qaVisible ? "q.qa_display" : "'无查询权限 '")),
                entry("updateTime", dateTime("q.update_time"))));
    }

    private static boolean hasText(String value) { return value != null && !value.trim().isEmpty(); }

    private static String productCodes() {
        return "(SELECT GROUP_CONCAT(DISTINCT c.product_code SEPARATOR '、')" + productCatalogRows() + ")";
    }

    /** Use confirmed/imported or completed creation bindings; never infer a product from its name/code. */
    private static String productCatalogRows() {
        return " FROM dcc_product_catalog c WHERE c.tenant_id=q.tenant_id AND c.deleted=0 AND ("
                + "EXISTS(SELECT 1 FROM dcc_data_relation dr WHERE dr.tenant_id=q.tenant_id"
                + " AND dr.project_code_id=q.id AND dr.product_catalog_id=c.id AND dr.deleted=0 AND dr.relation_status='CONFIRMED')"
                + " OR EXISTS(SELECT 1 FROM dcc_project_product_relation pr"
                + " JOIN dcc_project_product_create_request cr ON cr.id=pr.request_id AND cr.tenant_id=pr.tenant_id"
                + " AND cr.deleted=0 AND cr.status='COMPLETED' AND cr.generated_project_code_id=pr.project_code_id"
                + " AND cr.generated_product_catalog_id=pr.product_catalog_id AND cr.relation_id=pr.id"
                + " WHERE pr.tenant_id=q.tenant_id AND pr.project_code_id=q.id AND pr.product_catalog_id=c.id"
                + " AND pr.deleted=0 AND pr.relation_status='ACTIVE'))";
    }

    public static String count() { return script("COUNT(*)", false); }
    public static String page() { return script("q.*", true); }
    private static String script(String select, boolean page) {
        String sql = "<script>SELECT /*+ SET_VAR(group_concat_max_len=4294967295) */ " + select
                + " FROM (" + projection() + ") q WHERE 1=1"
                + " <if test=\"ew != null and !ew.emptyOfNormal\"> AND (${ew.sqlSegment}) </if>";
        if (page) {
            String doc = "TRIM(COALESCE(q.doc_control_no, ''))";
            String digits = "COALESCE(NULLIF(TRIM(LEADING '0' FROM " + doc + "), ''), '0')";
            String ownerRule = "SELECT ar.create_time FROM dcc_project_access_rule ar"
                    + " WHERE ar.tenant_id=#{tenantId} AND ar.deleted=0 AND ar.dcc_project_code_id=q.id"
                    + " AND ar.subject_type='USER' AND ar.subject_id=#{userId} AND ar.access_level='OWNER'"
                    + " AND ar.active=1 AND (ar.valid_from IS NULL OR ar.valid_from &lt;= NOW())"
                    + " AND (ar.expire_time IS NULL OR ar.expire_time > NOW())"
                    + " ORDER BY ar.create_time DESC,ar.id DESC LIMIT 1";
            sql += " ORDER BY CASE WHEN EXISTS(" + ownerRule + ") THEN 0 ELSE 1 END ASC,"
                    + "(" + ownerRule + ") DESC,"
                    + "<choose><when test=\"req.fileCountSort != null and req.fileCountSort.toLowerCase() == 'asc'\">q.associated_file_count ASC,</when>"
                    + "<when test=\"req.fileCountSort != null and req.fileCountSort.toLowerCase() == 'desc'\">q.associated_file_count DESC,</when></choose>"
                    + "<choose><when test=\"req.routeStatusSort != null and req.routeStatusSort.toLowerCase() == 'asc'\">CASE WHEN q.route_configured THEN 0 ELSE 1 END ASC,</when>"
                    + "<when test=\"req.routeStatusSort != null and req.routeStatusSort.toLowerCase() == 'desc'\">CASE WHEN q.route_configured THEN 1 ELSE 0 END ASC,</when></choose>"
                    + "<choose><when test=\"req.qaRegulationStatusSort != null and req.qaRegulationStatusSort.toLowerCase() == 'asc'\">CASE WHEN q.qa_configured THEN 0 ELSE 1 END ASC,</when>"
                    + "<when test=\"req.qaRegulationStatusSort != null and req.qaRegulationStatusSort.toLowerCase() == 'desc'\">CASE WHEN q.qa_configured THEN 1 ELSE 0 END ASC,</when></choose>"
                    + "CASE WHEN " + doc + " REGEXP '^[0-9]+$' THEN 0 ELSE 1 END ASC,"
                    + "CASE WHEN " + doc + " REGEXP '^[0-9]+$' THEN LENGTH(" + digits + ") ELSE NULL END ASC,"
                    + "CASE WHEN " + doc + " REGEXP '^[0-9]+$' THEN CAST(" + digits + " AS BINARY) ELSE NULL END ASC,"
                    + "CAST(" + doc + " AS BINARY) ASC,q.id ASC"
                    + " <if test=\"req.pageSize != -1\"> LIMIT #{req.pageSize} OFFSET #{offset} </if>";
        }
        return sql + "</script>";
    }

    private static String projection() {
        // Use the formal project binding, independently of the route's ERP product codes.
        String projectBinding = " FROM mes_pro_route_dcc_project_binding pb JOIN dcc_project_code pc"
                + " ON pc.id=pb.dcc_project_code_id AND pc.tenant_id=p.tenant_id AND pc.deleted=0 AND pc.status='ENABLE'"
                + " WHERE pb.route_id=r.id AND pb.tenant_id=p.tenant_id AND pb.deleted=0"
                + " AND pc.project_name=TRIM(p.project_name)";
        String routes = " FROM mes_pro_route r WHERE r.tenant_id=p.tenant_id AND r.deleted=0"
                + " AND EXISTS(SELECT 1" + projectBinding + ")";
        String routeCount = "(SELECT COUNT(*)" + routes + ")";
        String routeVersions = "(SELECT GROUP_CONCAT(DISTINCT TRIM(rv.version_no) ORDER BY r.id SEPARATOR '、')"
                + " FROM mes_pro_route r JOIN mes_pro_route_version rv ON rv.route_id=r.id"
                + " AND rv.tenant_id=p.tenant_id AND rv.deleted=0 AND rv.active=1 AND rv.lifecycle_status='ACTIVE'"
                + " WHERE r.tenant_id=p.tenant_id AND r.deleted=0 AND NULLIF(TRIM(rv.version_no),'') IS NOT NULL"
                + " AND EXISTS(SELECT 1" + projectBinding + "))";
        String definitions = " FROM mes_pro_batch_record_definition d WHERE d.tenant_id=p.tenant_id AND d.deleted=0 AND d.batch_record_name=TRIM(p.project_name)";
        String definitionCount = "(SELECT COUNT(*)" + definitions + ")";
        String mainExists = "EXISTS(SELECT 1" + definitions + " AND EXISTS(SELECT 1 FROM mes_pro_batch_record_report br WHERE br.batch_record_definition_id=d.id AND br.tenant_id=p.tenant_id AND br.deleted=0 AND (br.form_slot_type='MAIN' OR br.form_slot_type IS NULL)))";
        String mainState = "CASE WHEN " + definitionCount + ">1 THEN '重复' WHEN " + mainExists + " THEN '已配置' ELSE '未配置' END";
        String mainVersions = "(SELECT GROUP_CONCAT(DISTINCT TRIM(CONCAT(CASE WHEN NULLIF(TRIM(d.route_key),'') IS NULL THEN '-' ELSE d.route_key END,'/',CASE WHEN NULLIF(TRIM(v.version_no),'') IS NULL THEN '-' ELSE v.version_no END)) ORDER BY d.id SEPARATOR '、') FROM mes_pro_batch_record_definition d LEFT JOIN mes_pro_batch_record_version v ON v.id=d.current_version_id AND v.tenant_id=p.tenant_id AND v.deleted=0 WHERE d.tenant_id=p.tenant_id AND d.deleted=0 AND d.batch_record_name=TRIM(p.project_name))";
        String qaId = "(SELECT qr.id FROM mes_qa_inspection_regulation qr WHERE qr.tenant_id=p.tenant_id AND qr.deleted=0 AND qr.owner_module='MES_QA' AND qr.dcc_project_code_id=p.id ORDER BY qr.id DESC LIMIT 1)";
        String publishedVersion = "(SELECT qv.version_no FROM mes_qa_inspection_regulation_version qv WHERE qv.regulation_id=" + qaId + " AND qv.tenant_id=p.tenant_id AND qv.deleted=0 AND qv.lifecycle_status='PUBLISHED' ORDER BY qv.published_at DESC,qv.id DESC LIMIT 1)";
        String publishedExists = "EXISTS(SELECT 1 FROM mes_qa_inspection_regulation_version qv WHERE qv.regulation_id=" + qaId + " AND qv.tenant_id=p.tenant_id AND qv.deleted=0 AND qv.lifecycle_status='PUBLISHED')";
        // Aggregate effective associations once per tenant, rather than rescan every file for each project.
        String fileCounts = " LEFT JOIN (SELECT linked.project_id,COUNT(*) AS file_count FROM ("
                + "SELECT COALESCE(cf.dcc_project_code_id,(SELECT rr.matched_project_code_id FROM dcc_controlled_file_recognition_record rr WHERE rr.controlled_file_id=cf.id AND rr.tenant_id=#{tenantId} AND rr.deleted=0 AND rr.status='SUCCESS' AND rr.matched_project_code_id IS NOT NULL ORDER BY rr.id DESC LIMIT 1)) AS project_id FROM dcc_controlled_file cf WHERE cf.tenant_id=#{tenantId} AND cf.deleted=0"
                + " UNION ALL SELECT bp.project_code_id AS project_id FROM dcc_registration_certificate_file rf LEFT JOIN dcc_registration_certificate_version rv ON rf.owner_type='VERSION' AND rv.id=rf.owner_id AND rv.tenant_id=rf.tenant_id AND rv.deleted=0 LEFT JOIN dcc_registration_certificate_change rc ON rf.owner_type='CHANGE' AND rc.id=rf.owner_id AND rc.tenant_id=rf.tenant_id AND rc.deleted=0 JOIN dcc_registration_certificate_product bp ON bp.tenant_id=rf.tenant_id AND bp.certificate_id=COALESCE(rv.certificate_id,rc.certificate_id) AND bp.state='BOUND' WHERE rf.tenant_id=#{tenantId} AND rf.deleted=0 AND rf.status='BOUND'"
                + ") linked WHERE linked.project_id IS NOT NULL GROUP BY linked.project_id) fc ON fc.project_id=p.id";
        String fileCount = "COALESCE(fc.file_count,0)";
        // The legacy stored count must not collide with the live association count below.
        return "SELECT p.id,p.library_scope,p.product_master_id,p.doc_control_no,p.project_name,p.project_code,"
                + "p.category,p.commissioned_production,p.project_leader,p.project_leader_user_id,p.default_attributes_json,"
                + "p.project_engineer,p.storage_location,p.priority,p.status,p.last_import_batch_id,"
                + "p.batch_record_total_recognition_json,p.tenant_id,p.create_time,p.update_time,p.creator,p.updater,p.deleted,"
                + fileCount + " AS associated_file_count,"
                + "(" + routeCount + ">0) AS route_configured,(" + definitionCount + ">1 OR " + mainExists + ") AS main_batch_configured,"
                + "(" + qaId + " IS NOT NULL) AS qa_configured,"
                + "CASE WHEN EXISTS(SELECT 1 FROM mdm_product mp WHERE mp.id=p.product_master_id AND mp.tenant_id=p.tenant_id AND mp.deleted=0 AND mp.status='ENABLE' AND mp.dcc_product_code IS NOT NULL) THEN 1 ELSE 0 END AS valid_dcc_product,"
                + "CONCAT(CASE " + routeCount + " WHEN 0 THEN '未配置' WHEN 1 THEN '已配置' ELSE '重复' END,' ',COALESCE(" + routeVersions + ",'')) AS route_display,"
                + "CONCAT(" + mainState + ",' ',COALESCE(" + mainVersions + ",'')) AS main_batch_display,"
                + "CONCAT(CASE WHEN " + publishedExists + " THEN '已发布' WHEN " + qaId + " IS NOT NULL THEN '草稿' ELSE '未配置' END,' ',COALESCE(TRIM(" + publishedVersion + "),'')) AS qa_display"
                + " FROM dcc_project_code p" + fileCounts + " WHERE p.deleted=0 AND p.library_scope='PROJECT' AND p.tenant_id=#{tenantId}";
    }
}
