package cn.iocoder.yudao.module.mes.productionrelease.core;

import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseApproveReqVO;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class MesReleaseFinalizationRequestContractTest {

    @Test
    void clientReceiptPayloadsAreIgnoredAndOwnerPortRemainsAuthoritative() throws Exception {
        assertJsonIgnored(MesReleaseFinalizationCommand.class, "approvalContentPolicyVersion");
        assertJsonIgnored(MesReleaseFinalizationCommand.class, "signedDossierManifestJson");
        assertJsonIgnored(MesReleaseFinalizationCommand.class, "independentPrerequisiteReceipt");
        assertJsonIgnored(MesReleaseFinalizationCommand.class, "materialGateReceipt");
        assertJsonIgnored(MesProEdhrReleaseApproveReqVO.class, "independentPrerequisiteReceipt");
        assertJsonIgnored(MesProEdhrReleaseApproveReqVO.class, "materialGateReceipt");
    }

    @Test
    void onlyTheServerCanVerifyAMissingPickList() throws Exception {
        var mapper = new ObjectMapper();
        var receipt = mapper.readValue("{\"verifiedMissingPickList\":true}", CompletionBackfillReceipt.class);
        assertFalse(receipt.isVerifiedMissingPickList());
        receipt.setVerifiedMissingPickList(true);
        assertFalse(mapper.valueToTree(receipt).has("verifiedMissingPickList"));
    }

    private void assertJsonIgnored(Class<?> type, String fieldName) throws NoSuchFieldException {
        Field field = type.getDeclaredField(fieldName);
        assertNotNull(field.getAnnotation(JsonIgnore.class),
                type.getSimpleName() + "." + fieldName + " must not be accepted from HTTP");
    }
}
