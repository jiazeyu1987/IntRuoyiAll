package cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc;

import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesSignatureDetailFixture;
import org.springframework.jdbc.core.JdbcTemplate;

/** 放行列表用例共用的 H2 订单、规程版本表。 */
public final class PqcReleasePageFixture implements AutoCloseable {
    private final JdbcTemplate jdbc;

    public PqcReleasePageFixture(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        MesSignatureDetailFixture.installJsonFunctions(jdbc);
        jdbc.execute("""
                CREATE TABLE mes_pro_process_pool_active_order (
                    id BIGINT PRIMARY KEY, tenant_id BIGINT, work_order_id BIGINT, deleted BOOLEAN DEFAULT FALSE,
                    dcc_project_code_id BIGINT, qa_regulation_id BIGINT, qa_regulation_version_id BIGINT, joined_at TIMESTAMP)
                """);
        jdbc.execute("""
                CREATE TABLE mes_qa_inspection_regulation_version (
                    id BIGINT PRIMARY KEY, tenant_id BIGINT, regulation_id BIGINT, deleted BOOLEAN DEFAULT FALSE,
                    lifecycle_status VARCHAR(32), snapshot_json CLOB)
                """);
    }

    @Override
    public void close() {
        jdbc.execute("DROP TABLE mes_qa_inspection_regulation_version");
        jdbc.execute("DROP TABLE mes_pro_process_pool_active_order");
    }
}
