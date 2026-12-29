package cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.mybatis.core.util.ListFilterQueryUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificatePageQuery;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateQueryRecord;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificateCatalogPage.Match;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.SelectProvider;

import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateClassification;
import java.util.List;

@Mapper
public interface DccRegistrationCertificateQueryMapper {

    @SelectProvider(type = SqlProvider.class, method = "selectCatalogMatches")
    List<Match> selectCatalogMatches(@Param("tenantId") Long tenantId, @Param("companyIds") List<Long> companyIds,
                                     @Param("query") DccRegistrationCertificatePageQuery query);

    @SelectProvider(type = SqlProvider.class, method = "countPage")
    long countPage(@Param("tenantId") Long tenantId,
                   @Param("companyIds") List<Long> companyIds,
                   @Param("query") DccRegistrationCertificatePageQuery query);

    @SelectProvider(type = SqlProvider.class, method = "selectPage")
    List<DccRegistrationCertificateQueryRecord> selectPage(
            @Param("tenantId") Long tenantId,
            @Param("companyIds") List<Long> companyIds,
            @Param("query") DccRegistrationCertificatePageQuery query,
            @Param("limit") int limit,
            @Param("offset") int offset);

    @SelectProvider(type = SqlProvider.class, method = "selectDetail")
    DccRegistrationCertificateQueryRecord selectDetail(
            @Param("tenantId") Long tenantId,
            @Param("companyIds") List<Long> companyIds,
            @Param("certificateId") Long certificateId,
            @Param("versionId") Long versionId);

    @SelectProvider(type = SqlProvider.class, method = "countOldIndex")
    long countOldIndex(@Param("tenantId") Long tenantId,
                       @Param("companyIds") List<Long> companyIds,
                       @Param("query") DccRegistrationCertificatePageQuery query);

    @SelectProvider(type = SqlProvider.class, method = "selectOldIndexPage")
    List<DccRegistrationCertificateQueryRecord> selectOldIndexPage(
            @Param("tenantId") Long tenantId,
            @Param("companyIds") List<Long> companyIds,
            @Param("query") DccRegistrationCertificatePageQuery query,
            @Param("limit") int limit,
            @Param("offset") int offset);

    @SelectProvider(type = SqlProvider.class, method = "selectClassifications")
    List<java.util.Map<String, String>> selectClassifications(@Param("tenantId") Long tenantId,
        @Param("query") DccRegistrationCertificatePageQuery query);

    final class SqlProvider {
        // Use the same type-qualified aliases for filtering, sorting and display without rewriting old snapshots.
        private static final String FILING = DccRegistrationCertificateClassification.FILING_SQL;
        private static final String CLASSIFICATION = classificationExpression();

        private static String classificationExpression() {
            String raw = fact("classification");
            String key = "REPLACE(REPLACE(REPLACE(REPLACE(UPPER(" + raw
                    + "), ' ', ''), 'Ⅲ', 'III'), 'Ⅱ', 'II'), 'Ⅰ', 'I')";
            StringBuilder sql = new StringBuilder("CASE CONCAT(" + fact("certificateType") + ", '|', " + key + ")");
            DccRegistrationCertificateClassification.LABELS.forEach((alias, label) ->
                    sql.append(" WHEN '").append(alias).append("' THEN '").append(label).append("'"));
            return sql.append(" ELSE TRIM(").append(raw).append(") END").toString();
        }

        public static String selectClassifications() {
            return script("SELECT DISTINCT JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) AS certificateType, " + CLASSIFICATION + " AS classification " + from(), currentWhere(), "");
        }


        private SqlProvider() {
        }

        // A project can corroborate a detail already selected in this version, never add one.
        // Historical BOUND rows survive project edits. An explicit selection (including []) still limits them.
        private static final String SNAPSHOT_PROJECTS = "COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), "
                + "JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId'))";
        public static final String CATALOG_MATCH = """
                ((JSON_EXTRACT(s.facts_json, '$.catalogDetailIds') IS NULL
                    OR JSON_CONTAINS(JSON_EXTRACT(s.facts_json, '$.catalogDetailIds'), TRIM(CAST(product.id AS CHAR(20))))=1
                    OR JSON_CONTAINS(JSON_EXTRACT(s.facts_json, '$.catalogDetailIds'), JSON_QUOTE(TRIM(CAST(product.id AS CHAR(20)))))=1)
                 AND (EXISTS (SELECT 1 FROM dcc_registration_certificate_product b
                               WHERE b.tenant_id=c.tenant_id AND b.certificate_id=c.id
                                 AND b.product_catalog_id=product.id AND b.state='BOUND')
                   OR (JSON_EXTRACT(s.facts_json, '$.catalogDetailIds') IS NOT NULL AND EXISTS (
                       SELECT 1 FROM (
                           SELECT tenant_id, project_code_id, product_catalog_id
                             FROM dcc_data_relation
                            WHERE deleted=0 AND relation_status='CONFIRMED'
                           UNION ALL
                           SELECT r.tenant_id, r.project_code_id, r.product_catalog_id
                             FROM dcc_project_product_relation r
                             JOIN dcc_project_product_create_request q ON q.id=r.request_id AND q.tenant_id=r.tenant_id
                              AND q.deleted=0 AND q.status='COMPLETED' AND q.generated_project_code_id=r.project_code_id
                              AND q.generated_product_catalog_id=r.product_catalog_id AND q.relation_id=r.id
                            WHERE r.deleted=0 AND r.relation_status='ACTIVE'
                       ) rel
                       JOIN dcc_project_code pj ON pj.tenant_id=rel.tenant_id AND pj.id=rel.project_code_id AND pj.deleted=0
                       WHERE rel.tenant_id=c.tenant_id AND rel.product_catalog_id=product.id
                         AND (JSON_CONTAINS(%1$s, TRIM(CAST(pj.id AS CHAR(20))))=1
                           OR JSON_CONTAINS(%1$s, JSON_QUOTE(TRIM(CAST(pj.id AS CHAR(20)))))=1
                           OR (%1$s IS NULL AND pj.id=c.project_code_id))
                   ))))
                """.formatted(SNAPSHOT_PROJECTS);

        public static String selectCatalogMatches() {
            String projection = """
                    SELECT c.id AS certificate_id, v.id AS version_id, product.id AS product_catalog_id,
                           product.directory_node_id, product.product_code AS catalog_product_code
                    """ + from() + """
                     LEFT JOIN dcc_registration_folder_code product ON product.tenant_id=c.tenant_id AND
                    """ + CATALOG_MATCH;
            String codes = """
                    <if test="query.combinedFilters != null and query.combinedFilters.catalogProductCode != null">
                      AND (<foreach collection="query.combinedFilters.catalogProductCode" item="code" separator=" OR ">
                        product.product_code LIKE CONCAT('%',#{code},'%')
                      </foreach>)
                    </if>
                    """;
            return pageScript(projection, currentWhere() + filters(true) + codes, currentOrderBy(true));
        }

        public static String countPage() {
            return pageScript("SELECT COUNT(*) " + from(), currentWhere() + filters(), "");
        }

        public static String selectPage() {
            return pageScript(select(), currentWhere() + filters(),
                    currentOrderBy()
                            + " LIMIT #{limit} OFFSET #{offset}");
        }

        public static String selectDetail() {
            String latestSnapshotId = latestSnapshotId();
            return script(select(), commonWhere()
                            + " AND c.id = #{certificateId}"
                            + " <choose>"
                            + " <when test=\"versionId != null\">"
                            + " AND v.id = #{versionId}"
                            + " AND ("
                            + " (v.id = c.current_version_id AND s.id = c.current_snapshot_id)"
                            + " OR (v.id != c.current_version_id AND s.id = " + latestSnapshotId + ")"
                            + " OR (c.current_version_id IS NULL AND s.id = " + latestSnapshotId + ")"
                            + " )"
                            + " </when>"
                            + " <otherwise>"
                            + " AND ("
                            + " (v.id = c.current_version_id AND s.id = c.current_snapshot_id)"
                            + " OR (v.id = c.pending_version_id AND s.id = " + latestSnapshotId + ")"
                            + " OR (c.current_version_id IS NULL AND c.pending_version_id IS NULL"
                            + " AND s.id = " + latestSnapshotId + ")"
                            + " )"
                            + " </otherwise>"
                            + " </choose>",
                    " ORDER BY CASE v.status"
                            + " WHEN 'PENDING_EFFECTIVE' THEN 2"
                            + " WHEN 'CURRENT' THEN 1"
                            + " WHEN 'OLD' THEN 3"
                            + " ELSE 4 END, v.version_no DESC LIMIT 1");
        }

