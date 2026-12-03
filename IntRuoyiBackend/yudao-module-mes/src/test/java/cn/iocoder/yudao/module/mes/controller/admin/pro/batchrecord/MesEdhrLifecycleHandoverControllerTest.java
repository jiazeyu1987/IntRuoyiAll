package cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord;

import cn.iocoder.yudao.module.mes.productionrelease.core.*;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesEdhrLifecycleHandoverService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class MesEdhrLifecycleHandoverControllerTest {
    @Test
    void releaseBlockerKeepsBusinessResponseAheadOfGlobalCatchAll() throws Exception {
        var service = mock(MesEdhrLifecycleHandoverService.class);
        var failure = new MesReleaseFlowFailureRespVO().setStage("SP_2");
        doThrow(new MesReleaseFlowBlockerException("订单尚未正式完工", failure)).when(service).transfer(any());
        var global = new cn.iocoder.yudao.framework.web.core.handler.GlobalExceptionHandler("handover-test",
                mock(cn.iocoder.yudao.framework.common.biz.infra.logger.ApiErrorLogCommonApi.class));
        var mvc = MockMvcBuilders.standaloneSetup(new MesEdhrLifecycleHandoverController(service))
                .setControllerAdvice(global, new MesReleaseFlowExceptionAdvice()).build();
        mvc.perform(put("/mes/pro/edhr-lifecycle-handover").contentType("application/json")
                .content("{\"id\":3201,\"previousAssigneeUserId\":1,\"assigneeUserId\":2,\"lifecycleDocumentType\":\"RESIGNATION\",\"lifecycleDocumentNo\":\"TEST\",\"reason\":\"人员交接\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(MesReleaseFlowErrorCodeConstants.RELEASE_FLOW_BLOCKED.getCode()))
                .andExpect(jsonPath("$.msg").value("订单尚未正式完工"))
                .andExpect(jsonPath("$.data.stage").value("SP_2"));
        verify(service).transfer(any());
    }
}
