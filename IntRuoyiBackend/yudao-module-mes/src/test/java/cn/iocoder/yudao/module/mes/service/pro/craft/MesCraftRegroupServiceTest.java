package cn.iocoder.yudao.module.mes.service.pro.craft;

import cn.iocoder.yudao.module.mes.controller.admin.pro.craft.vo.MesCraftRegroupReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.craft.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.craft.MesProCraftMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.MesProRouteVersionMapper;
import com.alibaba.fastjson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import java.util.*;
import static cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftParameters.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesCraftRegroupServiceTest {
    @Mock MesProCraftMapper catalog;
    @Mock MesProCraftService crafts;
    @Mock MesProRouteVersionMapper versions;
    @Mock cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteDeviceIdentitySnapshotService deviceSnapshots;
    @InjectMocks MesCraftRegroupService service;

    MesProCraftDO craft(long id, long process, int temp) {
        var craft = new MesProCraftDO();
        craft.setId(id); craft.setProcessId(process); craft.setName("温度" + temp); craft.setCode("GY-" + id);
        craft.setParametersJson("[{\"parameterCode\":\"T\",\"parameterName\":\"温度\",\"standardText\":\"热封\",\"valueType\":\"INTEGER\",\"defaultValue\":" + temp + "}]");
        craft.setFingerprint(rowFingerprint(craft.getName(),process,JSON.parseArray(craft.getParametersJson())));
        return craft;
    }
    Binding binding(MesProCraftDO c, Long... devices) {
        return new Binding(c.getId(),c.getCode(),JSON.parseArray(c.getParametersJson()),List.of(devices));
    }
    JSONObject config() {
        return JSON.parseObject("{\"processId\":7,\"routeProcessId\":8,\"formBindings\":[{\"formId\":88}],\"deviceSelectionGroups\":[{\"deviceIds\":[21,22,23]}]}");
    }
    MesCraftRegroupReqVO req(String mode,List<Long> sources,List<Long> targets,Map<String,Long> assignments) {
        return new MesCraftRegroupReqVO(mode,sources,targets,assignments,"调整热封标准",UUID.randomUUID(),null);
    }
    @Test void mergeCollapsesBindingsAndKeepsOtherEvidenceAndDevices() {
        var c = config(); var a=craft(1,7,120); var b=craft(2,7,130); var other=craft(3,7,90);
        bindAll(c,List.of(binding(a,21L),binding(b,22L),binding(other,23L)));
        MesCraftRegroupService.rewrite(6L,c,req("MERGE",List.of(1L,2L),List.of(2L),Map.of()),Map.of(2L,b));
        assertEquals(List.of(2L,3L),bindings(c).stream().map(x->x.getLong("craftId")).toList());
        assertEquals(List.of(21L,22L),c.getJSONArray("craftDeviceIds").toJavaList(Long.class));
        assertEquals(List.of(130,130,90),c.getJSONArray("parameterRules").toJavaList(JSONObject.class).stream()
                .sorted(Comparator.comparing(x -> x.getLong("deviceId"))).map(x->x.getInteger("defaultValue")).toList());
        assertEquals(88,c.getJSONArray("formBindings").getJSONObject(0).getIntValue("formId"));
    }
    @Test void splitAssignsDevicesWithinEachRouteStep() {
        var c=config(); var a=craft(1,7,100); var low=craft(2,7,120); var high=craft(3,7,135);
        bindAll(c,List.of(binding(a,21L,22L)));
        MesCraftRegroupService.rewrite(6L,c,req("SPLIT",List.of(1L),List.of(2L,3L),Map.of("6/8/21",3L,"6/8/22",2L)),Map.of(2L,low,3L,high));
        assertEquals(List.of(3L,2L),bindings(c).stream().map(x->x.getLong("craftId")).toList());
        assertEquals(List.of(135,120),c.getJSONArray("parameterRules").toJavaList(JSONObject.class).stream().map(x->x.getInteger("defaultValue")).toList());
    }
    @Test void differentProcessesCannotBeMerged() {
        when(crafts.require(1L)).thenReturn(craft(1,7,120));
        when(crafts.require(2L)).thenReturn(craft(2,8,120));
        assertThrows(RuntimeException.class,()->service.preview(req("MERGE",List.of(1L,2L),List.of(2L),Map.of())));
        verifyNoInteractions(catalog,versions);
    }
    @Test void previewRequiresEveryRouteDeviceAndRejectsAnOutdatedPlan() {
        var a=craft(1,7,100); var low=craft(2,7,120); var high=craft(3,7,135);
        when(crafts.require(1L)).thenReturn(a); when(crafts.require(2L)).thenReturn(low); when(crafts.require(3L)).thenReturn(high);
        var c=config(); bindAll(c,List.of(binding(a,21L,22L)));
        var root=JSON.parseObject("{\"configSnapshots\":{\"flowGraph\":{\"nodes\":[{\"routeProcessId\":8,\"processName\":\"热封\"}]}}}");
        root.getJSONObject("configSnapshots").put("productionProcessConfigs",List.of(c));
        var v=new MesProRouteVersionDO(); v.setId(6L); v.setRouteId(5L); v.setRouteSnapshotJson(root.toJSONString()); v.setRouteSnapshotSha256("v1");
        when(versions.selectActiveListWithExistingRoutes()).thenReturn(List.of(v));
        when(deviceSnapshots.require(eq(6L),any())).thenReturn(Map.of(
                21L,new cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteDeviceIdentitySnapshotService.Identity(21L,"D1","一号机"),
                22L,new cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteDeviceIdentitySnapshotService.Identity(22L,"D2","二号机")));
        var req=req("SPLIT",List.of(1L),List.of(2L,3L),Map.of("6/8/21",2L));
        var incomplete=service.preview(req);
        assertEquals(false,incomplete.get("complete"));
        assertEquals(2,((JSONArray)incomplete.get("rows")).size());
        var ready=req("SPLIT",List.of(1L),List.of(2L,3L),Map.of("6/8/21",2L,"6/8/22",3L));
        var preview=service.preview(ready);
        assertEquals(true,preview.get("complete"));
        v.setRouteSnapshotSha256("v2");
        var submission=new MesCraftRegroupReqVO(ready.mode(),ready.sourceIds(),ready.targetIds(),
                ready.assignments(),ready.reason(),ready.requestId(),(String)preview.get("impactToken"));
        assertThrows(RuntimeException.class,()->service.submit(submission));
        verifyNoInteractions(catalog);
    }

    @Test void approvalRechecksSourceUsageEvenIfInitiallyNoRoutes() {
        var a=craft(1,7,120); var b=craft(2,7,130);
        when(crafts.require(1L)).thenReturn(a); when(crafts.require(2L)).thenReturn(b);
        var preview=service.preview(req("MERGE",List.of(1L,2L),List.of(2L),Map.of()));
        var change=new MesProCraftChangeDO();
        change.setChangeType("MERGE"); change.setAfterJson(JSON.toJSONString(preview)); change.setCandidateIdsJson("[]");
        var v=new MesProRouteVersionDO(); v.setId(5L);
        v.setRouteSnapshotJson("{\"configSnapshots\":{\"productionProcessConfigs\":[{\"craftId\":1}]}}");
        when(versions.selectActiveListWithExistingRoutes()).thenReturn(List.of(v));
        assertThrows(RuntimeException.class,()->service.verify(change));
        verifyNoInteractions(catalog);
    }
}