        public static String countOldIndex() {
            return pageScript("SELECT COUNT(*) " + from(),
                    commonWhere() + " AND v.status = 'OLD' AND s.id = " + latestSnapshotId() + oldIndexFilters(), "");
        }

        public static String selectOldIndexPage() {
            return pageScript(select(), commonWhere() + " AND v.status = 'OLD' AND s.id = " + latestSnapshotId() + oldIndexFilters(),
                    oldIndexOrderBy()
                            + " LIMIT #{limit} OFFSET #{offset}");
        }

        private static final String SORT_ORDER_ASC = "asc";
        private static final String SORT_ORDER_DESC = "desc";
        private static final String SORT_FIELD_CERTIFICATE_NO = "certificateNo";
        private static final String SORT_FIELD_OWNER_COMPANY_NAME = "ownerCompanyName";
        private static final String SORT_FIELD_PRODUCT_NAME = "productName";
        private static final String SORT_FIELD_CLASSIFICATION = "classification";
        private static final String SORT_FIELD_PROJECT_CODE = "projectCode";
        private static final String SORT_FIELD_VERSION_NO = "versionNo";
        private static final String SORT_FIELD_STATUS = "status";
        private static final String SORT_FIELD_HAS_PROJECT_CODE = "hasProjectCode";
        private static final String SORT_FIELD_HAS_REGISTRATION_FILE = "hasRegistrationFile";
        private static final String SORT_FIELD_APPROVAL_DATE = "approvalDate";
        private static final String SORT_FIELD_EFFECTIVE_DATE = "effectiveDate";
        private static final String SORT_FIELD_EXPIRY_DATE = "expiryDate";
        private static final String SORT_FIELD_REMINDER = "reminder";
        private static final String SORT_FIELD_REMARK = "remark";
        private static final String NO_EMPTY_RANK = "CASE WHEN 1 = 1 THEN 0 ELSE 0 END";
        private static final String OWNER_COMPANY_NAME_SORT_EXPRESSION =
                "(SELECT MIN(e.name) FROM mdm_enterprise e"
                        + " WHERE e.tenant_id = c.tenant_id"
                        + " AND e.id = c.owner_company_id"
                        + " AND e.deleted = 0"
                        + " AND e.type = 'OWNED_COMPANY')";
        private static final String PROJECT_CODE_EXISTS_SORT_EXPRESSION =
                "CASE WHEN (" + "CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END" + ") IS NULL THEN 0 ELSE 1 END";
        private static final String REGISTRATION_FILE_EXISTS_SORT_EXPRESSION =
                "CASE WHEN EXISTS ("
                        + "SELECT 1 FROM dcc_registration_certificate_file f"
                        + " WHERE f.tenant_id = c.tenant_id"
                        + " AND f.owner_type = 'VERSION'"
                        + " AND f.owner_id = v.id"
                        + " AND f.file_kind = 'REGISTRATION_CERTIFICATE'"
                        + " AND f.status = 'BOUND'"
                        + " AND f.deleted = 0"
                        + ") THEN 1 ELSE 0 END";
        private static final String REMINDER_CLEARED_EXISTS_EXPRESSION =
                "EXISTS (SELECT 1 FROM dcc_registration_certificate_supporting_document sd"
                        + " WHERE sd.tenant_id = c.tenant_id"
                        + " AND sd.certificate_id = c.id"
                        + " AND sd.version_id = v.id"
                        + " AND JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'DOMESTIC'"
                        + " AND sd.document_type IN ('RENEWAL_ACCEPTANCE_RECEIPT', 'RENEWAL_SUPPLEMENT_NOTICE')"
                        + " AND sd.status = 'EFFECTIVE'"
                        + " AND sd.deleted = 0)";
        private static final String REMINDER_STATE_EXPRESSION = reminderStateExpression();
        private static final String REMINDER_PRIORITY_SORT_EXPRESSION = reminderPrioritySortExpression();

        private static String currentOrderBy() {
            return currentOrderBy(false);
        }

        private static String currentOrderBy(boolean catalog) {
            String stable = ", CASE WHEN v.create_time IS NULL THEN 1 ELSE 0 END ASC, v.create_time DESC, v.id DESC"
                    + (catalog ? ", product.id ASC" : "");

            // Rank the full result before every user sort and LIMIT, using the same date as the reminder.
            String expired = "CASE WHEN " + fact("certificateType") + " IN ('DOMESTIC', 'CE') AND "
                    + dateFact("expiryDate") + " &lt; #{query.businessDate} THEN 1 ELSE 0 END ASC";
            StringBuilder result = new StringBuilder("<choose>");
            var orderFields = currentExpressions();
            if (catalog) orderFields.put("catalogProductCode", "product.product_code");
            orderFields.forEach((key, expression) -> {
                // 筛选使用提醒代码，排序沿用业务紧急程度。FDA 等不适用记录仍排在组末。
                String sortValue = SORT_FIELD_REMINDER.equals(key) ? REMINDER_PRIORITY_SORT_EXPRESSION : expression;
                for (String direction : List.of("asc", "desc")) {
                    result.append("<when test=\"query.sortField == '").append(key)
                        .append("' and query.sortOrder == '").append(direction).append("'\"> ORDER BY ")
                        .append(expired).append(", ").append(textBlankLast(expression)).append(" ASC, ")
                        .append(sortValue).append(" ").append(direction)
                        .append("productName".equals(key) ? ", c.id ASC, v.id ASC" + (catalog ? ", product.id ASC" : "") : stable)
                        .append("</when>");
                }
            });
            result.append(factsSorts(stable).replace(" ORDER BY ", " ORDER BY " + expired + ", "));
            return result.append("<otherwise> ORDER BY ").append(expired).append(stable).append("</otherwise></choose>").toString();
        }

        public static java.util.Map<String, String> currentExpressions() {
            java.util.Map<String, String> fields = new java.util.LinkedHashMap<>();
            for (String key : List.of("certificateType", "classification", "productNameEn", "notifiedBodyCode", "submissionType", "kpNumber", "productCode", "listingNumber", "listingDate", "customerHeld", "customerName", "factoryRegistrationStatus", "firstObtainedDate", "approvalDate", "effectiveDate", "expiryDate")) {
                fields.put(key, key.endsWith("Date") ? dateFact(key) : "NULLIF(" + fact(key) + ", '')");
            }
            fields.put("classification", CLASSIFICATION);
            fields.put("productName", "COALESCE(" + englishName() + ", TRIM(s.product_name))");
            fields.put("ownerCompanyId", "c.owner_company_id");
            fields.put("ownerCompanyName", OWNER_COMPANY_NAME_SORT_EXPRESSION);
            fields.put("status", "v.status");
            fields.put("versionNo", "v.version_no");
            fields.put("hasProjectCode", PROJECT_CODE_EXISTS_SORT_EXPRESSION);
            fields.put("hasRegistrationFile", REGISTRATION_FILE_EXISTS_SORT_EXPRESSION);
            fields.put("entrustedProduction", "CASE WHEN NOT " + FILING + " THEN s.entrusted_production END");
            fields.put("productionMode", "CASE WHEN " + FILING
                    + " AND s.entrusted_production IS NOT NULL AND s.self_production IS NOT NULL"
                    + " THEN CONCAT(CASE WHEN s.entrusted_production THEN 1 ELSE 0 END, CASE WHEN s.self_production THEN 1 ELSE 0 END) END");
            fields.put("approvalDate", "CASE WHEN " + fields.get("certificateType")
                    + " IN ('DOMESTIC','FDA') THEN " + dateFact("approvalDate") + " END");
            fields.put("projectCode", "CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END");
            fields.put("certificateNo", "CASE WHEN " + fields.get("certificateType") + " = 'DOMESTIC' THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateNo')), 'null') END");
            fields.put("ceCertificateNo", "CASE WHEN " + fields.get("certificateType") + " = 'CE' THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].certificateNo')), 'null') END");
            fields.put("reminder", REMINDER_STATE_EXPRESSION);
            // CE 首次批准日期与国内首次获证日期共用快照字段，类型限制各自独立。
            fields.put("firstApprovalDate", fields.get("firstObtainedDate"));
            // Type-specific values never sort or filter stale fields from other certificate types.
            for (String key : List.copyOf(fields.keySet())) {
                String types = switch (key) {
                    case "certificateNo", "firstObtainedDate" -> "'DOMESTIC'";
                    case "ceCertificateNo", "notifiedBodyCode", "firstApprovalDate" -> "'CE'";
                    case "submissionType", "kpNumber", "productCode", "listingNumber", "listingDate", "customerHeld", "customerName", "factoryRegistrationStatus" -> "'FDA'";
                    case "productNameEn" -> "'CE','FDA'";
                    case "entrustedProduction", "effectiveDate", "expiryDate", "reminder" -> "'DOMESTIC','CE'";
                    default -> null;
                };
                if (types != null) fields.put(key, "CASE WHEN " + fields.get("certificateType") + " IN (" + types + ") THEN " + fields.get(key) + " END");
            }
            fields.put("displayNumber", "CASE " + fact("certificateType")
                    + " WHEN 'DOMESTIC' THEN " + fields.get("certificateNo")
                    + " WHEN 'CE' THEN " + fields.get("ceCertificateNo")
                    + " WHEN 'FDA' THEN CASE WHEN " + fact("submissionType") + "='EXEMPT' THEN '豁免' ELSE "
                    + fields.get("kpNumber") + " END END");
            return fields;
        }

