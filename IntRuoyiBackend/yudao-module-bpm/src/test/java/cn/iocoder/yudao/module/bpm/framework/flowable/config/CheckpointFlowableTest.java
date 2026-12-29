package cn.iocoder.yudao.module.bpm.framework.flowable.config;

import cn.iocoder.yudao.framework.common.release.CheckpointGate;
import org.flowable.spring.SpringProcessEngineConfiguration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CheckpointFlowableTest {
    @Test void gateRegisteredForJobAcquisitionAndExecution() {
        var config = new SpringProcessEngineConfiguration();
        var writer = new ReleaseFlowableWriter();
        writer.setCheckpointGate(new CheckpointGate());
        writer.prepare(config);
        assertEquals(1, config.getCustomPreCommandInterceptors().size());
    }
}
