package cn.iocoder.yudao.module.mes.service.pro.processpool;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventRevisionDO;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Objects;

/** Signed production-return metadata. Authorization and cryptographic verification remain mandatory. */
public final class MesProductionReturnCorrectionIdentity {
    private MesProductionReturnCorrectionIdentity() {}

    public static boolean matches(MesProProcessPoolEventDO event, MesProProcessPoolEventRevisionDO revision) {
        return revision != null && matches(event, JsonUtils.parseTree(revision.getAfterPayload()),
                revision.getModifiedByUserId(), revision.getRevisionSignatureUserId());
    }

    public static boolean matches(MesProProcessPoolEventDO event, JsonNode after, Long operator, Long signer) {
        return event != null && "PRODUCTION_SUBMIT".equals(event.getEventType())
                && after != null && after.isObject() && operator != null && operator > 0 && signer != null && signer > 0
                && "SYSTEM_USER".equals(after.path("signatureIdentityDomain").asText())
                && Objects.equals(event.getSignatureUserId(), signer)
                && after.path("supersededReviewId").isIntegralNumber() && after.path("supersededReviewId").longValue() > 0
                && after.path("productionCorrectionOperatorId").isIntegralNumber()
                && Objects.equals(after.path("productionCorrectionOperatorId").longValue(), operator)
                && after.path("productionCorrectionSignerId").isIntegralNumber()
                && Objects.equals(after.path("productionCorrectionSignerId").longValue(), signer);
    }
}