        private static String englishName() {
            return "CASE WHEN " + fact("certificateType") + " IN ('CE','FDA') THEN NULLIF(TRIM("
                    + fact("productNameEn") + "), '') END";
        }

        private static String combinedFilters() {
            StringBuilder sql = new StringBuilder();
            currentExpressions().forEach((key, expression) -> {
                String values = "query.combinedFilters." + key;
                sql.append("<if test=\"query.combinedFilters != null and ").append(values).append(" != null and !").append(values).append(".isEmpty()\"> AND (");
                if ("classification".equals(key)) {
                    sql.append("<foreach collection=\"").append(values).append("\" item=\"value\" separator=\" OR \"> CONCAT(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')), '|', ")
                        .append(expression).append(") = #{value}</foreach>");
                } else if ("productName".equals(key)) {
                    sql.append("<foreach collection=\"").append(values).append("\" item=\"value\" separator=\" OR \">")
                        .append("s.product_name LIKE CONCAT('%', #{value}, '%') OR ").append(englishName())
                        .append(" LIKE CONCAT('%', #{value}, '%')</foreach>");
                } else if ("ceCertificateNo".equals(key)) {
                    sql.append("JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'CE' AND EXISTS (WITH RECURSIVE ce (idx) AS (SELECT 0 WHERE JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) &gt; 0 UNION ALL SELECT idx + 1 FROM ce WHERE idx + 1 &lt; JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates'))) SELECT 1 FROM ce WHERE <foreach collection=\"")
                        .append(values).append("\" item=\"value\" separator=\" OR \">NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CONCAT('$.ceCertificates[', ce.idx, '].certificateNo'))), 'null') LIKE CONCAT('%', #{value}, '%')</foreach>)");
                } else {
                    boolean exact = List.of("certificateType", "ownerCompanyId", "classification", "status", "submissionType", "entrustedProduction", "productionMode", "customerHeld", "factoryRegistrationStatus", "reminder").contains(key);
                    String target = expression;
                    if ("reminder".equals(key)) target = "CASE WHEN " + expression + " IN ('NONE','CLEARED') THEN 'NORMAL' ELSE " + expression + " END";
                    if ("entrustedProduction".equals(key)) target = "CASE WHEN " + expression + " = 1 THEN 'true' WHEN " + expression + " = 0 THEN 'false' END";
                    sql.append("<foreach collection=\"").append(values).append("\" item=\"value\" separator=\" OR \">")
                        .append(target).append(exact ? " = #{value}" : " LIKE CONCAT('%', #{value}, '%')").append("</foreach>");
                }
                sql.append(")</if>");
                if (key.endsWith("Date")) {
                    for (String bound : List.of("Start", "End")) {
                        String parameter = "query.combinedFilters." + key + bound;
                        sql.append("<if test=\"query.combinedFilters != null and ").append(parameter).append(" != null\"> AND ")
                            .append(expression).append("Start".equals(bound) ? " &gt;= " : " &lt;= ").append("CAST(#{").append(parameter).append("[0]} AS DATE)</if>");
                    }
                }
            });
            return sql.toString();
        }

        private static String oldIndexOrderBy() {
            String stableOrder = ", " + dateFact("expiryDate") + " DESC, c.id ASC, v.version_no DESC";
            return "<choose>" + factsSorts(stableOrder)
                    + sortWhen(SORT_FIELD_CERTIFICATE_NO, SORT_ORDER_ASC, "NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'CE' AND JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) > 0 THEN CONCAT('$.ceCertificates[', JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) - 1, '].certificateNo') WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'FDA' THEN '$.kpNumber' ELSE '$.certificateNo' END)), 'null')",
                    textBlankLast("NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'CE' AND JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) > 0 THEN CONCAT('$.ceCertificates[', JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) - 1, '].certificateNo') WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'FDA' THEN '$.kpNumber' ELSE '$.certificateNo' END)), 'null')"), stableOrder)
                    + sortWhen(SORT_FIELD_CERTIFICATE_NO, SORT_ORDER_DESC, "NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'CE' AND JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) > 0 THEN CONCAT('$.ceCertificates[', JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) - 1, '].certificateNo') WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'FDA' THEN '$.kpNumber' ELSE '$.certificateNo' END)), 'null')",
                    textBlankLast("NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'CE' AND JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) > 0 THEN CONCAT('$.ceCertificates[', JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) - 1, '].certificateNo') WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'FDA' THEN '$.kpNumber' ELSE '$.certificateNo' END)), 'null')"), stableOrder)
                    + sortWhen(SORT_FIELD_OWNER_COMPANY_NAME, SORT_ORDER_ASC, OWNER_COMPANY_NAME_SORT_EXPRESSION,
                    textBlankLast(OWNER_COMPANY_NAME_SORT_EXPRESSION), stableOrder)
                    + sortWhen(SORT_FIELD_OWNER_COMPANY_NAME, SORT_ORDER_DESC, OWNER_COMPANY_NAME_SORT_EXPRESSION,
                    textBlankLast(OWNER_COMPANY_NAME_SORT_EXPRESSION), stableOrder)
                    + sortWhen(SORT_FIELD_PRODUCT_NAME, SORT_ORDER_ASC, "s.product_name",
                    textBlankLast("s.product_name"), stableOrder)
                    + sortWhen(SORT_FIELD_PRODUCT_NAME, SORT_ORDER_DESC, "s.product_name",
                    textBlankLast("s.product_name"), stableOrder)
                    + sortWhen(SORT_FIELD_CLASSIFICATION, SORT_ORDER_ASC, CLASSIFICATION,
                    textBlankLast(CLASSIFICATION), stableOrder)
                    + sortWhen(SORT_FIELD_CLASSIFICATION, SORT_ORDER_DESC, CLASSIFICATION,
                    textBlankLast(CLASSIFICATION), stableOrder)
                    + sortWhen(SORT_FIELD_VERSION_NO, SORT_ORDER_ASC, "v.version_no",
                    nullLast("v.version_no"), stableOrder)
                    + sortWhen(SORT_FIELD_VERSION_NO, SORT_ORDER_DESC, "v.version_no",
                    nullLast("v.version_no"), stableOrder)
                    + sortWhen(SORT_FIELD_STATUS, SORT_ORDER_ASC, "v.status",
                    textBlankLast("v.status"), stableOrder)
                    + sortWhen(SORT_FIELD_STATUS, SORT_ORDER_DESC, "v.status",
                    textBlankLast("v.status"), stableOrder)
                    + sortWhen(SORT_FIELD_EXPIRY_DATE, SORT_ORDER_ASC, dateFact("expiryDate"),
                    nullLast(dateFact("expiryDate")), stableOrder)
                    + sortWhen(SORT_FIELD_EXPIRY_DATE, SORT_ORDER_DESC, dateFact("expiryDate"),
                    nullLast(dateFact("expiryDate")), stableOrder)
                    + "<otherwise> ORDER BY " + dateFact("expiryDate") + " DESC, c.id ASC, v.version_no DESC</otherwise>"
                    + "</choose>";
        }

