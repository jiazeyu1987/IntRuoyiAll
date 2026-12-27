package cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo;

import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.MesProEdhrRecordChangeController;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EdhrSupplementDraftReqVOTest {

    @Test
    void draftValidatesItsObjectAndReasonWithoutRequiringSigningCredentials() throws Exception {
        var handler = MesProEdhrRecordChangeController.class.getMethod("saveSupplementDraft", EdhrSupplementDraftReqVO.class);
        assertTrue(handler.getParameters()[0].isAnnotationPresent(Valid.class));
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var draft = new EdhrSupplementDraftReqVO();
            assertEquals(4, validator.validate(draft).size());
            draft.setBatchExecutionId(10L);
            draft.setExecutionId(20L);
            draft.setReasonCategory("DATA");
            draft.setReasonText("补录说明");
            draft.setComment("草稿备注");
            assertTrue(validator.validate(draft).isEmpty());
            var request = draft.toRequest();
            assertEquals(20L, request.getExecutionId());
            assertEquals("草稿备注", request.getComment());
            assertNull(request.getPassword());
            assertNull(request.getApproverUserId());
            assertEquals("password", validator.validate(request).iterator().next().getPropertyPath().toString());
            assertEquals("password", validator.validate(new EdhrRecordChangeApproveReqVO().setChangeEventId(31L))
                    .iterator().next().getPropertyPath().toString());
        }
    }
}
