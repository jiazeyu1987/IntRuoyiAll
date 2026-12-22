package cn.iocoder.yudao.module.mes.service.pro.route;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.MesProRouteCreateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.*;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.route.*;
import cn.iocoder.yudao.module.mes.service.pro.craft.MesProCraftService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class MesProRouteTreeServiceTest {
    @Test void treeKeepsPublishedFlowsUnderNestedDirectoriesWithoutTemplates() {
        var root = node(1, "GROUP", null);
        var nested = node(2, "GROUP", 1L);
        var flow = node(3, "FLOW", 2L);
        when(routes.selectList()).thenReturn(List.of(flow, nested, root));
        when(versions.selectActiveByRouteId(3L)).thenReturn(namedVersion(3L, "组装", "检验"));
        when(routeService.getProductCodesByRouteIds(List.of(3L))).thenReturn(Map.of(3L, "P001"));

        var rows = service.tree();
        assertEquals(3, rows.size());
        assertEquals(2L, rows.get(0).get("parentId"));
        assertEquals(1L, rows.get(1).get("parentId"));
        assertEquals(30L, rows.get(0).get("activeRouteVersionId"));
        assertEquals(List.of(101L, 102L), rows.get(0).get("processIds"));
        assertEquals("P001", rows.get(0).get("productCodes"));
        assertEquals(false, rows.get(0).get("missingTemplate"));
        assertEquals(true, rows.get(1).get("missingTemplate"));
        assertEquals(true, rows.get(2).get("missingTemplate"));
        rows.forEach(row -> assertNull(row.get("different")));
        verify(versions, never()).insert(any(MesProRouteVersionDO.class));
    }

    @Test void treeComparesOnlyPublishedStructuresAndExemptsUnassignedDirectory() {
        var group = node(1, "GROUP", null);
        var unassigned = node(2, "GROUP", null);
        unassigned.setCode(MesProRouteTreeService.UNASSIGNED_CODE);
        var nodes = List.of(node(3, "FLOW", 1L), node(4, "FLOW", 1L),
                node(5, "FLOW", 2L), node(6, "FLOW", 1L), group, unassigned);
        when(routes.selectList()).thenReturn(nodes);
        for (long id : List.of(1L, 3L, 5L))
            when(versions.selectActiveByRouteId(id)).thenReturn(namedVersion(id, "组装", "检验"));
        var changed = namedVersion(4L, "组装", "检验");
        changed.setRouteSnapshotJson(changed.getRouteSnapshotJson().replace("102", "103"));
        when(versions.selectActiveByRouteId(4L)).thenReturn(changed);

        var rows = service.tree();
        assertEquals(false, rows.get(0).get("different"));
        assertEquals(true, rows.get(1).get("different"));
        assertNull(rows.get(2).get("different"));
        assertNull(rows.get(3).get("different"));
        assertEquals(false, rows.get(4).get("missingTemplate"));
        assertEquals(false, rows.get(5).get("missingTemplate"));
        verify(versions, times(1)).selectActiveByRouteId(1L);
    }

    @Test void missingTemplateStillBlocksInheritanceSubgroupsAndMovingIntoDirectory() {
        var group = node(1, "GROUP", null);
        var flow = node(2, "FLOW", null);
        when(routes.selectList()).thenReturn(List.of(group, flow));
        when(versions.selectActiveByRouteId(2L)).thenReturn(namedVersion(2L, "组装", "检验"));
        for (Executable action : List.<Executable>of(
                () -> service.createInherited(1L, new MesProRouteCreateReqVO()),
                () -> service.createGroup("子目录", 1L, 2L),
                () -> service.movePreview(2L, 1L))) {
            var error = assertThrows(ServiceException.class, action);
            assertEquals("缺少已发布配置：1", error.getMessage());
        }
        verifyNoInteractions(routeService);
        verify(routes, never()).insert(any(MesProRouteDO.class));
    }

    @Test void treeRejectsMissingOrNonGroupParent() {
        var flow = node(1, "FLOW", 2L);
        var parent = node(2, "FLOW", null);
        when(routes.selectList()).thenReturn(List.of(flow)).thenReturn(List.of(flow, parent));
        for (int i = 0; i < 2; i++) {
            var error = assertThrows(ServiceException.class, service::tree);
            assertTrue(error.getMessage().contains("上级工艺目录"));
        }
    }

    @Test void movePreviewUsesFrozenProductionNamesInGraphOrder() {
        node(1,"FLOW",null); node(2,"GROUP",null);
        when(versions.selectActiveByRouteId(1L)).thenReturn(namedVersion(1L, "组装", "检验"));
        when(versions.selectActiveByRouteId(2L)).thenReturn(namedVersion(2L, "目标组装", "目标检验"));
        var preview = service.movePreview(1L, 2L);
        assertEquals(List.of("组装", "检验"), preview.get("currentProcesses"));
        assertEquals(List.of("目标组装", "目标检验"), preview.get("expectedProcesses"));
    }
    @Test void movePreviewRejectsMissingNamesAndMismatchedProductionIdentity() {
        node(1,"FLOW",null);
        for (String mutation : List.of("missing", "identity", "duplicate")) {
            var version = namedVersion(1L, "组装", "检验");
            var root = com.alibaba.fastjson.JSON.parseObject(version.getRouteSnapshotJson());
            var configs = root.getJSONObject("configSnapshots").getJSONArray("productionProcessConfigs");
            if (mutation.equals("missing")) configs.getJSONObject(0).remove("processName");
            if (mutation.equals("identity")) configs.getJSONObject(0).put("processId", 999);
            if (mutation.equals("duplicate")) configs.add(configs.getJSONObject(0));
            version.setRouteSnapshotJson(root.toJSONString());
            when(versions.selectActiveByRouteId(1L)).thenReturn(version);
            assertThrows(RuntimeException.class, () -> service.movePreview(1L, null));
        }
    }
    private MesProRouteVersionDO namedVersion(long id, String first, String second) {
        // 拓扑不保存名称，生产配置数组顺序也不能替代拓扑 sort。
        String json = """
                {"configSnapshots":{"flowGraph":{"nodes":[
                  {"routeProcessId":12,"processId":102,"sort":2,"processName":"过期名称"},
                  {"routeProcessId":11,"processId":101,"sort":1}]},
                  "productionProcessConfigs":[
                  {"routeProcessId":12,"processId":102,"processName":"%s"},
                  {"routeProcessId":11,"processId":101,"processName":"%s"}]}}
                """.formatted(second, first);
        return MesProRouteVersionDO.builder().id(id * 10).routeId(id).routeSnapshotJson(json).build();
    }
    @Test void incompleteTemplateCannotCreateAnUneditableDirectory() {
        when(versions.selectActiveByRouteId(1L)).thenReturn(MesProRouteVersionDO.builder()
                .id(10L).routeId(1L).routeSnapshotJson("{\"routeId\":1,\"routeCode\":\"R1\",\"routeName\":\"模板\",\"configSnapshots\":{\"flowGraph\":{\"nodes\":[]}}}").build());
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.createGroup("新目录", null, 1L));
        assertTrue(error.getMessage().contains("初始工艺模板（流程 1）快照不完整"), error::toString);
        verify(routes, never()).insert(any(MesProRouteDO.class));
        verify(versions, never()).insert(any(MesProRouteVersionDO.class));
    }
    private MesProRouteTreeService service;
    private MesProRouteMapper routes;
    private MesProRouteVersionMapper versions;
    private MesProRouteService routeService;
    private MesProCraftService crafts;
    @BeforeEach void setup() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(new org.apache.ibatis.session.Configuration(), ""), MesProRouteDO.class);
        service = new MesProRouteTreeService(); routes = mock(MesProRouteMapper.class);
        versions = mock(MesProRouteVersionMapper.class); routeService = mock(MesProRouteService.class);
        crafts = mock(MesProCraftService.class);
        ObjectProvider<MesProCraftService> cp = mock(ObjectProvider.class);
        ObjectProvider<MesProRouteService> rp = mock(ObjectProvider.class);
        when(cp.getObject()).thenReturn(crafts); when(rp.getObject()).thenReturn(routeService);
        ReflectionTestUtils.setField(service,"routes",routes); ReflectionTestUtils.setField(service,"versions",versions);
        ReflectionTestUtils.setField(service,"crafts",cp); ReflectionTestUtils.setField(service,"routeService",rp);
        when(routes.updateById(any(MesProRouteDO.class))).thenReturn(1);
    }
    private MesProRouteDO node(long id, String type, Long parent) {
        var node = MesProRouteDO.builder().id(id).nodeType(type).parentId(parent).name("节点"+id).code("R"+id).build();
        when(routes.selectById(id)).thenReturn(node); return node;
    }
    @Test void parsedRouteCreatesPureDirectoryAndDoesNotCopyConfiguration() {
        node(1,"FLOW",null);
        when(routes.insert(any(MesProRouteDO.class))).thenAnswer(call -> {
            MesProRouteDO group = call.getArgument(0); group.setId(2L);
            assertEquals("GROUP-UNASSIGNED",group.getCode()); assertEquals("待分配",group.getName());
            assertEquals("GROUP",group.getNodeType()); when(routes.selectById(2L)).thenReturn(group); return 1;
        });
        service.assignParsedRoute(1L);
        verify(routes).updateById(argThat((MesProRouteDO r) -> r.getId()==1L && r.getParentId()==2L));
        verify(versions,never()).insert(any(MesProRouteVersionDO.class));
        verify(crafts).lockCatalog();
    }
    @Test void renamedUnassignedDirectoryIsReusedByCode() {
        node(1,"FLOW",null); var group=node(2,"GROUP",null); group.setName("收纳箱");group.setCode("GROUP-UNASSIGNED");
        when(routes.selectByCode("GROUP-UNASSIGNED")).thenReturn(group);
        service.assignParsedRoute(1L);
        verify(routes,never()).insert(any(MesProRouteDO.class));
        verify(routes).updateById(argThat((MesProRouteDO r) -> r.getParentId()==2L));
    }
    @Test void renameTrimsNameAndRejectsDuplicateOrBlank() {
        node(2,"GROUP",null); service.renameGroup(2L," 新目录 ");
        verify(routes).updateById(argThat((MesProRouteDO r) -> "新目录".equals(r.getName())));
        var duplicate = node(3,"GROUP",null);
        when(routes.selectByName("重复")).thenReturn(duplicate);
        assertThrows(RuntimeException.class,()->service.renameGroup(2L,"重复"));
        assertThrows(RuntimeException.class,()->service.renameGroup(2L," "));
        node(4,"FLOW",null); assertThrows(RuntimeException.class,()->service.renameGroup(4L,"流程"));
    }
    @Test void onlyDirectoryWithoutAnyChildrenCanBeDeleted() {
        var group=node(2,"GROUP",null); var emptyChild=node(3,"GROUP",2L);
        when(routes.selectList()).thenReturn(List.of(group,emptyChild));
        assertThrows(RuntimeException.class,()->service.deleteGroup(2L));
        verify(routeService,never()).deleteRoute(anyLong());
        when(routes.selectList()).thenReturn(List.of(group)); service.deleteGroup(2L);
        verify(routeService).deleteRoute(2L);
    }
    @Test void movingIntoUnassignedDirectoryDoesNotRequireTemplateOrChangeConfiguration() {
        node(1,"FLOW",null); var group=node(2,"GROUP",null); group.setCode("GROUP-UNASSIGNED");
        var active=MesProRouteVersionDO.builder().id(10L).routeId(1L).routeSnapshotSha256("hash")
                .routeSnapshotJson("{\"configSnapshots\":{\"flowGraph\":{\"nodes\":[]}}}").build();
        when(versions.selectActiveByRouteId(1L)).thenReturn(active);
        var preview=service.movePreview(1L,2L); assertEquals(false,preview.get("different"));
        service.move(1L,2L,(String)preview.get("fingerprint"),false);
        verify(routes).update(isNull(),any(com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper.class));
        verify(versions,never()).updateById(any(MesProRouteVersionDO.class));
    }
    @Test void publishingGroupCannotRestoreItsOldSnapshotName() {
        var group=node(2,"GROUP",null);group.setName("新目录名");
        var projection=new MesProRouteVersionPublishProjectionServiceImpl();
        ReflectionTestUtils.setField(projection,"routeMapper",routes);
        var snapshot=com.alibaba.fastjson.JSON.parseObject("{\"routeName\":\"旧名称\",\"routeCode\":\"G2\",\"status\":1}");
        ReflectionTestUtils.invokeMethod(projection,"updateRoute",2L,snapshot);
        verify(routes).updateById(argThat((MesProRouteDO r) -> "新目录名".equals(r.getName())));
    }
}