        private static String factsSorts(String stableOrder) {
            String result = "";
            for (String field : List.of("certificateType", "certificateStatus", "productNameEn", "productCode", "kpNumber", "submissionType", "approvalLetterStatus", "factoryRegistrationStatus", "listingDate", "certificateHolder", "registrationLink", "tradeName", "notifiedBodyCode", "regulationCode", "listingNumber", "customerHeld", "customerName", "ownProduct", "changeDescription", "firstObtainedDate", "approvalDate", "effectiveDate", "expiryDate", "remark")) {
                String expression = field.endsWith("Date") ? dateFact(field) : fact(field);
                result += sortWhen(field, SORT_ORDER_ASC, expression, textBlankLast(expression), stableOrder);
                result += sortWhen(field, SORT_ORDER_DESC, expression, textBlankLast(expression), stableOrder);
            }
            result += sortWhen("registrantName",SORT_ORDER_ASC,"s.registrant_name",textBlankLast("s.registrant_name"),stableOrder);
            result += sortWhen("registrantName",SORT_ORDER_DESC,"s.registrant_name",textBlankLast("s.registrant_name"),stableOrder);
            result += sortWhen("modelSpecification",SORT_ORDER_ASC,"s.model_specification",textBlankLast("s.model_specification"),stableOrder);
            result += sortWhen("modelSpecification",SORT_ORDER_DESC,"s.model_specification",textBlankLast("s.model_specification"),stableOrder);
            result += sortWhen("structureComposition",SORT_ORDER_ASC,"s.structure_composition",textBlankLast("s.structure_composition"),stableOrder);
            result += sortWhen("structureComposition",SORT_ORDER_DESC,"s.structure_composition",textBlankLast("s.structure_composition"),stableOrder);
            result += sortWhen("intendedUse",SORT_ORDER_ASC,"s.intended_use",textBlankLast("s.intended_use"),stableOrder);
            result += sortWhen("intendedUse",SORT_ORDER_DESC,"s.intended_use",textBlankLast("s.intended_use"),stableOrder);
            result += sortWhen("technicalRequirements",SORT_ORDER_ASC,"s.technical_requirements",textBlankLast("s.technical_requirements"),stableOrder);
            result += sortWhen("technicalRequirements",SORT_ORDER_DESC,"s.technical_requirements",textBlankLast("s.technical_requirements"),stableOrder);
            result += sortWhen("residenceAddress",SORT_ORDER_ASC,"s.residence_address",textBlankLast("s.residence_address"),stableOrder);
            result += sortWhen("residenceAddress",SORT_ORDER_DESC,"s.residence_address",textBlankLast("s.residence_address"),stableOrder);
            result += sortWhen("productionAddress",SORT_ORDER_ASC,"s.production_address",textBlankLast("s.production_address"),stableOrder);
            result += sortWhen("productionAddress",SORT_ORDER_DESC,"s.production_address",textBlankLast("s.production_address"),stableOrder);
            result += sortWhen("entrustedProduction",SORT_ORDER_ASC,"s.entrusted_production",textBlankLast("s.entrusted_production"),stableOrder);
            result += sortWhen("entrustedProduction",SORT_ORDER_DESC,"s.entrusted_production",textBlankLast("s.entrusted_production"),stableOrder);
            result += sortWhen("selfProduction",SORT_ORDER_ASC,"s.self_production",textBlankLast("s.self_production"),stableOrder);
            result += sortWhen("selfProduction",SORT_ORDER_DESC,"s.self_production",textBlankLast("s.self_production"),stableOrder);
            result += sortWhen("entrustedEnterpriseName",SORT_ORDER_ASC,"CAST(s.entrusted_enterprises_json AS CHAR)",textBlankLast("CAST(s.entrusted_enterprises_json AS CHAR)"),stableOrder);
            result += sortWhen("entrustedEnterpriseName",SORT_ORDER_DESC,"CAST(s.entrusted_enterprises_json AS CHAR)",textBlankLast("CAST(s.entrusted_enterprises_json AS CHAR)"),stableOrder);
            result += sortWhen("ceRevision",SORT_ORDER_ASC,"NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].revision')), 'null')",textBlankLast("NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].revision')), 'null')"),stableOrder);
            result += sortWhen("ceRevision",SORT_ORDER_DESC,"NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].revision')), 'null')",textBlankLast("NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].revision')), 'null')"),stableOrder);
            result += sortWhen("ceCertificateNo",SORT_ORDER_ASC,"NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].certificateNo')), 'null')",textBlankLast("NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].certificateNo')), 'null')"),stableOrder);
            result += sortWhen("ceCertificateNo",SORT_ORDER_DESC,"NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].certificateNo')), 'null')",textBlankLast("NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].certificateNo')), 'null')"),stableOrder);
            result += sortWhen("ceIssueDate",SORT_ORDER_ASC,"NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].issueDate')), 'null')",textBlankLast("NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].issueDate')), 'null')"),stableOrder);
            result += sortWhen("ceIssueDate",SORT_ORDER_DESC,"NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].issueDate')), 'null')",textBlankLast("NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ceCertificates[0].issueDate')), 'null')"),stableOrder);
            result += sortWhen("projectCode",SORT_ORDER_ASC,"CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END",textBlankLast("CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END"),stableOrder);
            result += sortWhen("projectCode",SORT_ORDER_DESC,"CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END",textBlankLast("CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END"),stableOrder);
            return result;
        }

        private static String sortWhen(
                String field, String order, String expression, String emptyRankExpression, String stableOrder) {
            String direction = SORT_ORDER_ASC.equals(order) ? "ASC" : "DESC";
            return "<when test=\"query != null and query.sortField == '" + field
                    + "' and query.sortOrder == '" + order + "'\">"
                    + " ORDER BY " + emptyRankExpression + " ASC, " + expression + " " + direction + stableOrder
                    + "</when>";
        }

        private static String textBlankLast(String expression) {
            return "CASE WHEN " + expression + " IS NULL OR TRIM(" + expression + ") = '' THEN 1 ELSE 0 END";
        }

        private static String nullLast(String expression) {
            return "CASE WHEN " + expression + " IS NULL THEN 1 ELSE 0 END";
        }

        private static String reminderStateExpression() {
            String domestic = "CASE WHEN " + FILING + " THEN NULL"
                    + " WHEN #{query.businessDate} > " + dateFact("expiryDate", false) + " THEN 'EXPIRED'"
                    + " WHEN " + reminderDateCrossed(1) + " THEN 'T_1'"
                    + " WHEN " + reminderDateCrossed(2) + " THEN 'T_2'"
                    + " WHEN " + reminderDateCrossed(8) + " AND " + REMINDER_CLEARED_EXISTS_EXPRESSION
                    + " THEN 'CLEARED'"
                    + " WHEN " + reminderDateCrossed(8) + " THEN 'T_8'"
                    + " WHEN " + reminderDateCrossed(30) + " THEN 'T_30'"
                    + " ELSE 'NONE' END";
            String ce = "CASE"
                    + " WHEN #{query.businessDate} > " + dateFact("expiryDate", false) + " THEN 'EXPIRED'"
                    + " WHEN " + reminderDateCrossed(3) + " THEN 'CE_T_3'"
                    + " WHEN " + reminderDateCrossed(12) + " THEN 'CE_T_12'"
                    + " WHEN " + reminderDateCrossed(18) + " THEN 'CE_T_18'"
                    + " ELSE 'NONE' END";
            return "CASE " + fact("certificateType") + " WHEN 'CE' THEN " + ce
                    + " WHEN 'DOMESTIC' THEN " + domestic + " ELSE 'NONE' END";
        }

