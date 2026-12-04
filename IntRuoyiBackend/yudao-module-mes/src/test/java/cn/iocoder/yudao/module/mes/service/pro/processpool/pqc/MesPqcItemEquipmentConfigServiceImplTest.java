package cn.iocoder.yudao.module.mes.service.pro.processpool.pqc;

import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcItemEquipmentConfigMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcItemEquipmentNumberConfigMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.service.dv.machinery.MesDvMachineryService;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesPqcItemEquipmentConfigServiceImplTest {

    @Test
    void resetDeletesOnlyUnusedEquipmentInCurrentTenantAndPreservesSharedItemCodes() {
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(186L);
        try {
            when(regulationItemMapper.selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class)))
                    .thenReturn(List.of(item(99L, "SHARED", "其他规程仍在用")));
            service.deleteUnusedItemConfigs(List.of("OWNED", "SHARED", "OWNED"));
            var order = org.mockito.Mockito.inOrder(numberConfigMapper, configMapper);
            order.verify(numberConfigMapper).physicalDeleteByTenantIdAndItemCode(186L, "OWNED");
            order.verify(configMapper).physicalDeleteByTenantIdAndItemCode(186L, "OWNED");
            verify(numberConfigMapper, never()).physicalDeleteByTenantIdAndItemCode(186L, "SHARED");
            verify(configMapper, never()).physicalDeleteByTenantIdAndItemCode(186L, "SHARED");
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        }
    }

    @Test
    void emptyResetDoesNotDeleteAnyEquipment() {
        service.deleteUnusedItemConfigs(List.of());
        org.mockito.Mockito.verifyNoInteractions(regulationItemMapper, configMapper, numberConfigMapper);
    }

    @Mock
    private MesPqcItemEquipmentConfigMapper configMapper;
    @Mock
    private MesPqcItemEquipmentNumberConfigMapper numberConfigMapper;
    @Mock
    private MesQaInspectionRegulationItemMapper regulationItemMapper;
    @Mock
    private MesQaInspectionRegulationVersionMapper regulationVersionMapper;
    @Mock
    private MesQaInspectionRegulationMapper regulationMapper;
    @Mock
    private DccProjectCodeMapper dccProjectCodeMapper;
    @Mock
    private MesDvMachineryService machineryService;

    @InjectMocks
    private MesPqcItemEquipmentConfigServiceImpl service;

    @Test
    void loadConfigurableItemMapUsesCurrentDccVersionOnly() throws Exception {
        MesQaInspectionRegulationDO regulation = MesQaInspectionRegulationDO.builder()
                .id(1L).dccProjectCodeId(129L).build();
        MesQaInspectionRegulationVersionDO currentVersion = MesQaInspectionRegulationVersionDO.builder()
                .id(10L).regulationId(1L).lifecycleStatus("PUBLISHED").build();
        MesQaInspectionRegulationVersionDO historicalVersion = MesQaInspectionRegulationVersionDO.builder()
                .id(9L).regulationId(1L).lifecycleStatus("RETIRED").build();
        MesQaInspectionRegulationItemDO currentItem = item(10L, "PQC-IDI-001-I004", "无跳压");

        when(regulationMapper.selectByDccProjectCodeId(129L)).thenReturn(regulation);
        when(regulationVersionMapper.selectLatestDraftByRegulationId(1L)).thenReturn(null);
        when(regulationVersionMapper.selectLatestPublishedByRegulationId(1L)).thenReturn(currentVersion);
        when(regulationItemMapper.selectListByVersionId(10L)).thenReturn(List.of(currentItem));
        when(regulationVersionMapper.selectList(any(SFunction.class), any(Collection.class))).thenReturn(
                List.of(currentVersion, historicalVersion));
        when(regulationMapper.selectList(any(SFunction.class), any(Collection.class))).thenReturn(List.of(regulation));
        when(dccProjectCodeMapper.selectList(any(SFunction.class), any(Collection.class))).thenReturn(List.of(
                DccProjectCodeDO.builder().id(129L).projectName("按压式球囊扩充压力泵").build()));

        Method method = MesPqcItemEquipmentConfigServiceImpl.class
                .getDeclaredMethod("loadConfigurableItemMap", Long.class);
        method.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, ?> result = (Map<String, ?>) method.invoke(service, 129L);

        assertThat(result).containsOnlyKeys("PQC-IDI-001-I004");
    }

    @Test
    void listEnabledEquipmentOptionsUsesLockedRegulationVersionInsteadOfLatestDraft() {
        MesQaInspectionRegulationDO regulation = MesQaInspectionRegulationDO.builder()
                .id(1L).dccProjectCodeId(129L).build();
        MesQaInspectionRegulationVersionDO lockedPublishedVersion = MesQaInspectionRegulationVersionDO.builder()
                .id(10L).regulationId(1L).lifecycleStatus("PUBLISHED").build();
        MesQaInspectionRegulationItemDO lockedFinalItem = item(10L, "PQC-IDI-001-I017", "气密性末检");

        when(regulationVersionMapper.selectById(10L)).thenReturn(lockedPublishedVersion);
        when(regulationMapper.selectById(1L)).thenReturn(regulation);
        when(regulationItemMapper.selectListByVersionId(10L)).thenReturn(List.of(lockedFinalItem));
        when(dccProjectCodeMapper.selectList(any(SFunction.class), any(Collection.class))).thenReturn(List.of(
                DccProjectCodeDO.builder().id(129L).projectName("按压式球囊扩充压力泵").build()));

        Map<String, List<MesPqcItemEquipmentOption>> result =
                service.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(129L, 10L,
                        List.of("PQC-IDI-001-I017"));

        assertThat(result).isEmpty();
    }

    @Test
    void projectlessCommonItemsAreScopedToTheirLockedVersion() {
        when(regulationVersionMapper.selectById(10L)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(10L).regulationId(1L).lifecycleStatus("PUBLISHED").build());
        when(regulationMapper.selectById(1L)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(1L).ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)
                .regulationName("初包装通用规程").build());
        when(regulationItemMapper.selectListByVersionId(10L)).thenReturn(List.of(item(10L, "COMMON-001", "外观")));

        assertThat(service.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                null, 10L, List.of("COMMON-001"))).isEmpty();
        assertThatThrownBy(() -> service.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                null, 10L, List.of("OTHER-VERSION-ITEM")))
                .hasMessageContaining("projectMismatch");
        verify(dccProjectCodeMapper, never()).selectList(any(SFunction.class), any(Collection.class));
    }

    @Test
    void projectlessProductRegulationIsRejected() {
        when(regulationVersionMapper.selectById(10L)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(10L).regulationId(1L).build());
        when(regulationMapper.selectById(1L)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(1L).ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA).build());
        assertThatThrownBy(() -> service.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                null, 10L, List.of("PRODUCT-001"))).hasMessageContaining("dccProjectCodeId");
        verify(regulationItemMapper, never()).selectListByVersionId(any());
    }

    @Test
    void sameNameItemsCompareEquipmentWithoutItemIdentityAndRetainEachCode() {
        var subject = sameNameEquipmentService(false);
        var result = subject.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(null, 10L,
                List.of("A", "B"));
        assertThat(result.get("A")).containsExactly(equipment("A", "EQ-7"));
        assertThat(result.get("B")).containsExactly(equipment("B", "EQ-7"));
    }

    @Test
    void sameNameItemsRejectDifferentEquipmentNumbers() {
        var subject = sameNameEquipmentService(true);
        assertThatThrownBy(() -> subject.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                null, 10L, List.of("A", "B"))).hasMessageContaining("itemName.inconsistent");
    }

    private MesPqcItemEquipmentConfigServiceImpl sameNameEquipmentService(boolean inconsistent) {
        when(regulationVersionMapper.selectById(10L)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(10L).regulationId(1L).lifecycleStatus("PUBLISHED").build());
        when(regulationMapper.selectById(1L)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(1L).ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)
                .regulationName("同名设备回归通用规程").build());
        when(regulationItemMapper.selectListByVersionId(10L)).thenReturn(
                List.of(item(10L, "A", "同名检验"), item(10L, "B", "同名检验")));
        var subject = org.mockito.Mockito.spy(service);
        org.mockito.Mockito.doReturn(Map.of("A", List.of(equipment("A", "EQ-7")),
                "B", List.of(equipment("B", inconsistent ? "EQ-8" : "EQ-7"))))
                .when(subject).listEnabledEquipmentOptionsByItemCodes(any());
        return subject;
    }

    private static MesPqcItemEquipmentOption equipment(String code, String number) {
        return new MesPqcItemEquipmentOption(code, 7L, "DEVICE-7", "设备7", number, true, 1);
    }

    private static MesQaInspectionRegulationItemDO item(Long versionId, String code, String name) {
        return MesQaInspectionRegulationItemDO.builder()
                .id(versionId).regulationVersionId(versionId).itemCode(code).itemName(name)
                .inspectionMethod("检验").standardText("合格").samplingPlanText("1")
                .build();
    }

    @Test
    void commonVersionEquipmentUsesItsOwnVersionWithoutInventingAProject() {
        when(regulationVersionMapper.selectById(10L)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(10L).regulationId(1L).lifecycleStatus("PUBLISHED").build());
        when(regulationMapper.selectById(1L)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(1L).ownerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)
                .regulationName("初包装").build());
        when(regulationItemMapper.selectListByVersionId(10L)).thenReturn(List.of(item(10L, "COMMON-001", "外观")));

        assertThat(service.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(null, 10L,
                List.of("COMMON-001"))).isEmpty();
        assertThatThrownBy(() -> service.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(null, 10L,
                List.of("FOREIGN-001"))).isInstanceOf(cn.iocoder.yudao.framework.common.exception.ServiceException.class);
    }

    @Test
    void productVersionCannotOmitItsProjectIdentity() {
        when(regulationVersionMapper.selectById(10L)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(10L).regulationId(1L).build());
        when(regulationMapper.selectById(1L)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(1L).dccProjectCodeId(129L).build());
        assertThatThrownBy(() -> service.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(null, 10L,
                List.of("PQC-IDI-001-I017")))
                .isInstanceOf(cn.iocoder.yudao.framework.common.exception.ServiceException.class);
    }
    @Test
    void historicalVersionRejectsEquipmentWritesBeforePersistence() {
        when(regulationVersionMapper.selectById(9L)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(9L).regulationId(1L).lifecycleStatus("RETIRED").build());
        when(regulationMapper.selectById(1L)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(1L).dccProjectCodeId(129L).currentVersionId(10L).build());
        when(regulationItemMapper.selectListByVersionId(9L)).thenReturn(List.of());
        var request = new cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.pqc.vo.MesPqcItemEquipmentBatchConfigSaveReqVO();
        request.setDccProjectCodeId(129L);
        request.setRegulationVersionId(9L);
        request.setItemCodes(List.of("OLD"));
        assertThatThrownBy(() -> service.replaceItemConfigs(request))
                .hasMessageContaining("historicalVersionReadOnly");
        org.mockito.Mockito.verifyNoInteractions(configMapper, numberConfigMapper);
    }

    @Test
    void explicitPublishedVersionReadsAndWritesOwnCompleteGroupWithoutConsultingDraft() {
        when(regulationVersionMapper.selectById(303L)).thenReturn(MesQaInspectionRegulationVersionDO.builder()
                .id(303L).regulationId(1L).lifecycleStatus("PUBLISHED").build());
        when(regulationMapper.selectById(1L)).thenReturn(MesQaInspectionRegulationDO.builder()
                .id(1L).dccProjectCodeId(129L).currentVersionId(303L).build());
        when(regulationItemMapper.selectListByVersionId(303L)).thenReturn(
                List.of(item(303L, "D8-A", "尺寸"), item(303L, "D8-B", "尺寸")));
        when(dccProjectCodeMapper.selectList(any(SFunction.class), any(Collection.class))).thenReturn(
                List.of(DccProjectCodeDO.builder().id(129L).projectName("IDPR").build()));
        assertThat(service.getItemConfig(129L, 303L, List.of("D8-A", "D8-B"))).isNotNull();
        var request = new cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.pqc.vo.MesPqcItemEquipmentBatchConfigSaveReqVO();
        request.setDccProjectCodeId(129L); request.setRegulationVersionId(303L);
        request.setItemCodes(List.of("D8-A", "D8-B")); request.setItemNameSnapshot("尺寸");
        request.setEquipmentGroups(List.of());
        cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.setTenantId(186L);
        try {
            assertThat(service.replaceItemConfigs(request)).isNotNull();
        } finally {
            cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder.clear();
        }
        assertThatThrownBy(() -> service.getItemConfig(129L, 303L, List.of("D8-A")))
                .isInstanceOf(cn.iocoder.yudao.framework.common.exception.ServiceException.class);
        assertThatThrownBy(() -> service.getItemConfig(130L, 303L, List.of("D8-A", "D8-B")))
                .isInstanceOf(cn.iocoder.yudao.framework.common.exception.ServiceException.class);
        verify(configMapper).physicalDeleteByTenantIdAndItemCode(186L, "D8-A");
        verify(configMapper).physicalDeleteByTenantIdAndItemCode(186L, "D8-B");
        verify(numberConfigMapper).physicalDeleteByTenantIdAndItemCode(186L, "D8-A");
        verify(numberConfigMapper).physicalDeleteByTenantIdAndItemCode(186L, "D8-B");
        verify(configMapper, never()).physicalDeleteByTenantIdAndItemCode(186L, "D7-A");
        verify(regulationVersionMapper, never()).selectLatestDraftByRegulationId(any());
        verify(regulationItemMapper, never()).selectListByVersionId(298L);
    }

}
