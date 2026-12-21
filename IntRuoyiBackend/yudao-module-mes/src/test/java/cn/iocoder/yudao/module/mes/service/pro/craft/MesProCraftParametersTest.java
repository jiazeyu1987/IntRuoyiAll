package cn.iocoder.yudao.module.mes.service.pro.craft;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesDeviceParameterSnapshotCodec;
import com.alibaba.fastjson.*;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.*;

class MesProCraftParametersTest {
    @Test
    void differentDeviceSchemesAndOrderModelsRemainDistinctThroughJsonAndHashing() {
        JSONArray byModel = JSON.parseArray("""
            [{"parameterCode":"TEMP","parameterName":"温度","valueType":"DECIMAL","decimalScale":1,
              "standardText":"分型号","validationMode":"REQUIRED","ranges":[
                {"productSpecification":"M1","lowerLimit":-2.5,"upperLimit":0},
                {"productSpecification":"M1","lowerLimit":3,"upperLimit":3},
                {"productSpecification":"M2","lowerLimit":5,"upperLimit":6}]}]
            """);
        JSONArray common = JSON.parseArray("""
            [{"parameterCode":"TEMP","parameterName":"温度","valueType":"DECIMAL",
              "standardText":"通用","validationMode":"REFERENCE","ranges":[{"lowerLimit":0,"upperLimit":0}]}]
            """);
        MesProCraftService.validateDefinitions(22L, byModel);
        MesProCraftService.validateDefinitions(22L, common);
        JSONObject route = config();
        bindAll(route, List.of(new Binding(1L, "A", byModel, List.of(31L)), new Binding(2L, "B", common, List.of(32L))));
        var reopened = JSON.parseObject(route.toJSONString());
        assertEquals(2, extractSchemes(reopened).size());
        var rules = reopened.getJSONArray("parameterRules").toJSONString();
        String first = MesDeviceParameterSnapshotCodec.freezeForOrder(rules, 11L, 22L, "M1");
        String second = MesDeviceParameterSnapshotCodec.freezeForOrder(rules, 11L, 22L, "M2");
        var frozen = MesDeviceParameterSnapshotCodec.parse(first);
        assertEquals(31L, frozen.get(0).getDeviceId());
        assertEquals("REQUIRED", frozen.get(0).getValidationMode());
        assertEquals(2, frozen.get(0).getRanges().size());
        assertEquals(new BigDecimal("-2.5"), frozen.get(0).getRanges().get(0).getLowerLimit());
        assertEquals(32L, frozen.get(1).getDeviceId());
        assertEquals("REFERENCE", frozen.get(1).getValidationMode());
        assertEquals(1, frozen.get(1).getRanges().size());
        assertEquals("M2", MesDeviceParameterSnapshotCodec.parse(second).get(0).getRanges().get(0).getProductSpecification());
        assertFalse(MesDeviceParameterSnapshotCodec.matchesCanonicalSnapshot(first, second, 11L, 22L));
        assertFalse(MesDeviceParameterSnapshotCodec.matchesCanonicalSnapshot(first, first.replace("REQUIRED", "REFERENCE"), 11L, 22L));
        assertTrue(MesDeviceParameterSnapshotCodec.matchesCanonicalSnapshot(first, JSON.parseArray(first).toJSONString(), 11L, 22L));
        assertThrows(ServiceException.class, () -> MesDeviceParameterSnapshotCodec.freezeForOrder(rules, 11L, 22L, "M"));
        assertThrows(ServiceException.class, () -> MesDeviceParameterSnapshotCodec.freezeForOrder(rules, 11L, 22L, null));
        String originalHash = fingerprint(22L, byModel);
        byModel.getJSONObject(0).getJSONArray("ranges").getJSONObject(0).put("lowerLimit", -4);
        assertNotEquals(originalHash, fingerprint(22L, byModel));
        assertEquals(first, MesDeviceParameterSnapshotCodec.freezeForOrder(rules, 11L, 22L, "M1"));
    }