        private static String reminderPrioritySortExpression() {
            return "CASE (" + REMINDER_STATE_EXPRESSION + ")"
                    + " WHEN 'EXPIRED' THEN 5 WHEN 'T_1' THEN 4 WHEN 'T_2' THEN 3 WHEN 'CE_T_3' THEN 3"
                    + " WHEN 'T_8' THEN 2 WHEN 'CE_T_12' THEN 2"
                    + " WHEN 'T_30' THEN 1 WHEN 'CE_T_18' THEN 1 ELSE 0 END";
        }

        private static String reminderDateCrossed(int months) {
            return "#{query.businessDate} >= TIMESTAMPADD(MONTH, -" + months + ", " + dateFact("expiryDate", false) + ")";
        }

        private static String script(String select, String where, String suffix) {
            return "<script>" + select + where + suffix + "</script>";
        }

        private static String pageScript(String select, String where, String suffix) {
            // Only CE array searches need more than MySQL's default 1000 recursive rows.
            String ceHint = "<if test=\"query != null and ((query.ceCertificateNo != null and query.ceCertificateNo != '') or (query.ceRevision != null and query.ceRevision != '') or query.ceIssueStart != null or query.ceIssueEnd != null or (query.combinedFilters != null and query.combinedFilters.ceCertificateNo != null))\">"
                    + " /*+ SET_VAR(cte_max_recursion_depth=4294967295) */ </if>";
            return script(select.replaceFirst("SELECT", "SELECT" + ceHint), where + "<if test=\"query.listFilterWrapper != null and !query.listFilterWrapper.emptyOfNormal\"> AND (${query.listFilterWrapper.sqlSegment}) </if>", suffix);
        }

        public static QueryWrapper<Object> listFilterWrapper(
                DccRegistrationCertificatePageQuery query, boolean oldIndex) {
            var fields = new java.util.LinkedHashMap<String, ListFilterQueryUtils.Field>();
            fields.put("certificateType", ListFilterQueryUtils.text("CASE " + fact("certificateType")
                    + " WHEN 'DOMESTIC' THEN '国内' WHEN 'CE' THEN 'CE' WHEN 'FDA' THEN 'FDA' ELSE '未识别证件类型' END"));
            fields.put("ownerCompanyName", ListFilterQueryUtils.text(OWNER_COMPANY_NAME_SORT_EXPRESSION));
            fields.put("productName", ListFilterQueryUtils.text(oldIndex ? "s.product_name" :
                    "CONCAT_WS(CHAR(10), " + englishName() + ", NULLIF(TRIM(s.product_name), ''))"));
            fields.put("modelSpecification", ListFilterQueryUtils.text("s.model_specification"));
            fields.put("registrantName", ListFilterQueryUtils.text("s.registrant_name"));
            fields.put("productionAddress", ListFilterQueryUtils.text("s.production_address"));
            fields.put("entrustedEnterpriseName", ListFilterQueryUtils.textCollection(
                    "JSON_UNQUOTE(JSON_EXTRACT(s.entrusted_enterprises_json, '$[*].enterpriseName'))",
                    "WITH RECURSIVE enterprises(idx) AS (SELECT 0 WHERE JSON_LENGTH(s.entrusted_enterprises_json) > 0 UNION ALL SELECT idx + 1 FROM enterprises WHERE idx + 1 < JSON_LENGTH(s.entrusted_enterprises_json)) SELECT 1 FROM enterprises WHERE 1=1",
                    "JSON_UNQUOTE(JSON_EXTRACT(s.entrusted_enterprises_json, CONCAT('$[', enterprises.idx, '].enterpriseName')))"));
            fields.put("versionNo", ListFilterQueryUtils.text("v.version_no"));
            String status = "CASE v.status WHEN 'DRAFT' THEN '草稿' WHEN 'PENDING_EFFECTIVE' THEN '待生效' WHEN 'CURRENT' THEN CASE WHEN " + fact("certificateStatus") + " = 'SUSPENDED' THEN '暂停' WHEN " + fact("certificateStatus") + " = 'REVOKED' THEN '撤销' WHEN (" + REMINDER_STATE_EXPRESSION + ") = 'EXPIRED' THEN '已过期' ELSE '当前版本' END WHEN 'OLD' THEN '旧证' WHEN 'VOIDED' THEN '已作废' ELSE '未识别状态' END";
            if (oldIndex) status = "CASE WHEN " + FILING + " THEN '已被替换' ELSE CONCAT('已被替换，原有效期至 ', COALESCE(" + fact("expiryDate") + ", '—')) END";
            fields.put("status", ListFilterQueryUtils.text(status));
            fields.put("certificateNo", ListFilterQueryUtils.text("NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'CE' AND JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) > 0 THEN CONCAT('$.ceCertificates[', JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) - 1, '].certificateNo') WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'FDA' THEN '$.kpNumber' ELSE '$.certificateNo' END)), 'null')"));
            fields.put("classification", ListFilterQueryUtils.text(CLASSIFICATION));
            fields.put("remark", ListFilterQueryUtils.text(fact("remark")));
            for (String key : java.util.List.of("firstObtainedDate", "approvalDate", "effectiveDate", "expiryDate"))
                fields.put(key, ListFilterQueryUtils.date(dateFact(key)));
            for (String prefix : java.util.List.of("firstObtained", "approval", "effective", "expiry")) {
                fields.put(prefix + "Start", ListFilterQueryUtils.date(dateFact(prefix + "Date")));
                fields.put(prefix + "End", ListFilterQueryUtils.date(dateFact(prefix + "Date")));
            }
            if (!oldIndex) {
                fields.put("projectCode", ListFilterQueryUtils.text("CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN " + fact("projectCode") + " ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END"));
                fields.put("hasProjectCode", ListFilterQueryUtils.text("CASE WHEN (" + PROJECT_CODE_EXISTS_SORT_EXPRESSION + ") = 1 THEN '已提供' ELSE '缺失' END"));
                fields.put("hasRegistrationFile", ListFilterQueryUtils.text("CASE WHEN (" + REGISTRATION_FILE_EXISTS_SORT_EXPRESSION + ") = 1 THEN '已提供' ELSE '缺失' END"));
                fields.put("reminder", ListFilterQueryUtils.text("CASE WHEN " + FILING + " THEN NULL ELSE CASE (" + REMINDER_STATE_EXPRESSION + ") WHEN 'EXPIRED' THEN '已过期' WHEN 'CE_T_18' THEN 'CE 到期前 18 个月' WHEN 'CE_T_12' THEN 'CE 到期前 12 个月' WHEN 'CE_T_3' THEN 'CE 到期前 3 个月' WHEN 'CLEARED' THEN '正常' WHEN 'T_30' THEN '到期前 30 个月' WHEN 'T_8' THEN '到期前 8 个月' WHEN 'T_2' THEN '到期前 2 个月' WHEN 'T_1' THEN '到期前 1 个月' ELSE '正常' END END"));
            }
            var request = new PageParam();
            request.setListFilters(query.getListFilters());
            var wrapper = ListFilterQueryUtils.wrapper(request, fields);
            wrapper.setParamAlias("query.listFilterWrapper");
            return wrapper;
        }

        private static String dateFact(String key) {
            return dateFact(key, true);
        }

        // The reminder expression already excludes filings before testing any thresholds.
        private static String dateFact(String key, boolean checkFiling) {
            String value = "JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$." + key + "'))";
            String skip = switch (key) {
                case "firstObtainedDate", "effectiveDate", "expiryDate" -> checkFiling ? FILING + " OR " : "";
                default -> "";
            };
            return "CAST(CASE WHEN " + skip + value + " IN ('null', '') THEN NULL ELSE " + value + " END AS DATE)";
        }

        private static String fact(String key) {
            String value = "NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$." + key + "')), 'null')";
            if (!"certificateStatus".equals(key)) return value;
            return "CASE WHEN " + FILING + " OR " + fact("certificateType") + " = 'FDA' OR " + value
                    + " IN ('REVOKED','SUSPENDED') THEN " + value
                    + " WHEN #{query.businessDate} > " + dateFact("expiryDate", false)
                    + " THEN 'EXPIRED' ELSE 'VALID' END";
        }

