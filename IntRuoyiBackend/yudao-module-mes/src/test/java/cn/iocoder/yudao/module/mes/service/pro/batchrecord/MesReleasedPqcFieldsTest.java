package cn.iocoder.yudao.module.mes.service.pro.batchrecord;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.pqc.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class MesReleasedPqcFieldsTest {
    private MesPqcInspectionTaskDO task() { return new MesPqcInspectionTaskDO().setInspectionType("FIRST").setInspectionItemPlanJson("{\"A\":2}").setPlannedInspectionQuantity(2); }
    private Map<String,List<MesPqcProcessInspectionAggregateDetailDO>> originals() {
        return Map.of("A",List.of(new MesPqcProcessInspectionAggregateDetailDO().setResultType("NUMERIC").setStandardLowerLimit(BigDecimal.ZERO).setStandardUpperLimit(BigDecimal.TEN).setStandardPrecision(1)));
    }
    @Test void equipmentHistoryCarriesCompleteSnapshotWithoutLookingUpCurrentConfig() {
        String saved=MesReleasedPqcFields.equipmentSnapshot(8L,"EQ8","原检验设备","NO-2");
        var snapshot=MesReleasedPqcFields.readEquipmentSnapshot(saved);
        var row=new cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesTeamLeaderActiveOrderDetailRespVO.PqcSubmissionItemDetail();
        MesReleasedPqcFields.applyEquipment(row,snapshot);
        assertEquals(8L,row.getSelectedEquipmentId()); assertEquals("EQ8",row.getSelectedEquipmentCode());
        assertEquals("原检验设备",row.getSelectedEquipmentName()); assertEquals("NO-2",row.getSelectedEquipmentNumber());
        assertNotEquals(saved,MesReleasedPqcFields.equipmentSnapshot(8L,"EQ8","原检验设备","NO-1"));
    }
    @Test void valuesAndQuantitiesAreValidatedTogether() {
        var result=MesReleasedPqcFields.check(Map.of("items",Map.of("A",List.of("1","11","3")),"scrapQuantity",1),task(),originals());
        assertEquals(3,result.quantity()); assertEquals("FAILURE",result.items().get("A").get(1).judgement());
        assertThrows(RuntimeException.class,()->MesReleasedPqcFields.check(Map.of("items",Map.of("A",List.of("1")),"scrapQuantity",0),task(),originals()));
        assertThrows(RuntimeException.class,()->MesReleasedPqcFields.check(Map.of("items",Map.of("A",List.of("1","2")),"scrapQuantity",3),task(),originals()));
        assertThrows(RuntimeException.class,()->MesReleasedPqcFields.check(Map.of("items",Map.of("A",List.of("1.234","2")),"scrapQuantity",0),task(),originals()));
        assertThrows(RuntimeException.class,()->MesReleasedPqcFields.check(Map.of("items",Map.of("B",List.of("1","2")),"scrapQuantity",0),task(),originals()));
    }
}
