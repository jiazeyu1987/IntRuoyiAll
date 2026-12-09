package cn.iocoder.yudao.module.mes.service.pro.craft;

import cn.iocoder.yudao.module.mes.controller.admin.pro.craft.vo.MesCraftRegroupReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.dv.machinery.MesDvMachineryProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.craft.*;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.process.MesProProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.dv.machinery.MesDvMachineryProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.craft.MesProCraftMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.process.MesProProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.*;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteProcessService;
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
class MesProcessRegroupServiceTest {
    @Mock MesProCraftService crafts;
    @Mock MesProSharedChangeService shared;
    @Mock MesProRouteVersionMapper versions;
    @Mock MesProRouteProcessService routeProcesses;
    @Mock MesDvMachineryProcessMapper capacities;
    @Mock MesProCraftMapper craftMapper;
    @Mock MesProProcessMapper processes;
    @Mock MesProRouteProcessMapper routeSteps;
    @InjectMocks MesProcessRegroupService service;

    void process(long id, int status) {
        var data = new JSONObject();
        data.put("id",id); data.put("status",status); data.put("code","GX-"+id); data.put("name","工序"+id);
        when(shared.readSource("PROCESS",id)).thenReturn(data);
    }
    MesProCraftDO craft(long id, long from, int temp) {
        MesProCraftDO c = new MesProCraftDO();
        c.setId(id); c.setProcessId(from); c.setCode("GY-"+id); c.setName("热封"+temp);
        c.setParametersJson("[{\"parameterCode\":\"T\",\"parameterName\":\"温度\",\"valueType\":\"INTEGER\",\"standardText\":\"热封\",\"defaultValue\":"+temp+"}]");
        c.setFingerprint(rowFingerprint(c.getName(),from,JSON.parseArray(c.getParametersJson())));
        return c;
    }
    MesProRouteVersionDO route(long version,long from,MesProCraftDO craft) {
        var root = JSON.parseObject("{\"configSnapshots\":{\"flowGraph\":{\"nodes\":[{\"routeProcessId\":41,\"sopFileUrl\":\"original\"}]},\"productionProcessConfigs\":[{\"routeProcessId\":41,\"formBindings\":[{\"formId\":19}]}],\"batchRecordUseConfigs\":[{\"reportId\":52}]}}");
        root.put("routeName","路线"+version);
        var config = MesSharedRouteSnapshotChange.configurations(root).get(0);
        config.put("processId",from);
        config.put("deviceSelectionGroups",JSON.parseArray("[{\"deviceIds\":[8]}]"));
        bindAll(config,List.of(new Binding(craft.getId(),craft.getCode(),JSON.parseArray(craft.getParametersJson()),List.of(8L))));
        MesSharedRouteSnapshotChange.nodes(root).get(0).put("processId",from);
        var result = new MesProRouteVersionDO();
        result.setId(version); result.setRouteId(version); result.setVersionNo("V1");
        result.setRouteSnapshotJson(root.toJSONString()); result.setRouteSnapshotSha256("v"+version);
        return result;
    }
    MesCraftRegroupReqVO request(String mode,List<Long> from,List<Long> to,Map<String,Long> assign) {
        return new MesCraftRegroupReqVO(mode,from,to,assign,"主数据纠错",UUID.randomUUID(),null);
    }
    MesProCraftChangeDO change(JSONObject proposal) {
        var c = new MesProCraftChangeDO();
        c.setChangeType("PROCESS_"+proposal.getJSONObject("input").getString("mode"));
        c.setAfterJson(proposal.toJSONString()); c.setCandidateIdsJson("[]");
        return c;
    }
    @Test void mergeKeepsDistinctStandardsDevicesSopAndBothFormReferences() {
        process(1,0); process(2,0); process(3,0);
        var first = craft(11,1,120); var second = craft(12,2,140);
        when(crafts.list(1L)).thenReturn(List.of(first));
        when(crafts.list(2L)).thenReturn(List.of(second));
        var routes = List.of(route(31,1,first),route(32,2,second));
        when(versions.selectActiveListWithExistingRoutes()).thenReturn(routes);
        var proposal = service.preview(request("MERGE",List.of(1L,2L),List.of(3L),Map.of()));
        assertTrue(proposal.getJSONArray("blockers").isEmpty());
        for (int i=0;i<routes.size();i++) {
            var route=routes.get(i);
            var root=JSON.parseObject(route.getRouteSnapshotJson());
            MesProcessRegroupService.rewrite(root,route.getId(),proposal);
            var node=MesSharedRouteSnapshotChange.nodes(root).get(0);
            assertEquals(3,node.getIntValue("processId"));
            assertEquals("original",node.getString("sopFileUrl"));
            var cfg=MesSharedRouteSnapshotChange.configurations(root).get(0);
            var craft=List.of(first,second).get(i);
            assertEquals(craft.getId(),cfg.getLong("craftId"));
            assertEquals(fingerprint(3L,JSON.parseArray(craft.getParametersJson())),cfg.getString("craftFingerprint"));
            assertEquals(List.of(8L),cfg.getJSONArray("craftDeviceIds").toJavaList(Long.class));
            assertEquals(i==0 ? 120 : 140,cfg.getJSONArray("parameterRules").getJSONObject(0).getIntValue("defaultValue"));
            assertEquals(19,cfg.getJSONArray("formBindings").getJSONObject(0).getIntValue("formId"));
            assertEquals(52,root.getJSONObject("configSnapshots").getJSONArray("batchRecordUseConfigs").getJSONObject(0).getIntValue("reportId"));
        }
    }
    @Test void splitRequiresEveryAssignmentAndConsistentCraftOwner() {
        process(1,0); process(2,0);
        var c = craft(11,1,120);
        when(crafts.list(1L)).thenReturn(List.of(c));
        when(versions.selectActiveListWithExistingRoutes()).thenReturn(List.of(route(31,1,c)));
        var incomplete=service.preview(request("SPLIT",List.of(1L),List.of(1L,2L),Map.of()));
        assertFalse(incomplete.getBooleanValue("complete"));
        var wrong=service.preview(request("SPLIT",List.of(1L),List.of(1L,2L),Map.of("craft:11",1L,"route:31:41",2L)));
        assertFalse(wrong.getJSONArray("blockers").isEmpty());
        var ready=service.preview(request("SPLIT",List.of(1L),List.of(1L,2L),Map.of("craft:11",2L,"route:31:41",2L)));
        assertTrue(ready.getBooleanValue("complete"));
        assertTrue(ready.getJSONArray("blockers").isEmpty());
    }
    @Test void approvalReactivatesPreviouslyRetiredTargetAndMovesCapacityAndCraft() {
        process(1,0); process(2,1);
        var previous = new MesProCraftChangeDO();
        previous.setChangeType("PROCESS_MERGE"); previous.setStatus("APPLIED");
        previous.setAfterJson("{\"input\":{\"sourceIds\":[1,2],\"targetIds\":[1]}}");
        when(crafts.changes()).thenReturn(List.of(previous));
        var c = craft(11,1,120);
        when(crafts.list(1L)).thenReturn(List.of(c));
        when(routeProcesses.getProcessIdentityMap(anyCollection())).thenReturn(Map.of(1L,1L,2L,2L,91L,1L));
        var cap=MesDvMachineryProcessDO.builder().id(9L).machineryId(4L).processId(91L).build();
        when(capacities.selectListByProcessIds(anyCollection())).thenReturn(List.of(cap));
        when(capacities.lockByProcessIds(anyCollection())).thenReturn(List.of(cap));
        var p=service.preview(request("SPLIT",List.of(1L),List.of(1L,2L),Map.of("craft:11",2L,"capacity:9",2L)));
        when(crafts.require(11L)).thenReturn(c);
        when(craftMapper.updateById(any(MesProCraftDO.class))).thenReturn(1);
        when(processes.updateById(any(MesProProcessDO.class))).thenReturn(1);
        when(capacities.updateById(any(MesDvMachineryProcessDO.class))).thenReturn(1);
        service.verifyAndApply(change(p));
        assertEquals(2L,c.getProcessId());
        assertEquals(rowFingerprint(c.getName(),2L,JSON.parseArray(c.getParametersJson())),c.getFingerprint());
        verify(processes).updateById(ArgumentMatchers.<MesProProcessDO>argThat(v -> v.getId()==2L && v.getStatus()==0));
        verify(capacities).updateById(ArgumentMatchers.<MesDvMachineryProcessDO>argThat(v -> v.getId()==9L && v.getProcessId()==2L));
    }
    @Test void repeatedSubmissionReturnsSameChangeAndDifferentReasonIsRejected() {
        process(1,0); process(2,0);
        var draft=request("MERGE",List.of(1L,2L),List.of(2L),Map.of());
        var preview=service.preview(draft);
        var submit=new MesCraftRegroupReqVO(draft.mode(),draft.sourceIds(),draft.targetIds(),draft.assignments(),
                draft.reason(),draft.requestId(),preview.getString("impactToken"));
        var previous=change(preview);
        previous.setStatus("PENDING"); previous.setId(33L);
        when(crafts.changes()).thenReturn(List.of(previous));
        assertSame(previous,service.submit(submit));
        var different=new MesCraftRegroupReqVO(submit.mode(),submit.sourceIds(),submit.targetIds(),submit.assignments(),
                "不同原因",submit.requestId(),submit.impactToken());
        assertThrows(RuntimeException.class,()->service.submit(different));
        verify(crafts,never()).submitGrouped(anyString(),anyString(),any(),anyString(),anyList(),any());
    }