    @Test
    void noDefaultIsNotAZeroStandardAndOtherProcessesDoNotChooseTheOrderModel() throws Exception {
        var request = new com.fasterxml.jackson.databind.ObjectMapper().readValue("""
            {"name":"热合","processId":22,"reason":"新增","parameters":[
              {"parameterCode":"TEMP","parameterName":"温度","valueType":"INTEGER","standardText":"按型号",
               "validationMode":"REFERENCE","ranges":[{"productSpecification":"M1","lowerLimit":0,"upperLimit":0}]}]}
            """, cn.iocoder.yudao.module.mes.controller.admin.pro.craft.vo.MesProCraftSaveReqVO.class);
        var parameters = request.getParameters();
        MesProCraftService.validateDefinitions(22L, parameters);
        var rules = expand(config(), parameters, List.of(31L));
        var other = JSON.parseObject(rules.getJSONObject(0).toJSONString());
        other.put("routeProcessId", 999L);
        other.getJSONArray("ranges").getJSONObject(0).put("productSpecification", "M2");
        rules.add(other);
        var frozen = MesDeviceParameterSnapshotCodec.parse(
                MesDeviceParameterSnapshotCodec.freezeForOrder(rules.toJSONString(), 11L, 22L, "M1"));
        assertEquals(1, frozen.size());
        assertNull(frozen.get(0).getDefaultValue());
        assertEquals(BigDecimal.ZERO, frozen.get(0).getRanges().get(0).getUpperLimit());
        assertThrows(ServiceException.class, () -> MesDeviceParameterSnapshotCodec.freezeForOrder(
                rules.toJSONString(), 11L, 22L, "   "));
        for (String standard : Arrays.asList(null, "", "   ")) {
            parameters.getJSONObject(0).put("standardText", standard);
            assertValidationMessage(parameters, "标准说明", "TEMP");
            rules.getJSONObject(0).put("standardText", standard);
            assertThrows(ServiceException.class, () -> MesDeviceParameterSnapshotCodec.freezeForOrder(
                    rules.toJSONString(), 11L, 22L, "M1"));
        }
    }

    @Test
    void invalidRangeContractsAndDisjointDefaultsNeverEnterACraft() {
        for (String fields : List.of(
                "'ranges':[{'lowerLimit':1,'upperLimit':2}]",
                "'validationMode':'REQUIRED'",
                "'validationMode':'REQUIRED','ranges':[]",
                "'validationMode':'REFERENCE','ranges':[null]",
                "'validationMode':'REFERENCE','ranges':[{'lowerLimit':0,'upperLimit':null}]",
                "'validationMode':'REFERENCE','ranges':[{'lowerLimit':'0','upperLimit':1}]",
                "'validationMode':'REFERENCE','ranges':[{'lowerLimit':0,'upperLimit':1,'productSpecification':' '}]",
                "'validationMode':'UNKNOWN','ranges':[{'lowerLimit':1,'upperLimit':2}]",
                "'validationMode':'REFERENCE','ranges':[{'lowerLimit':5,'upperLimit':2}]",
                "'validationMode':'REFERENCE','ranges':[{'lowerLimit':1}]",
                "'validationMode':'REQUIRED','ranges':[{'lowerLimit':1.5,'upperLimit':2}]",
                "'validationMode':'REQUIRED','lowerLimit':0,'ranges':[{'lowerLimit':1,'upperLimit':2}]",
                "'validationMode':'REQUIRED','ranges':[{'lowerLimit':1,'upperLimit':2,'deviceId':3}]",
                "'validationMode':'REQUIRED','ranges':[{'productSpecification':'M1','lowerLimit':1,'upperLimit':2},{'lowerLimit':3,'upperLimit':4}]",
                "'validationMode':'REQUIRED','defaultValue':2,'ranges':[{'productSpecification':'M1','lowerLimit':1,'upperLimit':2},{'productSpecification':'M2','lowerLimit':3,'upperLimit':4}]",
                "'validationMode':'REQUIRED','defaultValue':2,'ranges':[{'lowerLimit':1,'upperLimit':1},{'lowerLimit':3,'upperLimit':4}]")) {
            var p = JSON.parseArray("[{'parameterCode':'count','parameterName':'次数','valueType':'INTEGER','standardText':'次数'," + fields + "}]");
            assertThrows(ServiceException.class, () -> MesProCraftService.validateDefinitions(22L, p), fields);
        }
        var historical = expand(config(), definitions(), List.of(31L)).toJSONString();
        String frozen = MesDeviceParameterSnapshotCodec.freezeForOrder(historical, 11L, 22L, null);
        assertFalse(frozen.contains("ranges"));
        assertFalse(frozen.contains("validationMode"));
    }

