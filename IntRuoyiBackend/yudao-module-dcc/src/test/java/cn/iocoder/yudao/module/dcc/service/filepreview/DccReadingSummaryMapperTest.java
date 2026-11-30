package cn.iocoder.yudao.module.dcc.service.filepreview;

import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFilePreviewViewSessionMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.junit.jupiter.api.Assertions.*;

/** Actual annotated mapper SQL, isolated in-memory H2 only; no business database connection. */
class DccReadingSummaryMapperTest {
    @Test void summaryCarriesAcrossSessionsAndKeepsEveryExistingIsolationPredicate() throws Exception {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:reading_balance_summary;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE dcc_controlled_file_preview_view_session (tenant_id BIGINT, resource_type VARCHAR(32), "
                + "controlled_file_id BIGINT, file_version_no VARCHAR(128), user_id BIGINT, deleted INT, "
                + "started_at TIMESTAMP(6), accumulated_seconds INT, accumulated_remainder_micros INT NOT NULL)");
        try {
            String insert = "INSERT INTO dcc_controlled_file_preview_view_session VALUES (?,?,?,?,?,?,CURRENT_TIMESTAMP,?,?)";
            jdbc.update(insert, 31L, "CONTROLLED_FILE", 7001L, "A/2", 99L, 0, 0, 800_000);
            jdbc.update(insert, 31L, "CONTROLLED_FILE", 7001L, "A/2", 99L, 0, 0, 800_000);
            var config = new MybatisConfiguration();
            config.setMapUnderscoreToCamelCase(true);
            config.addMapper(DccControlledFilePreviewViewSessionMapper.class);
            var factory = new MybatisSqlSessionFactoryBean();
            factory.setDataSource(ds);
            factory.setConfiguration(config);
            var mapper = new SqlSessionTemplate(factory.getObject()).getMapper(DccControlledFilePreviewViewSessionMapper.class);
            var first = mapper.selectSummary(31L, "CONTROLLED_FILE", 7001L, "A/2", 99L);
            assertEquals(1L, first.getAccumulatedSeconds());
            assertEquals(2L, first.getOpenedSessionCount());
            jdbc.update(insert, 31L, "CONTROLLED_FILE", 7001L, "A/2", 99L, 0, 12, 400_000);
            // Each differs by one predicate; none may pollute the target summary.
            jdbc.update(insert, 32L, "CONTROLLED_FILE", 7001L, "A/2", 99L, 0, 100, 999_999);
            jdbc.update(insert, 31L, "ONLINE_FILE", 7001L, "A/2", 99L, 0, 100, 999_999);
            jdbc.update(insert, 31L, "CONTROLLED_FILE", 7002L, "A/2", 99L, 0, 100, 999_999);
            jdbc.update(insert, 31L, "CONTROLLED_FILE", 7001L, "A/3", 99L, 0, 100, 999_999);
            jdbc.update(insert, 31L, "CONTROLLED_FILE", 7001L, "A/2", 98L, 0, 100, 999_999);
            jdbc.update(insert, 31L, "CONTROLLED_FILE", 7001L, "A/2", 99L, 1, 100, 999_999);
            var result = mapper.selectSummary(31L, "CONTROLLED_FILE", 7001L, "A/2", 99L);
            assertEquals(14L, result.getAccumulatedSeconds());
            assertEquals(3L, result.getOpenedSessionCount());
            var empty = mapper.selectSummary(31L, "CONTROLLED_FILE", 7001L, "A/2", 100L);
            assertEquals(0L, empty.getAccumulatedSeconds());
            assertEquals(0L, empty.getOpenedSessionCount());
            assertNull(empty.getFirstOpenedAt());
            int[][] balances = {{999_999}, {999_999, 1}, {999_999, 999_999, 1}};
            long[] expectedSeconds = {0, 1, 1};
            for (int index = 0; index < balances.length; index++) {
                long user = 200L + index;
                for (int balance : balances[index]) {
                    jdbc.update(insert, 31L, "CONTROLLED_FILE", 7001L, "A/2", user, 0, 0, balance);
                }
                assertEquals(expectedSeconds[index], mapper.selectSummary(31L, "CONTROLLED_FILE", 7001L, "A/2", user).getAccumulatedSeconds());
            }
        } finally {
            jdbc.execute("DROP TABLE dcc_controlled_file_preview_view_session");
        }
    }
}