    @Test void duplicateMachineCapacitiesCannotBeSummedByMerge() {
        process(1,0); process(2,0);
        when(routeProcesses.getProcessIdentityMap(anyCollection())).thenReturn(Map.of(1L,1L,2L,2L));
        var source=MesDvMachineryProcessDO.builder().id(9L).machineryId(4L).machineryCode("D4").processId(1L).build();
        var target=MesDvMachineryProcessDO.builder().id(10L).machineryId(4L).machineryCode("D4").processId(2L).build();
        when(capacities.selectListByProcessIds(anyCollection())).thenReturn(List.of(source,target));
        var p=service.preview(request("MERGE",List.of(1L,2L),List.of(2L),Map.of()));
        assertTrue(p.getJSONArray("blockers").getString(0).contains("D4"));
    }

    @Test void approvalRejectsNewCraftBeforeRetiringAnySource() {
        process(1,0); process(2,0);
        var p=service.preview(request("MERGE",List.of(1L,2L),List.of(2L),Map.of()));
        when(crafts.list(1L)).thenReturn(List.of(craft(11,1,120)));
        assertThrows(RuntimeException.class,()->service.verifyAndApply(change(p)));
        verifyNoInteractions(processes,craftMapper);
    }
    @Test void mergingTwoStepsOnOneRouteIsBlocked() {
        process(1,0); process(2,0);
        var c=craft(11,1,120);
        when(crafts.list(1L)).thenReturn(List.of(c));
        var route=route(31,1,c);
        var root=JSON.parseObject(route.getRouteSnapshotJson());
        root.getJSONObject("configSnapshots").getJSONObject("flowGraph").getJSONArray("nodes")
                .add(JSON.parseObject("{\"processId\":2,\"routeProcessId\":42}"));
        route.setRouteSnapshotJson(root.toJSONString());
        when(versions.selectActiveListWithExistingRoutes()).thenReturn(List.of(route));
        var p=service.preview(request("MERGE",List.of(1L,2L),List.of(2L),Map.of()));
        assertTrue(p.getJSONArray("blockers").getString(0).contains("重复"));
    }
}
