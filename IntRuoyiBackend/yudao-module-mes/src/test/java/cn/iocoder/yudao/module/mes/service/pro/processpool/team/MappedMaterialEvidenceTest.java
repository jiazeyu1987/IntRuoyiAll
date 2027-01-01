package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.service.pro.route.InputReplacements;
import com.alibaba.fastjson.JSON;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MappedMaterialEvidenceTest {
    private static final String CONFIG = """
            {"routeProcessId":21,"inputMaterialIds":[11,12],"replacementInputCodes":{"11":"A","12":"D"},
             "inputReplacements":[{"productCode":"P","inputIds":["11","12"],"materialCode":"B","quantity":1,"unit":"件"}]}
            """;
    private static final String SOURCE = """
            {"pickListBindings":[{"id":7,"pickListId":77,"sourceBillNo":"L1"},{"id":8,"pickListId":88,"sourceBillNo":"L2"}],
             "pickListBindingItems":{"7":[
                {"materialNumber":"B","actualQuantity":60,"lotNumber":"BH001","unitName":"件","sourceLineKey":"7-1","pickListItemId":1},
                {"materialNumber":"B","actualQuantity":10,"lotNumber":"BH001","unitName":"件","sourceLineKey":"7-2","pickListItemId":2}],
                "8":[{"materialNumber":"B","actualQuantity":30,"lotNumber":"BH002","unitName":"件","sourceLineKey":"8-1","pickListItemId":3},
                {"materialNumber":"B","actualQuantity":0,"lotNumber":"ZERO","unitName":"件","sourceLineKey":"8-2","pickListItemId":4}]},
             "replenishmentDocuments":[{"materialCode":"B","lotNumber":"补料批","actualQuantity":5,"billNo":"S1","documentStatus":"B","documentId":"91","itemId":"91"}]}
            """;

    @Test void sameLotDifferentLinesAndTwoBillsKeepTheActualAmountsWithoutAddingSupplements() {
        var rules = InputReplacements.frozen(JSON.parseObject(CONFIG));
        var evidence = MappedMaterialEvidence.frozen(JSON.parseObject(SOURCE));
        var details = new ArrayList<MesTeamLeaderActiveOrderDetail.InputMaterialDetail>();
        for (long id : List.of(11L,12L)) {
            var detail = new MesTeamLeaderActiveOrderDetail.InputMaterialDetail();
            var resolved = evidence.forInput(rules, id, false);
            assertTrue(resolved.materials().get(0).shared());
            MappedMaterialEvidence.apply(detail, resolved, null);
            assertNull(detail.getActualQuantity());
            assertNull(detail.getSourceSnapshotHash());
            MappedMaterialEvidence.apply(detail, evidence.forInput(rules, id, true), "hash");
            assertEquals(List.of("BH001","BH002"), detail.getBatchCodes());
            assertEquals(List.of(1L,2L,3L), detail.getSourcePickListItemIds());
            assertEquals(List.of("L1","L2"), detail.getSourcePickListNos());
            assertEquals(new BigDecimal("100"), detail.getActualQuantity());
            details.add(detail);
        }
        var supplements = MappedMaterialEvidence.supplementDetails(details);
        assertEquals(1, supplements.size());
        assertEquals("B", supplements.get(0).getDocumentStatus());
        assertEquals(List.of("补料批"), supplements.get(0).getBatchCodes());
    }

    @Test void legacyMappedNumberUsesOnlyTheExplicitPairAndKeepsTheEntireErpLot() {
        var rules = InputReplacements.frozen(JSON.parseObject(CONFIG));
        var source = JSON.parseObject(SOURCE.replace("BH001", "A-001-02").replace("补料批", "A-001-02"));
        var evidence = MappedMaterialEvidence.frozen(source);
        var preview = evidence.forInput(rules, 11L, false);
        var complete = evidence.forInput(rules, 11L, true);
        var lines = complete.materials().get(0).picks();
        assertEquals(3, lines.size());
        assertEquals(preview, complete);
        assertEquals("A-001-02", lines.get(0).lotNumber());
        assertEquals("ML.B.B-A-001-02", lines.get(0).mappedLotNumber());
        assertEquals(lines.get(0).mappedLotNumber(), lines.get(1).mappedLotNumber());
        assertEquals(lines.get(0).mappedLotNumber(), complete.supplements().get(0).mappedLotNumber());
        assertEquals("ML.C.B-A-001-02", evidence.forInput(rules, 12L, true).materials()
                .get(0).picks().get(0).mappedLotNumber());
        assertNull(evidence.picks().get(0).mappedLotNumber());
        assertNull(evidence.supplements().get(0).mappedLotNumber());
    }

    @Test void sharedErpLotsStayDistinctAcrossCodesAndNodesEvenWhenCodesContainSeparators() {
        String lot = "M01-L1-02";
        String number = MappedMaterialEvidence.legacyMappedLot(21L, 11L, "B-13", lot);
        assertEquals("ML.B.B%2D13-M01-L1-02", number);
        assertEquals(lot, number.substring(number.indexOf('-') + 1));
        assertNotEquals(number, MappedMaterialEvidence.legacyMappedLot(21L, 11L, "B%2D13", lot));
        assertNotEquals(number, MappedMaterialEvidence.legacyMappedLot(22L, 11L, "B-13", lot));
        assertNull(MappedMaterialEvidence.legacyMappedLot(21L, 11L, "B", " "));
        assertNull(MappedMaterialEvidence.legacyMappedLot(21L, 11L, "B", null));
    }

    @Test void sameErpLotSharedAcrossInputsKeepsTwoNumbersAndRoundTripsWithSupplements() {
        var rules = InputReplacements.frozen(JSON.parseObject(CONFIG));
        var source = JSON.parseObject(SOURCE.replace("补料批", "BH001"));
        var numbers = new MappedLotNumbers((key, used) -> (key.input() == 11L ? "XA" : "XB") + key.lot().substring(2));
        var evidence = MappedMaterialEvidence.read(source, numbers);
        var a = evidence.forInput(rules, 11L, true);
        var b = evidence.forInput(rules, 12L, true);
        assertEquals(List.of("XA001", "XA001", "XA002"), a.materials().get(0).picks().stream()
                .map(MappedMaterialEvidence.Pick::mappedLotNumber).toList());
        assertEquals("XA001", a.supplements().get(0).mappedLotNumber());
        assertEquals("XB001", b.supplements().get(0).mappedLotNumber());
        assertEquals(4, numbers.snapshot().size());
        source.put(MappedLotNumbers.KEY, JSON.parseArray(JsonUtils.toJsonString(numbers.snapshot())));
        var archived = MappedMaterialEvidence.frozen(source);
        assertEquals(b, archived.forInput(rules, 12L, true));
        assertEquals(a, archived.forInput(rules, 11L, true));
        assertEquals(numbers.snapshot(), archived.numbers().snapshot());
        source.getJSONArray(MappedLotNumbers.KEY).clear();
        assertThrows(IllegalStateException.class, () -> MappedMaterialEvidence.frozen(source).forInput(rules, 11L, true));
    }

    @Test void supplementIsLinkedEvenWhenNoPickHasSelectedAnAlternative() {
        var config = JSON.parseObject("""
                {"routeProcessId":21,"inputReplacements":[{"productCode":"P","inputIds":["11"],"materialCode":"B","plan":"方案一","registrationRequirements":{"11":"ABS"}},
                                      {"productCode":"P","inputIds":["11"],"materialCode":"C","plan":"方案二","registrationRequirements":{"11":"PC"}}]}
                """);
        var source = JSON.parseObject(SOURCE);
        source.put("pickListBindings", List.of());
        var evidence = MappedMaterialEvidence.frozen(source);
        var rules = InputReplacements.frozen(config);
        var result = evidence.forInput(rules, 11L, true);
        assertTrue(result.materials().isEmpty());
        assertTrue(result.registrationRequirements().isEmpty());
        assertNotNull(result.warning());
        assertEquals(1, result.supplements().size());
        assertEquals("补料批", result.supplements().get(0).lot());
        assertEquals("ML.B.B-补料批", result.supplements().get(0).mappedLotNumber());
        assertEquals("B", result.supplements().get(0).documentStatus());
        assertTrue(evidence.forInput(rules, 12L, true).supplements().isEmpty());
        var detail = new MesTeamLeaderActiveOrderDetail.InputMaterialDetail();
        MappedMaterialEvidence.apply(detail, result, "hash");
        assertTrue(detail.getBatchCodes().isEmpty());
        assertNull(detail.getActualQuantity());
        assertEquals("B", MappedMaterialEvidence.supplementDetails(List.of(detail)).get(0).getMaterialCode());
        var withPick = MappedMaterialEvidence.frozen(JSON.parseObject(SOURCE.replace("\"materialNumber\":\"B\"",
                "\"materialNumber\":\"C\""))).forInput(rules, 11L, true);
        assertEquals("C", withPick.materials().get(0).materialCode());
        assertEquals("PC", withPick.materials().get(0).registrationRequirement());
        assertEquals(List.of("PC"), withPick.registrationRequirements());
        assertEquals("B", withPick.supplements().get(0).materialCode());
    }

    private String receipt(String config, String source) {
        var process = new MesProcessPoolActiveOrderProcessSnapshotDO().setRouteProcessId(20L)
                .setPublishedRouteProcessId(21L).setProcessNameSnapshot("组装").setProductionConfigSnapshotJson(config);
        var rows = FrozenReplacementLots.capture(List.of(process), MappedMaterialEvidence.frozen(JSON.parseObject(source)));
        return JsonUtils.toJsonString(Map.of(FrozenReplacementLots.KEY, rows));
    }

    @Test void archiveKeepsPublishedNodeOriginalInputsAndAllActualLotsTogether() {
        var saved = receipt(CONFIG, SOURCE);
        var parsed = JSON.parseObject(saved);
        var rows = parsed.getJSONArray(FrozenReplacementLots.KEY);
        assertEquals(2, rows.size());
        assertEquals("A", rows.getJSONObject(0).getString("code"));
        assertEquals("D", rows.getJSONObject(1).getString("code"));
        for (int index = 0; index < rows.size(); index++) {
            var row = rows.getJSONObject(index);
            assertEquals(21L, row.getLongValue("node"));
            assertEquals("BH001、BH002", row.getJSONObject("lots").getString("B"));
            assertEquals(3, row.getJSONArray("lines").size());
            assertNull(row.getString("warning"));
        }
        assertEquals(Set.of(1L, 2L, 3L), FrozenReplacementLots.mappedPickIds(parsed));
        assertTrue(FrozenReplacementLots.mappedPickIds(JSON.parseObject("{}")).isEmpty());
        assertFalse(saved.contains("补料批"));
    }

    @Test void sameItemCodeKeepsTheRegisteredRequirementSeparateFromTheActualLots() {
        var route = JSON.parseObject("""
                {"routeProcessId":21,"inputMaterialIds":[11,12],"replacementInputCodes":{"11":"B","12":"D"},
                 "inputReplacements":[{"productCode":"P","inputIds":["11","12"],"materialCode":"B",
                 "registrationRequirements":{"11":"零件甲 ABS","12":"零件乙 PC"}}]}
                """);
        var order = JSON.parseObject(route.toJSONString());
        order.remove(InputReplacements.KEY);
        InputReplacements.freeze(InputReplacements.read(route), order, "P");
        var evidence = MappedMaterialEvidence.frozen(JSON.parseObject(SOURCE));
        var detail = new MesTeamLeaderActiveOrderDetail.InputMaterialDetail();
        MappedMaterialEvidence.apply(detail, evidence.forInput(InputReplacements.frozen(order), 11L, true), "hash");
        assertEquals(List.of("零件甲 ABS"), detail.getRegistrationRequirements());
        assertEquals(List.of("BH001", "BH002"), detail.getBatchCodes());
        assertEquals("ML.B.B-BH001", detail.getReplacements().get(0).picks().get(0).mappedLotNumber());
        var saved = JSON.parseObject(receipt(order.toJSONString(), SOURCE)).getJSONArray(FrozenReplacementLots.KEY);
        assertEquals("B", saved.getJSONObject(0).getString("code"));
        assertEquals("零件乙 PC", saved.getJSONObject(1).getJSONArray("registrationRequirements").getString(0));
        assertEquals("BH001、BH002", saved.getJSONObject(0).getJSONObject("lots").getString("B"));
    }

    @Test void noBatchIsInventedWhenPicksAreIncompleteOrAmbiguous() {
        var missing = JSON.parseObject(receipt(CONFIG, SOURCE.replace("BH002","")))
                .getJSONArray(FrozenReplacementLots.KEY).getJSONObject(0);
        assertTrue(missing.getString("warning").contains("缺少批号"));
        assertEquals("BH001", missing.getJSONObject("lots").getString("B"));
        var config = JSON.parseObject(CONFIG);
        config.put("ambiguousReplacementCodes", List.of("B"));
        for (String frozen : List.of(receipt(CONFIG, SOURCE.replace("actualQuantity","noQuantity")),
                receipt(config.toJSONString(), SOURCE))) {
            var row = JSON.parseObject(frozen).getJSONArray(FrozenReplacementLots.KEY).getJSONObject(0);
            assertNotNull(row.getString("warning"));
            assertTrue(row.getJSONObject("lots").isEmpty());
        }
    }
}