        private static String select() {
            // MySQL 8 can turn valid JSON ISO dates into NULL when CAST receives NULLIF; CASE preserves them.
            return """
                    SELECT c.id AS certificate_id,
                           c.row_version,
                           c.current_version_id,
                           c.pending_version_id,
                           v.id AS version_id,
                           s.id AS snapshot_id,
                           s.revision_no AS snapshot_revision,
                           CASE WHEN v.id=c.pending_version_id THEN COALESCE((
                             SELECT a.owner_company_id FROM dcc_registration_certificate_audit a
                              WHERE a.tenant_id=c.tenant_id AND a.certificate_id=c.id AND a.version_id=v.id
                                AND a.snapshot_id=s.id AND a.event_type='MODIFY_CERTIFICATE_ATTRIBUTES'
                                AND a.event_key LIKE 'DIRECT_CORRECTION:%' AND a.result='SUCCESS'
                              ORDER BY a.id DESC LIMIT 1), c.owner_company_id)
                             ELSE c.owner_company_id END AS owner_company_id,
                           c.product_master_id,
                           CASE WHEN v.id=c.pending_version_id AND JSON_LENGTH(JSON_EXTRACT(s.facts_json,'$.projectCodeIds'))>0
                             THEN CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.projectCodeIds[0]')),'null') AS DECIMAL(20,0))
                             ELSE c.project_code_id END AS project_code_id,
                           CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END AS project_code,
                           CASE
                             WHEN c.pending_version_id IS NOT NULL
                               OR EXISTS (
                                 SELECT 1
                                   FROM dcc_registration_certificate_access_request r
                                  WHERE r.tenant_id = c.tenant_id
                                    AND r.certificate_id = c.id
                                    AND r.request_type = 'UPLOAD_CERTIFICATE'
                                    AND JSON_UNQUOTE(JSON_EXTRACT(r.detail_json, '$.operation')) = 'RENEWAL_CERTIFICATE'
                                    AND r.status IN ('SUBMITTED', 'BPM_BOUND')
                                    AND r.deleted = 0
                               )
                             THEN TRUE ELSE FALSE
                           END AS has_pending_renewal,
                    """ + dateFact("firstObtainedDate") + """
                            AS first_obtained_date,
                           s.facts_json,
                           EXISTS (SELECT 1 FROM dcc_registration_certificate_audit hi
                                   WHERE hi.tenant_id=c.tenant_id AND hi.certificate_id=c.id
                                     AND hi.version_id=v.id AND hi.event_type='HISTORICAL_IMPORT'
                                     AND hi.result='SUCCESS') AS historical_import,
                           s.product_name,
                           NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'CE' AND JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) > 0 THEN CONCAT('$.ceCertificates[', JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) - 1, '].certificateNo') WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'FDA' THEN '$.kpNumber' ELSE '$.certificateNo' END)), 'null') AS certificate_no,
                           v.version_no,
                           v.status,
                    """ + dateFact("approvalDate") + """
                            AS approval_date,
                    """ + dateFact("effectiveDate") + """
                            AS effective_date,
                    """ + dateFact("expiryDate") + """
                            AS expiry_date,
                    """ + CLASSIFICATION + """
                            AS classification,
                           NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.remark')), 'null') AS remark,
                           CASE WHEN pending_change.certificate_id IS NULL THEN FALSE ELSE TRUE END AS has_pending_change,
                           s.registrant_name,
                           s.model_specification,
                           s.structure_composition,
                           s.intended_use,
                           s.technical_requirements,
                           s.residence_address,
                           s.production_address,
                           s.entrusted_production,
                           s.self_production,
                           s.entrusted_enterprises_json,
                           (SELECT f.id
                              FROM dcc_registration_certificate_file f
                             WHERE f.tenant_id = c.tenant_id
                               AND f.owner_type = 'VERSION'
                               AND f.owner_id = v.id
                               AND f.file_kind = 'REGISTRATION_CERTIFICATE'
                               AND f.status = 'BOUND'
                               AND f.deleted = 0
                             ORDER BY f.id ASC
                             LIMIT 1) AS registration_file_id,
                           (SELECT f.original_name
                              FROM dcc_registration_certificate_file f
                             WHERE f.tenant_id = c.tenant_id
                               AND f.owner_type = 'VERSION'
                               AND f.owner_id = v.id
                               AND f.file_kind = 'REGISTRATION_CERTIFICATE'
                               AND f.status = 'BOUND'
                               AND f.deleted = 0
                             ORDER BY f.id ASC
                             LIMIT 1) AS registration_file_name
                    """ + from();
        }

        private static String from() {
            return """
                      FROM dcc_registration_certificate c
                      JOIN dcc_registration_certificate_version v
                        ON v.tenant_id = c.tenant_id
                       AND v.certificate_id = c.id
                       AND v.deleted = 0
                       AND v.status != 'DRAFT'
                      JOIN dcc_registration_certificate_snapshot s
                        ON s.tenant_id = c.tenant_id
                       AND s.version_id = v.id
                       AND s.deleted = 0
                      LEFT JOIN dcc_project_code pc
                        ON pc.tenant_id = c.tenant_id
                       AND pc.id = c.project_code_id
                       AND pc.deleted = 0
                      LEFT JOIN (
                        SELECT tenant_id, certificate_id
                          FROM dcc_registration_certificate_change
                         WHERE status = 'PENDING_APPROVAL'
                           AND deleted = 0
                         GROUP BY tenant_id, certificate_id
                        UNION
                        SELECT tenant_id, certificate_id
                          FROM dcc_registration_certificate_access_request
                         WHERE status IN ('SUBMITTED', 'BPM_BOUND') AND deleted = 0
                           AND JSON_UNQUOTE(JSON_EXTRACT(detail_json, '$.operation')) IN ('MODIFY_CERTIFICATE_ATTRIBUTES', 'CHANGE_CERTIFICATE')
                      ) pending_change
                        ON pending_change.tenant_id = c.tenant_id
                       AND pending_change.certificate_id = c.id
                    """;
        }

        private static String commonWhere() {
            return """
                     WHERE c.tenant_id = #{tenantId}
                       AND c.deleted = 0
                    """;
        }

        private static String currentWhere() {
            return commonWhere()
                    + " <if test=\"query.exportVersionIds != null and !query.exportVersionIds.isEmpty()\"> AND v.id IN <foreach collection=\"query.exportVersionIds\" item=\"exportId\" open=\"(\" separator=\",\" close=\")\">#{exportId}</foreach></if>"
                    + " AND c.status IN ('ACTIVE', 'PENDING_FIRST_EFFECTIVE')"
                    + " AND (v.id = c.current_version_id OR v.id = c.pending_version_id)"
                    + " AND v.status IN ('CURRENT', 'PENDING_EFFECTIVE')"
                    + " AND ("
                    + " (v.id = c.current_version_id AND s.id = c.current_snapshot_id)"
                    + " OR (v.id = c.pending_version_id AND s.id = " + latestSnapshotId() + ")"
                    + " )";
        }

        private static String latestSnapshotId() {
            return "(SELECT s2.id FROM dcc_registration_certificate_snapshot s2"
                    + " WHERE s2.tenant_id = c.tenant_id"
                    + " AND s2.version_id = v.id"
                    + " AND s2.deleted = 0"
                    + " ORDER BY s2.revision_no DESC, s2.id DESC LIMIT 1)";
        }

