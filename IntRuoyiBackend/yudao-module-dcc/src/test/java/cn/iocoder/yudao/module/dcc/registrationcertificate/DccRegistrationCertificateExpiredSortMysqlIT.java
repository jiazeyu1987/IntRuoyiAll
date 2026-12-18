package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateQueryMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.query.DccRegistrationCertificatePageQuery;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.select.Select;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.FileSystemResource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Explicit MySQL integration test; executes SELECT statements only, without stored fixtures. */
class DccRegistrationCertificateExpiredSortMysqlIT {
    @Test
    void actualMysqlEvaluatesGeneratedExpiryPriorityAcrossAllSortBranches() throws Exception {
        var today = LocalDate.of(2026, 12, 18);
        var source = new XMLLanguageDriver().createSqlSource(new Configuration(),
                DccRegistrationCertificateQueryMapper.SqlProvider.selectPage(), Map.class);
        // Deliberately place expired rows first by ID. Today is still valid; FDA ignores expiry.
        String fixture = """
                SELECT 1 id, JSON_OBJECT('certificateType','DOMESTIC','expiryDate','2025-01-01') facts_json
                UNION ALL SELECT 2, JSON_OBJECT('certificateType','CE','expiryDate','2025-01-01')
                UNION ALL SELECT 3, JSON_OBJECT('certificateType','DOMESTIC','expiryDate','2026-12-18')
                UNION ALL SELECT 4, JSON_OBJECT('certificateType','CE','expiryDate','2028-12-31')
                UNION ALL SELECT 5, JSON_OBJECT('certificateType','FDA','expiryDate','2025-01-01')
                UNION ALL SELECT 6, JSON_OBJECT('certificateType','FDA','expiryDate',NULL)
                UNION ALL SELECT 7, JSON_OBJECT('certificateType','DOMESTIC')
                UNION ALL SELECT 8, JSON_OBJECT('certificateType','CE','expiryDate',NULL)
                """;
        var fields = new ArrayList<String>();
        fields.add(null);
        fields.addAll(List.of("certificateType", "certificateStatus", "productNameEn", "productCode", "kpNumber",
                "submissionType", "approvalLetterStatus", "factoryRegistrationStatus", "listingDate", "certificateHolder",
                "registrationLink", "tradeName", "notifiedBodyCode", "regulationCode", "listingNumber", "customerHeld",
                "customerName", "ownProduct", "changeDescription", "firstObtainedDate", "approvalDate", "effectiveDate",
                "expiryDate", "remark", "registrantName", "modelSpecification", "structureComposition", "intendedUse",
                "technicalRequirements", "residenceAddress", "productionAddress", "selfProduction", "entrustedProduction",
                "entrustedEnterpriseName", "ceRevision", "ceCertificateNo", "ceIssueDate", "certificateNo", "ownerCompanyName",
                "productName", "classification", "projectCode", "versionNo", "status", "hasProjectCode", "hasRegistrationFile", "reminder"));
        var yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new FileSystemResource("../yudao-server/src/main/resources/application-local.yaml"));
        Properties config = yaml.getObject();
        try (Connection connection = DriverManager.getConnection(masterProperty(config, "url"),
                masterProperty(config, "username"), masterProperty(config, "password"))) {
            connection.setReadOnly(true);
            connection.setAutoCommit(false);
            try {
                for (String field : fields) {
                    for (String direction : List.of("asc", "desc")) {
                        var query = DccRegistrationCertificatePageQuery.builder().businessDate(today)
                                .sortField(field).sortOrder(field == null ? null : direction).build();
                        var bound = source.getBoundSql(Map.of("tenantId", 1L, "companyIds", List.of(),
                                "query", query, "limit", 10, "offset", 0));
                        var select = (Select) CCJSqlParserUtil.parse(bound.getSql());
                        // Exercise the actual first ORDER BY expression, including the default branch.
                        String priority = select.getPlainSelect().getOrderByElements().get(0).getExpression().toString();
                        List<Integer> ids = new ArrayList<>();
                        for (int offset : List.of(0, 4)) {
                            String sql = "SELECT id, " + priority + " AS expired_rank FROM (" + fixture
                                    + ") s ORDER BY expired_rank ASC, id ASC LIMIT 4 OFFSET " + offset;
                            try (var statement = connection.prepareStatement(sql)) {
                                statement.setObject(1, today);
                                try (var result = statement.executeQuery()) {
                                    while (result.next()) {
                                        int id = result.getInt("id");
                                        assertEquals(id <= 2 ? 1 : 0, result.getInt("expired_rank"), field + ":" + direction);
                                        ids.add(id);
                                    }
                                }
                            }
                        }
                        assertEquals(List.of(3, 4, 5, 6, 7, 8, 1, 2), ids, field + ":" + direction);
                    }
                }
            } finally {
                connection.rollback();
            }
        }
    }

    private static String masterProperty(Properties config, String name) {
        String key = "spring.datasource.dynamic.datasource.master." + name;
        String value = config.getProperty(key);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Missing property in application-local.yaml: " + key);
        }
        return value;
    }
}
