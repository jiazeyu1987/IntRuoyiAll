package cn.iocoder.yudao.module.dcc.dal.mysql.file;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DccControlledFileLogPageSqlTest {
    @Test
    void unavailableDatabaseZoneFailsBeforeQueryingInsteadOfReturningNullTimes() {
        var mapper = org.mockito.Mockito.mock(DccControlledFileLogPageMapper.class,
                org.mockito.Mockito.CALLS_REAL_METHODS);
        var error = assertThrows(IllegalStateException.class,
                () -> mapper.selectLogPage(new cn.iocoder.yudao.module.dcc.controller.admin.log.vo.DccControlledFileLogPageReqVO(), null));
        assertTrue(error.getMessage().contains("文控日志时区无法转换"));
        org.mockito.Mockito.verify(mapper, org.mockito.Mockito.never()).selectLogPage(
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void unionTextHasOneExplicitCollationWhileLongIdentitiesAndDatesStayTyped() {
        String sql = DccControlledFileLogPageMapper.Sql.page();
        for (String column : new String[]{"log_type", "action_type", "result", "field_name", "action_label",
                "result_label", "file_number", "file_name", "version_no", "operator_name", "related_object",
                "summary", "old_value_text", "new_value_text", "reason", "detail_json", "keyword_extra"}) {
            assertEquals(11, sql.split(" COLLATE utf8mb4_bin\\) AS " + column + "[, ]", -1).length - 1,
                    "Every source must normalize text before UNION aggregation: " + column);
        }
        assertTrue(sql.contains("a.id AS source_record_id"));
        assertTrue(sql.contains("f.id AS controlled_file_id"));
        assertTrue(sql.contains("f.submitted_time AS occurred_at"));
        assertTrue(sql.contains("NULLIF(TRIM((CONVERT(s.log_type USING utf8mb4) COLLATE utf8mb4_bin)),'')"),
                "NULLIF must compare an explicit collation even for derived expressions");
    }

    @Test
    void actualCountAndPageQueriesParseWithBoundTenantObjectAndDownloadFilters() throws Exception {
        QueryWrapper<DccControlledFileLogPageMapper.LogKey> wrapper = new QueryWrapper<>();
        wrapper.eq("q.controlled_file_id", 2054545668044070362L)
                .eq("q.log_type", "CONTROLLED_FILE_AUDIT").eq("q.action_type", "DOWNLOAD")
                .eq("q.result", "ALLOWED").apply("LOWER(q.keyword_text) LIKE {0} ESCAPE '!'", "%DCC-'_!%")
                .orderByDesc("q.occurred_at", "q.source_record_id", "q.log_type");
        String sql = new XMLLanguageDriver().createSqlSource(new Configuration(),
                DccControlledFileLogPageMapper.Sql.page(), Map.class)
                .getBoundSql(Map.of("ew", wrapper, "tenantId", 186L, "controlledFileId", 2054545668044070362L,
                        "logTimeZone", "Asia/Shanghai"))
                .getSql();
        assertFalse(sql.contains("2054545668044070362"), "Long file identity stays a bound parameter");
        assertFalse(sql.contains("%DCC-'_!%"), "Search content stays a bound parameter");
        assertNotNull(CCJSqlParserUtil.parse(sql + " LIMIT 20 OFFSET 0"));
        assertNotNull(CCJSqlParserUtil.parse("SELECT COUNT(*) FROM (" + sql + ") TOTAL"));
        assertTrue(sql.contains("a.tenant_id=?"));
        assertTrue(sql.contains("f.tenant_id=?"));
        assertTrue(sql.contains("q.controlled_file_id = ?"));
        assertTrue(sql.contains("CONVERT_TZ(e.occurred_at,'+00:00',?) ELSE a.create_time END"),
                "Only UTC access events are converted before filtering and ordering; local times stay local");
    }
}
