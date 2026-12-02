package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrReverseTraceModels.*;

class MesProEdhrReverseTraceOperationIntersectionTest {
    private final List<Condition> conditions = List.of(new Condition().setConditionId("power"),
            new Condition().setConditionId("duration"));
    private EvidenceItem fact(String condition, String operation) {
        return new EvidenceItem().setConditionId(condition).setSourceContext(Map.of("operationKey", operation));
    }
    @Test void differentEventsCannotSatisfySameOperation() {
        assertTrue(MesProEdhrReverseTraceServiceImpl.commonOperationKeys(List.of(
                fact("power", "event:1"), fact("duration", "event:2")), conditions).isEmpty());
    }
    @Test void commonOperationMayBeAfterFirstMatch() {
        assertEquals(Set.of("event:3"), MesProEdhrReverseTraceServiceImpl.commonOperationKeys(List.of(
                fact("power", "event:1"), fact("power", "event:3"),
                fact("duration", "event:2"), fact("duration", "event:3")), conditions));
    }
    @Test void missingOperationKeysCannotBeCombined() {
        assertTrue(MesProEdhrReverseTraceServiceImpl.commonOperationKeys(List.of(
                new EvidenceItem().setConditionId("power"), new EvidenceItem().setConditionId("duration")), conditions).isEmpty());
    }
    @Test void queryHashIncludesNewSemantics() {
        Condition condition = new Condition().setConditionId("power").setEvidenceKey("PARAMETER:power");
        QueryRequest query = new QueryRequest().setConditions(List.of(condition));
        String original = MesProEdhrReverseTraceServiceImpl.canonicalQueryHash(query);
        query.setMatchMode("SAME_OPERATION");
        assertNotEquals(original, MesProEdhrReverseTraceServiceImpl.canonicalQueryHash(query));
        query.setMatchMode("SAME_BATCH");
        condition.setIdentityScope("PROCESS_PARAMETER");
        assertNotEquals(original, MesProEdhrReverseTraceServiceImpl.canonicalQueryHash(query));
        condition.setIdentityScope("EXACT").setProcessId("42");
        assertNotEquals(original, MesProEdhrReverseTraceServiceImpl.canonicalQueryHash(query));
        condition.setProcessId(null).setOccurredFrom(java.time.LocalDateTime.of(2026, 1, 1, 0, 0));
        assertNotEquals(original, MesProEdhrReverseTraceServiceImpl.canonicalQueryHash(query));
    }
}
