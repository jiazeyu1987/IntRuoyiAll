package cn.iocoder.yudao.module.bpm.framework.flowable.config;

import org.flowable.spring.SpringProcessEngineConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import static org.assertj.core.api.Assertions.*;

class ReleaseFlowableWriterTest {
    @Test void realEngineDoesNotAcquireJobsDuringMaintenanceAndActivatesWithoutRebuild() {
        DriverManagerDataSource dataSource = new DriverManagerDataSource("jdbc:h2:mem:releaseFlowable;DB_CLOSE_DELAY=-1", "sa", "");
        SpringProcessEngineConfiguration configuration = new SpringProcessEngineConfiguration();
        configuration.setDataSource(dataSource);
        configuration.setTransactionManager(new DataSourceTransactionManager(dataSource));
        configuration.setDatabaseSchemaUpdate("true");
        configuration.setAsyncExecutorActivate(true);
        configuration.setAsyncHistoryExecutorActivate(false);
        ReleaseFlowableWriter writer = new ReleaseFlowableWriter();
        writer.prepare(configuration);
        var engine = configuration.buildProcessEngine();
        try {
            assertThat(writer.isRunning()).isFalse();
            assertThat(configuration.getAsyncExecutor().isActive()).isFalse();
            writer.start();
            writer.verifyActive();
            assertThat(configuration.getAsyncExecutor().isActive()).isTrue();
            assertThat(engine.getProcessEngineConfiguration()).isSameAs(configuration);
            writer.stop();
            assertThat(configuration.getAsyncExecutor().isActive()).isFalse();
        } finally {
            engine.close();
        }
    }
}