        private static String factsFilters() {
            return """
                    <if test="query != null">
                      <if test="query.certificateType != null and query.certificateType != ''">
                        AND JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = #{query.certificateType}
                      </if>
                      <if test="query.fieldFilters != null">
                        <foreach collection="query.fieldFilters" index="field" item="value">
                          <choose>
                            <when test="field == 'structureComposition'">AND s.structure_composition LIKE CONCAT('%', #{value}, '%')</when>
                            <when test="field == 'intendedUse'">AND s.intended_use LIKE CONCAT('%', #{value}, '%')</when>
                            <when test="field == 'technicalRequirements'">AND s.technical_requirements LIKE CONCAT('%', #{value}, '%')</when>
                            <when test="field == 'residenceAddress'">AND s.residence_address LIKE CONCAT('%', #{value}, '%')</when>
                            <when test="field == 'entrustedProduction'">AND CASE WHEN s.entrusted_production THEN 'true' ELSE 'false' END = #{value}</when>
                            <when test="field == 'selfProduction'">AND CASE WHEN s.self_production THEN 'true' ELSE 'false' END = #{value}</when>
                            <when test="field == 'projectCode'">AND (CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END) LIKE CONCAT('%',#{value},'%')</when>
                            <when test="field == 'entrustedEnterpriseName'">AND JSON_UNQUOTE(JSON_EXTRACT(s.entrusted_enterprises_json, '$[*].enterpriseName')) LIKE CONCAT('%', #{value}, '%')</when>
                            <when test="field == 'certificateStatus'">AND (""" + fact("certificateStatus") + """
                                ) = #{value}</when>
                            <otherwise>AND JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CONCAT('$.', #{field}))) LIKE CONCAT('%', #{value}, '%')</otherwise>
                          </choose>
                        </foreach>
                      </if>
                      <if test="(query.ceCertificateNo != null and query.ceCertificateNo != '') or (query.ceRevision != null and query.ceRevision != '') or query.ceIssueStart != null or query.ceIssueEnd != null">
                        AND EXISTS (
                          WITH RECURSIVE ce (idx) AS (
                            SELECT 0 WHERE JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) &gt; 0
                            UNION ALL
                            SELECT idx + 1 FROM ce WHERE idx + 1 &lt; JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates'))
                          )
                          SELECT 1 FROM ce WHERE 1=1
                          <if test="query.ceRevision != null and query.ceRevision != ''">AND CASE WHEN JSON_TYPE(JSON_EXTRACT(s.facts_json, CONCAT('$.ceCertificates[', ce.idx, '].revision'))) = 'NULL' THEN NULL ELSE JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CONCAT('$.ceCertificates[', ce.idx, '].revision'))) END LIKE CONCAT('%', #{query.ceRevision}, '%')</if>
                          <if test="query.ceCertificateNo != null and query.ceCertificateNo != ''">AND CASE WHEN JSON_TYPE(JSON_EXTRACT(s.facts_json, CONCAT('$.ceCertificates[', ce.idx, '].certificateNo'))) = 'NULL' THEN NULL ELSE JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CONCAT('$.ceCertificates[', ce.idx, '].certificateNo'))) END LIKE CONCAT('%', #{query.ceCertificateNo}, '%')</if>
                          <if test="query.ceIssueStart != null">AND CAST(CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CONCAT('$.ceCertificates[', ce.idx, '].issueDate'))) = 'null' THEN NULL ELSE JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CONCAT('$.ceCertificates[', ce.idx, '].issueDate'))) END AS DATE) &gt;= #{query.ceIssueStart}</if>
                          <if test="query.ceIssueEnd != null">AND CAST(CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CONCAT('$.ceCertificates[', ce.idx, '].issueDate'))) = 'null' THEN NULL ELSE JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CONCAT('$.ceCertificates[', ce.idx, '].issueDate'))) END AS DATE) &lt;= #{query.ceIssueEnd}</if>)
                      </if>
                      <if test="query.listingStart != null">AND CAST(CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.listingDate')) = 'null' THEN NULL ELSE JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.listingDate')) END AS DATE) &gt;= #{query.listingStart}</if>
                      <if test="query.listingEnd != null">AND CAST(CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.listingDate')) = 'null' THEN NULL ELSE JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,'$.listingDate')) END AS DATE) &lt;= #{query.listingEnd}</if>
                    </if>
                    """;
        }

        private static String filters() {
            return filters(false);
        }

        private static String filters(boolean catalog) {
            var fields = currentExpressions();
            String keyword = "<if test=\"query.keyword != null and query.keyword != ''\"> AND ("
                    + "s.product_name LIKE CONCAT('%',#{query.keyword},'%')"
                    + " OR " + englishName() + " LIKE CONCAT('%',#{query.keyword},'%')"
                    + " OR " + fields.get("displayNumber") + " LIKE CONCAT('%',#{query.keyword},'%')"
                    + " OR (" + fact("certificateType") + "='CE' AND JSON_UNQUOTE(JSON_EXTRACT(s.facts_json,"
                    + " '$.ceCertificates[*].certificateNo')) LIKE CONCAT('%',#{query.keyword},'%'))"
                    + " OR " + fields.get("projectCode") + " LIKE CONCAT('%',#{query.keyword},'%')"
                    + (catalog ? " OR product.product_code LIKE CONCAT('%',#{query.keyword},'%')" : "")
                    + ")</if>";
            return keyword + combinedFilters() + factsFilters() + """
                    <if test="query != null">
                      <if test="query.ownerCompanyId != null">
                        AND c.owner_company_id = #{query.ownerCompanyId}
                      </if>
                      <if test="query.productMasterId != null">
                        AND EXISTS (SELECT 1 FROM dcc_project_code pp WHERE pp.tenant_id=c.tenant_id AND pp.deleted=0 AND pp.product_master_id=#{query.productMasterId} AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pp.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pp.id AS CHAR))=1))
                      </if>
                      <if test="query.projectCodeId != null">
                        AND EXISTS (SELECT 1 WHERE (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(#{query.projectCodeId} AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(#{query.projectCodeId} AS CHAR))=1))
                      </if>
                      <if test="query.status != null and query.status != ''">
                        AND v.status = #{query.status}
                      </if>
                      <if test="query.reminderState != null and query.reminderState == 'NORMAL'">
                        AND
                    """ + REMINDER_STATE_EXPRESSION + """
                        IN ('NONE', 'CLEARED')
                      </if>
                      <if test="query.reminderState != null and query.reminderState != 'NORMAL'">
                        AND
                    """ + REMINDER_STATE_EXPRESSION + """
                        = #{query.reminderState}
                      </if>
                      <if test="query.certificateNo != null and query.certificateNo != ''">
                        AND NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'CE' AND JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) > 0 THEN CONCAT('$.ceCertificates[', JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) - 1, '].certificateNo') WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'FDA' THEN '$.kpNumber' ELSE '$.certificateNo' END)), 'null') LIKE CONCAT('%', #{query.certificateNo}, '%')
                      </if>
                      <if test="query.ownerCompanyName != null and query.ownerCompanyName != ''">
                        AND EXISTS (SELECT 1 FROM mdm_enterprise e WHERE e.tenant_id = c.tenant_id AND e.id = c.owner_company_id AND e.deleted = 0 AND e.type = 'OWNED_COMPANY' AND e.name LIKE CONCAT('%', #{query.ownerCompanyName}, '%'))
                      </if>
                      <if test="query.productName != null and query.productName != ''">
                        AND (s.product_name LIKE CONCAT('%', #{query.productName}, '%')
                          OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) IN ('CE','FDA')
                            AND NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.productNameEn')), 'null') LIKE CONCAT('%', #{query.productName}, '%')))
                      </if>
                      <if test="query.classification != null and query.classification != ''">
                        AND
                    """ + CLASSIFICATION + """
                        = #{query.classification}
                      </if>
                      <if test="query.registrantName != null and query.registrantName != ''">
                        AND s.registrant_name LIKE CONCAT('%', #{query.registrantName}, '%')
                      </if>
                      <if test="query.modelSpecification != null and query.modelSpecification != ''">
                        AND s.model_specification LIKE CONCAT('%', #{query.modelSpecification}, '%')
                      </if>
                      <if test="query.productionAddress != null and query.productionAddress != ''">
                        AND s.production_address LIKE CONCAT('%', #{query.productionAddress}, '%')
                      </if>
                      <if test="query.entrustedEnterpriseName != null and query.entrustedEnterpriseName != ''">
                        AND JSON_UNQUOTE(JSON_EXTRACT(s.entrusted_enterprises_json, '$[*].enterpriseName')) LIKE CONCAT('%', #{query.entrustedEnterpriseName}, '%')
                      </if>
                      <if test="query.projectCode != null and query.projectCode != ''">
                        AND (CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END) LIKE CONCAT('%', #{query.projectCode}, '%')
                      </if>
                      <if test="query.missingProjectCode != null and query.missingProjectCode">
                        AND (CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END) IS NULL
                      </if>
                      <if test="query.missingProjectCode != null and !query.missingProjectCode">
                        AND (CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END) IS NOT NULL
                      </if>
                      <if test="query.missingFile != null and query.missingFile">
                        AND NOT
                    """ + FILING + """
                        AND NOT EXISTS (
                          SELECT 1 FROM dcc_registration_certificate_file f
                           WHERE f.tenant_id = c.tenant_id
                             AND f.owner_type = 'VERSION'
                             AND f.owner_id = v.id
                             AND f.file_kind = 'REGISTRATION_CERTIFICATE'
                             AND f.status = 'BOUND'
                             AND f.deleted = 0)
                      </if>
                      <if test="query.missingFile != null and !query.missingFile">
                        AND EXISTS (
                          SELECT 1 FROM dcc_registration_certificate_file f
                           WHERE f.tenant_id = c.tenant_id
                             AND f.owner_type = 'VERSION'
                             AND f.owner_id = v.id
                             AND f.file_kind = 'REGISTRATION_CERTIFICATE'
                             AND f.status = 'BOUND'
                             AND f.deleted = 0)
                      </if>
                      <if test="query.firstObtainedStart != null">
                        AND
                    """ + dateFact("firstObtainedDate") + """
                         &gt;= #{query.firstObtainedStart}
                      </if>
                      <if test="query.firstObtainedEnd != null">
                        AND
                    """ + dateFact("firstObtainedDate") + """
                         &lt;= #{query.firstObtainedEnd}
                      </if>
                      <if test="query.approvalStart != null">
                        AND
                    """ + dateFact("approvalDate") + """
                         &gt;= #{query.approvalStart}
                      </if>
                      <if test="query.approvalEnd != null">
                        AND
                    """ + dateFact("approvalDate") + """
                         &lt;= #{query.approvalEnd}
                      </if>
                      <if test="query.effectiveStart != null">
                        AND
                    """ + dateFact("effectiveDate") + """
                         &gt;= #{query.effectiveStart}
                      </if>
                      <if test="query.effectiveEnd != null">
                        AND
                    """ + dateFact("effectiveDate") + """
                         &lt;= #{query.effectiveEnd}
                      </if>
                      <if test="query.expiryStart != null">
                        AND
                    """ + dateFact("expiryDate") + """
                         &gt;= #{query.expiryStart}
                      </if>
                      <if test="query.expiryEnd != null">
                        AND
                    """ + dateFact("expiryDate") + """
                         &lt;= #{query.expiryEnd}
                      </if>
                    </if>
                    """;
        }