    @Test void booleanDefaultsExplainHowToFixTheParameter() {
        JSONArray parameters = definitions();
        JSONObject valid = parameters.getJSONObject(2);
        valid.remove("defaultValue");
        assertValidationMessage(parameters, "有效", "VALID", "默认值", "必须选择“是”或“否”");
        valid.put("defaultValue", 2);
        assertValidationMessage(parameters, "有效", "VALID", "默认值", "必须选择“是”或“否”");
        for (int value : List.of(0, 1)) {
            valid.put("defaultValue", value);
            assertDoesNotThrow(() -> MesProCraftService.validateDefinitions(22L, parameters));
        }
        valid.put("lowerLimit", 0);
        assertValidationMessage(parameters, "有效", "VALID", "类型配置", "是否类型不能填写");
    }
    @Test void incompatibleTypeFieldsAndPrecisionIdentifyTheParameter() {
        JSONArray parameters = definitions();
        parameters.getJSONObject(4).put("defaultValue", 1);
        assertValidationMessage(parameters, "要求", "NOTE", "类型配置", "文本标准类型不能填写");
        parameters = definitions();
        parameters.getJSONObject(3).put("lowerLimit", 0);
        assertValidationMessage(parameters, "模式", "MODE", "类型配置", "下拉类型不能填写");
        parameters = definitions();
        parameters.getJSONObject(0).put("decimalScale", 7);
        assertValidationMessage(parameters, "温度", "TEMP", "小数位数", "0到6");
        parameters = definitions();
        parameters.getJSONObject(1).put("decimalScale", 1);
        assertValidationMessage(parameters, "次数", "COUNT", "小数位数", "整数类型只能为0");
    }
    @Test void invalidRangesIdentifyParameterAndField() {
        JSONArray parameters = definitions();
        JSONObject temperature = parameters.getJSONObject(0);
        temperature.put("lowerLimit", 50);
        assertValidationMessage(parameters, "温度", "TEMP", "下限", "不能大于上限");
        temperature.put("lowerLimit", 20);
        temperature.put("defaultValue", 19);
        assertValidationMessage(parameters, "温度", "TEMP", "目标值", "不能小于下限");
        temperature.put("defaultValue", 41);
        assertValidationMessage(parameters, "温度", "TEMP", "目标值", "不能大于上限");
    }
    @Test void invalidSelectionsIdentifyParameterAndField() {
        JSONArray parameters = definitions();
        JSONObject mode = parameters.getJSONObject(3);
        mode.put("optionValuesJson", "[]");
        assertValidationMessage(parameters, "模式", "MODE", "下拉选项", "至少填写一个");
        mode.put("optionValuesJson", "[\"常规\",\" \"]");
        assertValidationMessage(parameters, "模式", "MODE", "下拉选项", "空选项");
        mode.put("optionValuesJson", "[\"常规\"]");
        mode.put("defaultText", "加强");
        assertValidationMessage(parameters, "模式", "MODE", "默认值", "下拉选项中的值");
        mode.put("defaultText", "常规");
        assertDoesNotThrow(() -> MesProCraftService.validateDefinitions(22L, parameters));
    }
    private void assertValidationMessage(JSONArray parameters, String... fragments) {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> MesProCraftService.validateDefinitions(22L, parameters));
        for (String fragment : fragments) assertTrue(ex.getMessage().contains(fragment), ex.getMessage());
        assertFalse(ex.getMessage().contains("routeVersionId=0"));
    }
    @Test void emptyParametersExplainMinimumRequirement() {
        ServiceException ex = assertThrows(ServiceException.class, () -> normalize(new JSONArray()));
        assertEquals("工艺至少保留一项参数", ex.getMessage());
    }
    @Test void httpRequestParametersUseTheSameValidationAsStoredJson() throws Exception {
        var request = new com.fasterxml.jackson.databind.ObjectMapper().readValue("""
            {"name":"清洗工艺","processId":22,"reason":"新增",
             "parameters":[{"parameterCode":"COUNT","parameterName":"次数",
               "valueType":"INTEGER","standardText":"清洗次数","defaultValue":2}]}
            """, cn.iocoder.yudao.module.mes.controller.admin.pro.craft.vo.MesProCraftSaveReqVO.class);
        assertEquals(fingerprint(22L, JSON.parseArray(JSON.toJSONString(request.getParameters()))),
                fingerprint(22L, request.getParameters()));
        assertDoesNotThrow(() -> MesProCraftService.validateDefinitions(22L, request.getParameters()));
        request.getParameters().getJSONObject(0).put("lowerLimit", 3);
        assertThrows(ServiceException.class, () -> MesProCraftService.validateDefinitions(22L, request.getParameters()));
        request.getParameters().add("不是参数对象");
        assertThrows(ServiceException.class, () -> normalize(request.getParameters()));
    }
    private JSONObject config() {
        return JSON.parseObject("""
            {"routeProcessId":11,"processId":22,"deviceSelectionGroups":[
              {"deviceGroupKey":"clean","selectionMode":"MULTIPLE","deviceIds":[31,32,33]}],"parameterRules":[]}
            """);
    }
    private JSONArray definitions() {
        JSONArray parameters = JSON.parseArray("""
            [
              {"parameterCode":"TEMP","parameterName":"温度","valueType":"DECIMAL","unit":"℃",
               "standardText":"温度范围","lowerLimit":20,"upperLimit":40,"defaultValue":30,"decimalScale":1,"sort":1},
              {"parameterCode":"COUNT","parameterName":"次数","valueType":"INTEGER","standardText":"清洗次数","defaultValue":2,"sort":2},
              {"parameterCode":"VALID","parameterName":"有效","valueType":"BOOLEAN","standardText":"设备有效","defaultValue":1,"sort":3},
              {"parameterCode":"MODE","parameterName":"模式","valueType":"SELECT","standardText":"清洗模式","defaultText":"常规","sort":4},
              {"parameterCode":"NOTE","parameterName":"要求","valueType":"TEXT_STANDARD","standardText":"表面洁净","sort":5}
            ]
            """);
        parameters.getJSONObject(3).put("optionValuesJson", JSON.toJSONString(List.of("常规","加强")));
        return parameters;
    }
    @Test void migrationPreservesAllRuntimeValuesAndExactDeviceScope() {
        JSONObject original = config();
        original.put("parameterRules", expand(original, definitions(), List.of(31L,32L)));
        String before = original.toJSONString();
        Extracted extracted = extract(original);
        assertEquals(List.of(31L,32L), extracted.deviceIds());
        assertFalse(extracted.parameters().toJSONString().contains("deviceId"));
        assertEquals(before, original.toJSONString(), "提取不能修改来源");
        JSONObject migrated = JSON.parseObject(before);
        bind(migrated, 1L, "GY-0001", extracted.parameters(), extracted.deviceIds());
        assertEquals(10, migrated.getJSONArray("parameterRules").size());
        assertTrue(MesDeviceParameterSnapshotCodec.matchesCanonicalSnapshot(
                original.getJSONArray("parameterRules").toJSONString(),
                migrated.getJSONArray("parameterRules").toJSONString(), 11L,22L));
        assertFalse(migrated.getJSONArray("parameterRules").stream()
                .anyMatch(raw -> Objects.equals(33L, ((JSONObject)raw).getLong("deviceId"))));
    }
    @Test void differingEquipmentStandardsCannotBeMerged() {
        JSONObject c=config();
        JSONArray rules=expand(c,definitions(),List.of(31L,32L));
        rules.getJSONObject(5).put("standardText","不同设备标准");
        c.put("parameterRules",rules);
        assertThrows(ServiceException.class,()->extract(c));
    }
    @Test void seedExtractionKeepsDifferentSchemesSeparateAndNeverChangesSource() {
        JSONObject c = config();
        JSONArray rules = expand(c, definitions(), List.of(31L, 32L, 33L));
        rules.getJSONObject(5).put("standardText", "不同设备标准");
        c.put("parameterRules", rules);
        String before = c.toJSONString();
        List<Extracted> schemes = extractSchemes(c);
        assertEquals(2, schemes.size());
        assertEquals(List.of(31L, 33L), schemes.get(0).deviceIds());
        assertEquals(List.of(32L), schemes.get(1).deviceIds());
        assertEquals(5, schemes.get(0).parameters().size());
        assertEquals(5, schemes.get(1).parameters().size());
        assertNotEquals(fingerprint(22L, schemes.get(0).parameters()), fingerprint(22L, schemes.get(1).parameters()));
        assertEquals(before, c.toJSONString());
        assertFalse(schemes.get(0).parameters().toJSONString().contains("deviceId"));
    }
    @Test void sameParametersOnDifferentProcessesHaveDifferentIdentity() {
        assertNotEquals(fingerprint(1L,definitions()),fingerprint(2L,definitions()));
    }
    @Test void orderingAndDecimalRepresentationDoNotCreateDifferentCrafts() {
        JSONArray a=definitions(), b=definitions();
        Collections.reverse(b);
        b.stream().map(raw->(JSONObject)raw).filter(p->"TEMP".equals(p.getString("parameterCode")))
                .findFirst().orElseThrow().put("lowerLimit",new java.math.BigDecimal("20.000"));
        assertEquals(fingerprint(22L,a),fingerprint(22L,b));
    }
    @Test void duplicateCodesAreRejectedRatherThanOverwritten() {
        JSONArray d=definitions();d.add(d.get(0));
        assertThrows(ServiceException.class,()->normalize(d));
    }
    @Test void equipmentFieldsCannotEnterCraftLibrary() {
        JSONArray d=definitions();d.getJSONObject(0).put("deviceId",31);
        assertThrows(ServiceException.class,()->normalize(d));
    }
    @Test void nameChangesInvalidateOptimisticRowIdentityButPreserveParameterIdentity() {
        assertNotEquals(rowFingerprint("旧名称",22L,definitions()),rowFingerprint("新名称",22L,definitions()));
    }
    @Test void runtimeEquivalentDuplicateCodesAreRejected() {
        JSONArray d=definitions();JSONObject copy=JSON.parseObject(d.getJSONObject(0).toJSONString());
        copy.put("parameterCode"," temp ");d.add(copy);
        assertThrows(ServiceException.class,()->normalize(d));
    }
    @Test void missingParameterTypeProducesBusinessValidationError() {
        JSONArray d=definitions();d.getJSONObject(0).remove("valueType");
        assertThrows(ServiceException.class,()->normalize(d));
    }
    @Test void expansionRejectsDevicesOutsideCurrentNode() {
        assertThrows(ServiceException.class,()->expand(config(),definitions(),List.of(99L)));
    }
    @Test void emptyDeviceScopeDoesNotProduceDefaultSuccess() {
        assertThrows(ServiceException.class,()->expand(config(),definitions(),List.of()));
    }
}