        private static String oldIndexFilters() {
            return factsFilters() + """
                    <if test="query != null">
                      <if test="query.ownerCompanyId != null">
                        AND c.owner_company_id = #{query.ownerCompanyId}
                      </if>
                      <if test="query.productMasterId != null">
                        AND EXISTS (SELECT 1 FROM dcc_project_code pp WHERE pp.tenant_id=c.tenant_id AND pp.deleted=0 AND pp.product_master_id=#{query.productMasterId} AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pp.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pp.id AS CHAR))=1))
                      </if>
                      <if test="query.projectCodeId != null">
                        AND EXISTS (SELECT 1 WHERE (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(#{query.projectCodeId} AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(#{query.projectCodeId} AS CHAR))=1))
                      </if>
                      <if test="query.certificateNo != null and query.certificateNo != ''">
                        AND NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, CASE WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'CE' AND JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) > 0 THEN CONCAT('$.ceCertificates[', JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.ceCertificates')) - 1, '].certificateNo') WHEN JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.certificateType')) = 'FDA' THEN '$.kpNumber' ELSE '$.certificateNo' END)), 'null') LIKE CONCAT('%', #{query.certificateNo}, '%')
                      </if>
                      <if test="query.ownerCompanyName != null and query.ownerCompanyName != ''">
                        AND EXISTS (SELECT 1 FROM mdm_enterprise e WHERE e.tenant_id = c.tenant_id AND e.id = c.owner_company_id AND e.deleted = 0 AND e.type = 'OWNED_COMPANY' AND e.name LIKE CONCAT('%', #{query.ownerCompanyName}, '%'))
                      </if>
                      <if test="query.productName != null and query.productName != ''">
                        AND s.product_name LIKE CONCAT('%', #{query.productName}, '%')
                      </if>
                      <if test="query.classification != null and query.classification != ''">
                        AND
                    """ + CLASSIFICATION + """
                        = #{query.classification}
                      </if>
                      <if test="query.registrantName != null and query.registrantName != ''">
                        AND s.registrant_name LIKE CONCAT('%', #{query.registrantName}, '%')
                      </if>
                      <if test="query.modelSpecification != null and query.modelSpecification != ''">
                        AND s.model_specification LIKE CONCAT('%', #{query.modelSpecification}, '%')
                      </if>
                      <if test="query.productionAddress != null and query.productionAddress != ''">
                        AND s.production_address LIKE CONCAT('%', #{query.productionAddress}, '%')
                      </if>
                      <if test="query.entrustedEnterpriseName != null and query.entrustedEnterpriseName != ''">
                        AND JSON_UNQUOTE(JSON_EXTRACT(s.entrusted_enterprises_json, '$[*].enterpriseName')) LIKE CONCAT('%', #{query.entrustedEnterpriseName}, '%')
                      </if>
                      <if test="query.projectCode != null and query.projectCode != ''">
                        AND (CASE WHEN (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.ownProduct')) = 'false' AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) OR (JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.historicalSheet')) IN ('国内注册证','CE证书','FDA证书') AND (JSON_EXTRACT(s.facts_json, '$.projectCodeIds') IS NULL OR JSON_LENGTH(JSON_EXTRACT(s.facts_json, '$.projectCodeIds')) = 0)) THEN NULLIF(JSON_UNQUOTE(JSON_EXTRACT(s.facts_json, '$.projectCode')), 'null') ELSE (SELECT GROUP_CONCAT(pcx.project_code ORDER BY pcx.project_code SEPARATOR '、') FROM dcc_project_code pcx WHERE pcx.tenant_id=c.tenant_id AND pcx.deleted=0 AND (JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), JSON_QUOTE(CAST(pcx.id AS CHAR)))=1 OR JSON_CONTAINS(COALESCE(NULLIF(JSON_EXTRACT(s.facts_json, '$.projectCodeIds'), 'null'), JSON_EXTRACT(s.facts_json, '$.projectProducts[*].projectCodeId')), CAST(pcx.id AS CHAR))=1)) END) LIKE CONCAT('%', #{query.projectCode}, '%')
                      </if>
                      <if test="query.firstObtainedStart != null">
                        AND
                    """ + dateFact("firstObtainedDate") + """
                         &gt;= #{query.firstObtainedStart}
                      </if>
                      <if test="query.firstObtainedEnd != null">
                        AND
                    """ + dateFact("firstObtainedDate") + """
                         &lt;= #{query.firstObtainedEnd}
                      </if>
                      <if test="query.approvalStart != null">
                        AND
                    """ + dateFact("approvalDate") + """
                         &gt;= #{query.approvalStart}
                      </if>
                      <if test="query.approvalEnd != null">
                        AND
                    """ + dateFact("approvalDate") + """
                         &lt;= #{query.approvalEnd}
                      </if>
                      <if test="query.effectiveStart != null">
                        AND
                    """ + dateFact("effectiveDate") + """
                         &gt;= #{query.effectiveStart}
                      </if>
                      <if test="query.effectiveEnd != null">
                        AND
                    """ + dateFact("effectiveDate") + """
                         &lt;= #{query.effectiveEnd}
                      </if>
                      <if test="query.expiryStart != null">
                        AND
                    """ + dateFact("expiryDate") + """
                         &gt;= #{query.expiryStart}
                      </if>
                      <if test="query.expiryEnd != null">
                        AND
                    """ + dateFact("expiryDate") + """
                         &lt;= #{query.expiryEnd}
                      </if>
                    </if>
                    """;
        }
    }
}
