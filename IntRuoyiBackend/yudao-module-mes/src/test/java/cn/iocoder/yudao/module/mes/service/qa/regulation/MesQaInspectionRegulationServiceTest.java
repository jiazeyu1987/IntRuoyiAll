package cn.iocoder.yudao.module.mes.service.qa.regulation;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.DccProjectCodeMapper;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationProjectStatusRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationPublishedVersionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationSaveReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaInspectionRegulationVersionOptionRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationBindReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationSetRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationSetVersionSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationSetDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationProductBindingDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationSetVersionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationSetVersionMemberDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemEquipmentDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationItemDO;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemEquipmentMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationProcessDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaInspectionRegulationVersionDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcInspectionTaskMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationProductBindingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationSetMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationSetVersionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaCommonRegulationSetVersionMemberMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationItemMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationProcessMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.qa.regulation.MesQaInspectionRegulationVersionMapper;
import cn.iocoder.yudao.module.mes.service.dv.machinery.MesDvMachineryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_ITEM_INVALID;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_RESET_REFERENCED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_VERSION_IMMUTABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_VERSION_NOT_PUBLISHED;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_COMMON_REGULATION_SET_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesQaInspectionRegulationServiceTest {

    @Mock
    private cn.iocoder.yudao.module.mes.service.audit.MesVersionOperateLogService versionOperateLogService;

    private static final Long DCC_PROJECT_ID = 147L;
    private static final Long REGULATION_ID = 61L;
    private static final Long VERSION_ID = 62L;
    private static final Long QA_PROCESS_ID = 63L;

    @Mock
    private DccProjectCodeMapper dccProjectCodeMapper;
    @Mock
    private MesQaInspectionRegulationMapper regulationMapper;
    @Mock
    private MesQaInspectionRegulationVersionMapper versionMapper;
    @Mock
    private MesQaInspectionRegulationProcessMapper processMapper;
    @Mock
    private MesQaInspectionRegulationItemMapper itemMapper;
    @Mock
    private MesQaInspectionRegulationItemEquipmentMapper itemEquipmentMapper;
    @Mock
    private MesDvMachineryService machineryService;
    @Mock
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock
    private MesPqcInspectionTaskMapper pqcInspectionTaskMapper;
    @Mock
    private MesQaCommonRegulationProductBindingMapper commonRegulationProductBindingMapper;
    @Mock
    private MesQaCommonRegulationSetMapper commonRegulationSetMapper;
    @Mock
    private MesQaCommonRegulationSetVersionMapper commonRegulationSetVersionMapper;
    @Mock
    private MesQaCommonRegulationSetVersionMemberMapper commonRegulationSetVersionMemberMapper;

    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.pqc.MesPqcProcessInspectionAggregateDetailMapper aggregateDetailMapper;

    private MesQaInspectionRegulationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new MesQaInspectionRegulationServiceImpl(dccProjectCodeMapper, regulationMapper,
                versionMapper, processMapper, itemMapper,
                itemEquipmentMapper,
                activeOrderMapper, pqcInspectionTaskMapper, commonRegulationProductBindingMapper,
                commonRegulationSetMapper, commonRegulationSetVersionMapper,
                commonRegulationSetVersionMemberMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "equipmentConfigService",
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service, "aggregateDetailMapper", aggregateDetailMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "versionOperateLogService", versionOperateLogService);
        lenient().when(regulationMapper.selectByIdForUpdate(REGULATION_ID)).thenReturn(publishedRegulation());
        lenient().when(versionMapper.selectByIdForUpdate(any(Long.class)))
                .thenAnswer(call -> versionMapper.selectById(call.<Long>getArgument(0)));
        lenient().when(versionMapper.update(any(MesQaInspectionRegulationVersionDO.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);
        lenient().when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID))
                .thenReturn(publishedVersion());
    }

    @Test
    void parserCannotReplaceRegulationFile() {
        var req = validRequest();
        req.setRegulationFile(new cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.MesVersionFile("81", "B.ods"));
        var parser = new MesSimplePqcPublishService(service,
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService.class),
                org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.dv.machinery.MesDvMachineryMapper.class),
                regulationMapper);
        var exception = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> parser.publish(req));
        assertTrue(exception.getMessage().contains("请在检验规程中维护规程文件"));
    }

    @Test
    void inheritsOnlyDirectSourceAndPreservesExplicitRemoval() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID, "MES_QA")).thenReturn(publishedRegulation());
        doAnswer(call -> {
            call.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(820L);
            return 1;
        }).when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(call -> {
            call.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID);
            return 1;
        }).when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));
        for (String id : java.util.List.of("312", "")) {
            var source = publishedVersion();
            var json = com.alibaba.fastjson.JSON.parseObject(source.getSnapshotJson());
            json.put("regulationFile", java.util.Map.of("fileId", id));
            source.setSnapshotJson(json.toJSONString());
            when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID)).thenReturn(source);
            var req = validRequest();
            service.saveDraft(req);
            assertEquals(id, req.getRegulationFile().getFileId());
            assertEquals(VERSION_ID, req.getFileSourceVersionId());
        }
    }

    @Test
    void staleFileSourceCannotReplaceNewPublication() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID, "MES_QA")).thenReturn(publishedRegulation());
        var req = validRequest();
        req.setFileSourceVersionId(VERSION_ID - 1);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class, () -> service.saveDraft(req));
        verify(versionMapper, never()).insert(any(MesQaInspectionRegulationVersionDO.class));
    }

    @Test
    void commonEditorRestoresDraftWithoutChangingCurrentPublishedVersion() {
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON));
        when(versionMapper.selectLatestDraftByRegulationId(REGULATION_ID))
                .thenReturn(publishedVersion().setLifecycleStatus("DRAFT").setDraftRevision(4L));
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(item("FIRST", 5, null)));

        var result = service.getCommonRegulationEditorVersion(REGULATION_ID, null);

        assertEquals("DRAFT", result.getLifecycleStatus());
        assertEquals(4L, result.getDraftRevision());
        verify(regulationMapper, never()).updateById(any(MesQaInspectionRegulationDO.class));
        verify(versionMapper, never()).selectLatestPublishedByRegulationId(REGULATION_ID);
    }

    @Test
    void commonEditorLoadsPublishedWhenNoDraftExists() {
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON));
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(item("FIRST", 5, null)));
        assertEquals("PUBLISHED", service.getCommonRegulationEditorVersion(REGULATION_ID, null).getLifecycleStatus());
    }

    @Test
    void commonEditorRejectsProductQaAndVersionFromAnotherRegulation() {
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation());
        assertThrows(ServiceException.class, () -> service.listCommonRegulationVersions(REGULATION_ID));
        verifyNoInteractions(versionMapper);
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON));
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion().setRegulationId(999L));
        assertThrows(ServiceException.class, () -> service.getCommonRegulationEditorVersion(REGULATION_ID, VERSION_ID));
        verifyNoInteractions(processMapper, itemMapper);
    }

    @Test
    void commonEditorListsDraftAndHistoryWithSeparateCurrentPublishedMarker() {
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON));
        when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(List.of(
                publishedVersion().setId(90L).setLifecycleStatus("DRAFT"), publishedVersion(),
                publishedVersion().setId(91L).setLifecycleStatus("RETIRED")));
        var result = service.listCommonRegulationVersions(REGULATION_ID);
        assertEquals(3, result.size());
        assertEquals(List.of(false, true, false), result.stream().map(v -> v.getCurrentPublished()).toList());
    }

    @Test
    void deleteLastUnreferencedCommonVersionLogicallyDeletesOnlyItsTree() {
        prepareCommonDeletion(List.of());
        service.deleteCommonRegulationVersion(VERSION_ID);
        verify(itemEquipmentMapper).deleteByVersionIds(List.of(VERSION_ID));
        verify(itemMapper).deleteByVersionIds(List.of(VERSION_ID));
        verify(processMapper).deleteByVersionIds(List.of(VERSION_ID));
        verify(versionMapper).deleteById(VERSION_ID);
        verify(regulationMapper).deleteById(REGULATION_ID);
        verify(versionMapper, never()).updateById(any(MesQaInspectionRegulationVersionDO.class));
        verifyNoInteractions(dccProjectCodeMapper);
    }

    @Test
    void deletingHistoricalVersionKeepsCurrentVersionAndParent() {
        var current = publishedVersion().setId(999L);
        prepareCommonDeletion(List.of(current));
        var parent = publishedRegulation().setOwnerModule("MES_QA_COMMON").setCurrentVersionId(999L);
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(parent);
        when(regulationMapper.selectByIdForUpdate(REGULATION_ID)).thenReturn(parent);
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion().setLifecycleStatus("RETIRED"));
        service.deleteCommonRegulationVersion(VERSION_ID);
        verify(versionMapper).deleteById(VERSION_ID);
        verify(regulationMapper, never()).deleteById(any(Long.class));
        verify(regulationMapper, never()).update(any(), any());
        verify(versionMapper, never()).updateById(any(MesQaInspectionRegulationVersionDO.class));
    }

    @Test
    void deletingCurrentVersionDoesNotRepublishHistoricalVersion() {
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(
                new org.apache.ibatis.builder.MapperBuilderAssistant(
                        new com.baomidou.mybatisplus.core.MybatisConfiguration(), "common-delete"),
                MesQaInspectionRegulationDO.class);
        prepareCommonDeletion(List.of(publishedVersion().setId(60L).setLifecycleStatus("RETIRED")));
        service.deleteCommonRegulationVersion(VERSION_ID);
        var change = ArgumentCaptor.forClass(com.baomidou.mybatisplus.core.conditions.Wrapper.class);
        verify(regulationMapper).update(org.mockito.ArgumentMatchers.isNull(), change.capture());
        var wrapper = (com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<?>) change.getValue();
        assertTrue(wrapper.getSqlSet().contains("current_version_id"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(null));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("RETIRED"));
        verify(versionMapper, never()).updateById(any(MesQaInspectionRegulationVersionDO.class));
        verify(regulationMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void referencedCommonVersionCannotBeDeleted() {
        prepareCommonDeletion(List.of());
        when(commonRegulationSetVersionMemberMapper.selectCount(any())).thenReturn(1L);
        assertTrue(assertThrows(ServiceException.class,
                () -> service.deleteCommonRegulationVersion(VERSION_ID)).getMessage().contains("规程套引用"));
        verify(versionMapper, never()).deleteById(any(Long.class));
        verifyNoInteractions(processMapper, itemMapper, itemEquipmentMapper);
    }

    @Test
    void disabledProductBindingHistoryAlsoPreventsDeletion() {
        prepareCommonDeletion(List.of());
        when(commonRegulationProductBindingMapper.selectCount(any())).thenReturn(1L);
        assertTrue(assertThrows(ServiceException.class,
                () -> service.deleteCommonRegulationVersion(VERSION_ID)).getMessage().contains("产品绑定"));
        verify(versionMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void inspectionTaskPreventsDeletion() {
        prepareCommonDeletion(List.of());
        when(pqcInspectionTaskMapper.selectCountByRegulationVersionIds(List.of(VERSION_ID))).thenReturn(1L);
        assertTrue(assertThrows(ServiceException.class,
                () -> service.deleteCommonRegulationVersion(VERSION_ID)).getMessage().contains("检验任务"));
        verify(versionMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void inspectionAggregateHistoryPreventsDeletionEvenWithoutATask() {
        prepareCommonDeletion(List.of());
        when(aggregateDetailMapper.selectCount(any())).thenReturn(1L);
        assertTrue(assertThrows(ServiceException.class,
                () -> service.deleteCommonRegulationVersion(VERSION_ID)).getMessage().contains("检验汇总"));
        verify(versionMapper, never()).deleteById(any(Long.class));
        verifyNoInteractions(processMapper, itemMapper, itemEquipmentMapper);
    }

    @Test
    void pqcVersionCannotBeDeletedThroughCommonEndpoint() {
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation());
        assertThrows(ServiceException.class, () -> service.deleteCommonRegulationVersion(VERSION_ID));
        verify(versionMapper, never()).deleteById(any(Long.class));
    }

    @Test
    void missingOrOtherTenantVersionCannotBeDeleted() {
        assertThrows(ServiceException.class, () -> service.deleteCommonRegulationVersion(999L));
        verifyNoInteractions(regulationMapper, processMapper, itemMapper, itemEquipmentMapper);
        verify(versionMapper, never()).deleteById(any(Long.class));
    }

    private void prepareCommonDeletion(List<MesQaInspectionRegulationVersionDO> remaining) {
        var parent = publishedRegulation().setOwnerModule("MES_QA_COMMON");
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(parent);
        when(regulationMapper.selectByIdForUpdate(REGULATION_ID)).thenReturn(parent);
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion());
        lenient().when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(remaining);
    }

    @Test
    void commonCodeCollisionFailsWithAnActionableMessageWithoutSelectingOne() {
        var mapper = org.mockito.Mockito.mock(MesQaInspectionRegulationMapper.class,
                org.mockito.Mockito.CALLS_REAL_METHODS);
        org.mockito.Mockito.doReturn(List.of(publishedRegulation().setId(72L),
                publishedRegulation().setId(76L))).when(mapper).selectList(
                        org.mockito.ArgumentMatchers.<com.baomidou.mybatisplus.core.conditions.Wrapper<MesQaInspectionRegulationDO>>any());
        var failure = assertThrows(ServiceException.class, () -> mapper.selectCommonByCode("PQC-MECR-001"));
        assertTrue(failure.getMessage().contains("重复记录"));
        assertTrue(failure.getMessage().contains("72"));
        assertTrue(failure.getMessage().contains("76"));
    }

    @Test
    void commonPublicationFreezesItsOwnDocumentWithoutProject() {
        var request = validRequest().setDccProjectCodeId(null).setOwnerModule("MES_QA_COMMON");
        var file = new cn.iocoder.yudao.module.mes.controller.admin.pro.route.vo.MesVersionFile("888", "通用.ods");
        request.setRegulationFile(file);
        var files = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.route.MesVersionFileService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "versionFiles", files);
        when(files.bind("common", file, null)).thenReturn(file);
        when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID)).thenReturn(null);
        doAnswer(call -> { call.<MesQaInspectionRegulationDO>getArgument(0).setId(REGULATION_ID); return 1; })
                .when(regulationMapper).insert(any(MesQaInspectionRegulationDO.class));
        prepareCommonPublication();
        var result = service.publish(request);
        assertEquals(file, result.getRegulationFile());
        assertEquals(result.getPublishedVersionId(), result.getFileSourceVersionId());
        assertNull(result.getDccProjectCodeId());
        verifyNoInteractions(dccProjectCodeMapper, commonRegulationProductBindingMapper);
    }

    @Test
    void publishCommonWithoutProjectPersistsIndependentRegulation() {
        var request = validRequest().setDccProjectCodeId(null).setOwnerModule("MES_QA_COMMON");
        doAnswer(call -> { call.<MesQaInspectionRegulationDO>getArgument(0).setId(REGULATION_ID); return 1; })
                .when(regulationMapper).insert(any(MesQaInspectionRegulationDO.class));
        prepareCommonPublication();

        var result = service.publish(request);

        assertNull(result.getDccProjectCodeId());
        assertEquals("PUBLISHED", result.getLifecycleStatus());
        verify(versionOperateLogService).qa(org.mockito.ArgumentMatchers.eq("发布"), any(), any(), any());
        verify(regulationMapper).selectCommonByCode(request.getRegulationCode());
        var root = ArgumentCaptor.forClass(MesQaInspectionRegulationDO.class);
        verify(regulationMapper).insert(root.capture());
        assertNull(root.getValue().getDccProjectCodeId());
        assertEquals("MES_QA_COMMON", root.getValue().getOwnerModule());
        verifyNoInteractions(dccProjectCodeMapper, commonRegulationProductBindingMapper);
    }

    @Test
    void publishCommonMatchesLegacyRegulationByCodeWithoutItsProject() {
        var request = validRequest().setDccProjectCodeId(null).setOwnerModule("MES_QA_COMMON");
        var existing = publishedRegulation().setOwnerModule("MES_QA_COMMON");
        when(regulationMapper.selectCommonByCode(request.getRegulationCode())).thenReturn(existing);
        when(regulationMapper.selectByIdForUpdate(REGULATION_ID)).thenReturn(existing);
        prepareCommonPublication();

        assertEquals(REGULATION_ID, service.publish(request).getRegulationId());

        verify(regulationMapper, never()).insert(any(MesQaInspectionRegulationDO.class));
        verifyNoInteractions(dccProjectCodeMapper, commonRegulationProductBindingMapper);
        var version = ArgumentCaptor.forClass(MesQaInspectionRegulationVersionDO.class);
        verify(versionMapper).insert(version.capture());
        assertNull(com.alibaba.fastjson.JSON.parseObject(version.getValue().getSnapshotJson())
                .getLong("dccProjectCodeId"));
    }

    @Test
    void productQaStillRejectsMissingProjectBeforeWriting() {
        var failure = assertThrows(ServiceException.class,
                () -> service.publish(validRequest().setDccProjectCodeId(null)));
        assertEquals(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants
                .QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID.getCode(), failure.getCode());
        verifyNoInteractions(regulationMapper, versionMapper, processMapper, itemMapper);
    }

    private void prepareCommonPublication() {
        doAnswer(call -> { call.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(VERSION_ID); return 1; })
                .when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(call -> { call.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID); return 1; })
                .when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
    }

    @Test
    void releasedCommonLibraryIncludesUnboundPublishedAndHistoricalVersionsButNotDrafts() {
        when(regulationMapper.selectCommonList()).thenReturn(List.of(publishedRegulation()
                .setRegulationName("新版通用名称")
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON)));
        when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(List.of(
                publishedVersion().setSnapshotJson("{\"regulationName\":\"新版通用名称\"}"),
                publishedVersion().setId(64L).setVersionNo("A/1").setLifecycleStatus("RETIRED")
                        .setSnapshotJson("{\"regulationName\":\"旧版通用名称\"}"),
                publishedVersion().setId(65L).setVersionNo("C/1").setLifecycleStatus("DRAFT")));

        var versions = service.listCommonRegulationReleasedVersions();

        assertEquals(List.of(VERSION_ID, 64L), versions.stream()
                .map(version -> version.getCommonRegulationVersionId()).toList());
        assertEquals(List.of("新版通用名称", "旧版通用名称"), versions.stream()
                .map(version -> version.getCommonRegulationName()).toList());
        assertEquals(List.of(VERSION_ID), service.listCommonRegulationPublishedVersions().stream()
                .map(version -> version.getCommonRegulationVersionId()).toList());
        verifyNoInteractions(commonRegulationSetMapper, commonRegulationSetVersionMapper,
                commonRegulationProductBindingMapper);
    }

    @Test
    void commonLibraryDetailReadsExactHistoricalVersionWithoutRequiringASet() {
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON));
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion().setLifecycleStatus("RETIRED"));
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(item("FIRST", 5, null)));

        var result = service.getCommonRegulationPublishedVersion(VERSION_ID);

        assertEquals(VERSION_ID, result.getPublishedVersionId());
        assertEquals("RETIRED", result.getLifecycleStatus());
        assertTrue(result.getImmutable());
        assertEquals("清洗", result.getProcesses().get(0).getProcessName());
        verifyNoInteractions(commonRegulationSetMapper, commonRegulationSetVersionMapper,
                commonRegulationProductBindingMapper);
    }

    @Test
    void commonLibraryDetailRejectsDraftAndMissingVersions() {
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion().setLifecycleStatus("DRAFT"));
        assertEquals(QA_INSPECTION_REGULATION_VERSION_NOT_PUBLISHED.getCode(),
                assertThrows(ServiceException.class,
                        () -> service.getCommonRegulationPublishedVersion(VERSION_ID)).getCode());
        assertEquals(QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS.getCode(),
                assertThrows(ServiceException.class,
                        () -> service.getCommonRegulationPublishedVersion(999L)).getCode());
        verifyNoInteractions(regulationMapper, processMapper, itemMapper);
    }

    @Test
    void commonLibraryDetailRejectsQaRegulationVersions() {
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA));
        assertThrows(ServiceException.class, () -> service.getCommonRegulationPublishedVersion(VERSION_ID));
        verifyNoInteractions(processMapper, itemMapper);
    }

    @Test
    void staleDraftCannotReplaceChildrenOrPublishedContent() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA)).thenReturn(publishedRegulation());
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1"))
                .thenReturn(publishedVersion().setLifecycleStatus("DRAFT").setDraftRevision(2L));
        var request = validRequest().setExpectedDraftRevision(1L);
        var failure = assertThrows(ServiceException.class, () -> service.saveDraft(request));
        assertEquals(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.QA_INSPECTION_REGULATION_VERSION_CONFLICT.getCode(), failure.getCode());
        verifyNoInteractions(processMapper,itemMapper,itemEquipmentMapper);
        verify(versionMapper,never()).update(any(MesQaInspectionRegulationVersionDO.class),any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @Test
    void getCurrent_returnsDccOwnedQaProcessesWithoutMesRouteIdentity() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(
                item("FIRST", 5, null), item("PATROL", null, new BigDecimal("0.400000")),
                item("FINAL", 3, null)));

        MesQaInspectionRegulationPublishedVersionRespVO result = service.getCurrent(DCC_PROJECT_ID);

        assertEquals(DCC_PROJECT_ID, result.getDccProjectCodeId());
        assertEquals(1, result.getProcesses().size());
        assertEquals(QA_PROCESS_ID, result.getProcesses().get(0).getQaProcessId());
        assertEquals("清洗", result.getProcesses().get(0).getProcessName());
        assertEquals(List.of("FIRST", "PATROL", "FINAL"),
                result.getProcesses().get(0).getItems().get(0).getApplicableInspectionTypes());
    }

    @Test
    void getCurrent_doesNotExposeEquipmentFromQaVersionSnapshot() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(item("FIRST", 5, null)));
        MesQaInspectionRegulationPublishedVersionRespVO result = service.getCurrent(DCC_PROJECT_ID);

        assertTrue(result.getProcesses().get(0).getItems().get(0).getEquipmentOptions().isEmpty());
        verifyNoInteractions(itemEquipmentMapper);
    }

    @Test
    void getCurrent_preservesThreeStageRuleKeysAndAggregatesBusinessItemFields() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID)).thenReturn(publishedVersion()
                .setInspectionTypeRulesJson("""
                        [{"key":"FIRST","inspectionType":"FIRST","label":"首检","required":true},
                         {"key":"PATROL","inspectionType":"PATROL","label":"巡检","required":true},
                         {"key":"FINAL","inspectionType":"FINAL","label":"末检","required":true,"fixedQuantity":3}]
                        """));
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(
                item("FIRST", 5, null),
                item("PATROL", null, new BigDecimal("0.400000")),
                item("FINAL", 3, null)));
        MesQaInspectionRegulationPublishedVersionRespVO result = service.getCurrent(DCC_PROJECT_ID);

        MesQaInspectionRegulationPublishedVersionRespVO.InspectionItem businessItem =
                result.getProcesses().get(0).getItems().get(0);
        assertEquals(List.of("FIRST", "PATROL", "FINAL"),
                businessItem.getApplicableInspectionTypes());
        assertEquals(new BigDecimal("0.400000"), businessItem.getAql());
        assertEquals("BOOLEAN", businessItem.getResultType());
    }

    @Test
    void getCurrent_returnsNullForEnabledDccWithoutQaConfiguration() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(null);

        assertNull(service.getCurrent(DCC_PROJECT_ID));
    }

    @Test
    void unboundReasonIsPersistedAndReturnedByCurrentAndPublishedVersion() {
        var request = validRequest();
        request.getProcesses().get(0).getItems().get(0).setEquipmentUnboundReason("检测专用泵筒尚无真实台账");
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID,
                MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA)).thenReturn(publishedRegulation());
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1")).thenReturn(null);
        doAnswer(call -> { call.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(VERSION_ID); return 1; })
                .when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(call -> { call.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID); return 1; })
                .when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(item("FIRST", 5, null),
                item("PATROL", null, new BigDecimal("0.4")), item("FINAL", 3, null)));
        when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(List.of());

        var published = service.publish(request);
        var versionCaptor = ArgumentCaptor.forClass(MesQaInspectionRegulationVersionDO.class);
        verify(versionMapper).insert(versionCaptor.capture());
        var stored = versionCaptor.getValue();
        assertEquals("检测专用泵筒尚无真实台账", com.alibaba.fastjson.JSON.parseObject(stored.getSnapshotJson(),
                MesQaInspectionRegulationSaveReqVO.class).getProcesses().get(0).getItems().get(0).getEquipmentUnboundReason());
        assertEquals("检测专用泵筒尚无真实台账", published.getProcesses().get(0).getItems().get(0).getEquipmentUnboundReason());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID)).thenReturn(stored);
        when(versionMapper.selectById(VERSION_ID)).thenReturn(stored);
        assertEquals("检测专用泵筒尚无真实台账", service.getCurrent(DCC_PROJECT_ID)
                .getProcesses().get(0).getItems().get(0).getEquipmentUnboundReason());
        assertEquals("检测专用泵筒尚无真实台账", service.getPublishedVersion(DCC_PROJECT_ID, VERSION_ID)
                .getProcesses().get(0).getItems().get(0).getEquipmentUnboundReason());
    }

    @Test
    void qaSaveCannotSilentlyDropExistingUnboundReason() {
        var prior = validRequest();
        prior.getProcesses().get(0).getItems().get(0).setEquipmentUnboundReason("待补齐气密性检测工装台账");
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID,
                MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA)).thenReturn(publishedRegulation());
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1")).thenReturn(null);
        when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID)).thenReturn(publishedVersion()
                .setSnapshotJson(com.alibaba.fastjson.JSON.toJSONString(prior)));
        var failure = assertThrows(ServiceException.class, () -> service.saveDraft(validRequest()));
        assertTrue(failure.getMessage().contains("不得丢弃已记录的器具未绑定原因"));
        verify(versionMapper, never()).insert(any(MesQaInspectionRegulationVersionDO.class));
        verifyNoInteractions(processMapper, itemMapper);
    }

    @Test
    void qaSaveCanClearReasonAfterCurrentRealEquipmentIsConfigured() {
        var prior = validRequest();
        prior.getProcesses().get(0).getItems().get(0).setEquipmentUnboundReason("待补齐真实台账");
        var currentConfig = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "equipmentConfigService", currentConfig);
        var itemCode = prior.getProcesses().get(0).getItems().get(0).getItemCode();
        when(currentConfig.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(DCC_PROJECT_ID, VERSION_ID, List.of(itemCode)))
                .thenReturn(java.util.Map.of(itemCode, List.of(new cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentOption(
                        itemCode, 7001L, "REAL-7001", "检测专用泵筒", "REAL-7001", true, 1))));
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID,
                MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA)).thenReturn(publishedRegulation());
        when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID)).thenReturn(publishedVersion()
                .setSnapshotJson(com.alibaba.fastjson.JSON.toJSONString(prior)));
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1")).thenReturn(null);
        doAnswer(call -> { call.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(VERSION_ID); return 1; })
                .when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(call -> { call.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID); return 1; })
                .when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));
        org.junit.jupiter.api.Assertions.assertNotNull(service.saveDraft(validRequest()));
        verify(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
    }

    @Test
    void getCurrent_prefersLatestSavedDraftOverPublishedVersion() {
        MesQaInspectionRegulationVersionDO draftVersion = publishedVersion()
                .setId(72L)
                .setVersionNo("G/1")
                .setLifecycleStatus("DRAFT")
                .setPublishedAt(null);
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectLatestDraftByRegulationId(REGULATION_ID)).thenReturn(draftVersion);
        when(processMapper.selectListByVersionId(72L)).thenReturn(List.of(qaProcess()
                .setId(73L).setRegulationVersionId(72L).setProcessName("QA新增工序")));
        when(itemMapper.selectListByVersionId(72L)).thenReturn(List.of(item("PATROL", null,
                new BigDecimal("0.400000")).setRegulationVersionId(72L).setQaProcessId(73L)));

        MesQaInspectionRegulationPublishedVersionRespVO result = service.getCurrent(DCC_PROJECT_ID);

        assertEquals("DRAFT", result.getLifecycleStatus());
        assertEquals("G/1", result.getVersionNo());
        assertEquals(false, result.getImmutable());
        assertEquals("QA新增工序", result.getProcesses().get(0).getProcessName());
    }

    @Test
    void newProjectCanSaveJustTheNamedItemAndReloadEveryMissingFieldWithoutInventingValues() {
        var request = validRequest();
        request.setFinalInspectionApplicable(false);
        request.getInspectionTypeRules().get(2).setRequired(false).setFixedQuantity(null);
        var item = new MesQaInspectionRegulationSaveReqVO.InspectionItem()
                .setItemCode("ID-NEW").setItemName("外观").setItemSort(1);
        request.getProcesses().get(0).setItems(List.of(item));
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID)).thenReturn(null);
        doAnswer(call -> {
            call.<MesQaInspectionRegulationDO>getArgument(0).setId(REGULATION_ID);
            return 1;
        }).when(regulationMapper).insert(any(MesQaInspectionRegulationDO.class));
        doAnswer(call -> {
            call.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(VERSION_ID);
            return 1;
        }).when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(call -> {
            call.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID);
            return 1;
        }).when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));

        var saved = service.saveDraft(request);
        assertEquals("DRAFT", saved.getLifecycleStatus());
        assertEquals(1L, saved.getDraftRevision());
        assertEquals(List.of("finalInspectionNotApplicableReason", "standardText", "samplingPlanText",
                        "inspectionMethod", "inspectionTool", "resultType", "critical", "applicableInspectionTypes"),
                saved.getMissingFields().stream().map(f -> f.field()).toList());
        saved.getMissingFields().stream().skip(1).forEach(field -> {
            assertEquals("ID-QA-001", field.processCode());
            assertEquals("ID-NEW", field.itemCode());
        });
        var root = ArgumentCaptor.forClass(MesQaInspectionRegulationDO.class);
        var version = ArgumentCaptor.forClass(MesQaInspectionRegulationVersionDO.class);
        var row = ArgumentCaptor.forClass(MesQaInspectionRegulationItemDO.class);
        verify(regulationMapper).insert(root.capture());
        verify(versionMapper).insert(version.capture());
        verify(itemMapper).insert(row.capture());
        var snapshot = com.alibaba.fastjson.JSON.parseObject(version.getValue().getSnapshotJson(),
                MesQaInspectionRegulationSaveReqVO.class);
        assertEquals(List.of(), snapshot.getProcesses().get(0).getItems().get(0).getApplicableInspectionTypes());
        assertNull(root.getValue().getCurrentVersionId());
        assertNull(row.getValue().getInspectionType());
        assertNull(row.getValue().getEquipmentRequired());
        assertNull(row.getValue().getResultType());
        assertNull(row.getValue().getCritical());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(root.getValue());
        when(versionMapper.selectLatestDraftByRegulationId(REGULATION_ID)).thenReturn(version.getValue());
        when(versionMapper.selectById(VERSION_ID)).thenReturn(version.getValue());
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(row.getValue()));
        var loaded = service.getCurrent(DCC_PROJECT_ID);
        assertEquals(saved.getMissingFields(), loaded.getMissingFields());
        assertEquals(saved.getMissingFields(), service.getPublishedVersion(DCC_PROJECT_ID, VERSION_ID).getMissingFields());
        var loadedItem = loaded.getProcesses().get(0).getItems().get(0);
        assertTrue(loadedItem.getApplicableInspectionTypes().isEmpty());
        assertNull(loadedItem.getInspectionMethod());
        assertNull(loadedItem.getInspectionTool());
        assertNull(loadedItem.getStandardText());
        assertNull(loadedItem.getSamplingPlanText());
        assertNull(loadedItem.getCritical());
        assertNull(loadedItem.getResultType());
        assertThrows(ServiceException.class, () -> service.getPublishedVersion(DCC_PROJECT_ID, null));
        assertThrows(ServiceException.class, () -> service.publish(request));
        verify(versionMapper, never()).updateById(any(MesQaInspectionRegulationVersionDO.class));
    }

    @Test
    void routeRecordCanAddThreePartialItemsToNewAndExistingProcessesInOneDraft() {
        var request = validRequest().setRegulationId(REGULATION_ID).setEffectiveDate(null);
        var existing = request.getProcesses().get(0);
        var original = existing.getItems().get(0);
        var added = new MesQaInspectionRegulationSaveReqVO.InspectionProcess()
                .setProcessCode("PQC-P-" + java.util.UUID.randomUUID()).setProcessName("精洗").setSort(2);
        var patrol = recordItem(added, 1, "外观", List.of("PATROL"), null, "目测");
        var first = recordItem(added, 2, "尺寸", List.of("FIRST"), 3, null);
        var both = recordItem(existing, 2, "接头 / 扭力", List.of("FIRST", "PATROL"), 5, "扭力扳手");
        added.setItems(List.of(patrol, first));
        existing.setItems(List.of(original, both));
        request.setProcesses(List.of(existing, added));
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation());
        doAnswer(call -> {
            call.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(VERSION_ID + 1);
            return 1;
        }).when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(call -> {
            var process = call.<MesQaInspectionRegulationProcessDO>getArgument(0);
            process.setId(QA_PROCESS_ID + process.getSort());
            return 1;
        }).when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));

        var saved = service.saveDraft(request);
        assertEquals("DRAFT", saved.getLifecycleStatus());
        assertEquals(VERSION_ID + 1, saved.getDraftVersionId());
        assertEquals(3, saved.getMissingFields().stream().map(f -> f.itemCode()).distinct().count());
        var rows = ArgumentCaptor.forClass(MesQaInspectionRegulationItemDO.class);
        verify(itemMapper, org.mockito.Mockito.times(7)).insert(rows.capture());
        for (var item : List.of(patrol, first, both)) {
            var fields = saved.getMissingFields().stream().filter(f -> item.getItemCode().equals(f.itemCode()))
                    .map(f -> f.field()).toList();
            assertTrue(fields.containsAll(List.of("standardText", "samplingPlanText", "inspectionMethod", "resultType", "critical")));
            assertEquals(item == both, fields.contains("finalInspectionQuantity"));
            assertEquals(item == first, fields.contains("inspectionTool"));
            assertEquals(item != first, fields.contains("aql"));
            var inserted = rows.getAllValues().stream().filter(row -> item.getItemCode().equals(row.getItemCode())).toList();
            assertEquals(item.getApplicableInspectionTypes(), inserted.stream().map(MesQaInspectionRegulationItemDO::getInspectionType).toList());
            for (var row : inserted) {
                assertEquals(item.getSourceOriginalItem(), row.getSourceOriginalItem());
                assertEquals(item.getSourceOriginalExcerpt(), row.getSourceOriginalExcerpt());
                assertEquals(item.getSourceNote(), row.getSourceNote());
                assertEquals(item.getInspectionTool(), row.getInspectionTool());
                assertEquals("FIRST".equals(row.getInspectionType()) ? item.getFirstInspectionQuantity() : null, row.getFirstInspectionQuantity());
                assertNull(row.getEquipmentRequired());
                assertNull(row.getStandardText());
                assertNull(row.getSamplingPlanText());
                assertNull(row.getInspectionMethod());
                assertNull(row.getResultType());
                assertNull(row.getCritical());
            }
        }
        assertThrows(ServiceException.class, () -> service.publish(request));
        verify(regulationMapper, never()).updateById(any(MesQaInspectionRegulationDO.class));
        verify(versionMapper, never()).updateById(any(MesQaInspectionRegulationVersionDO.class));
    }

    private static MesQaInspectionRegulationSaveReqVO.InspectionItem recordItem(
            MesQaInspectionRegulationSaveReqVO.InspectionProcess process, int sort, String name,
            List<String> types, Integer first, String tool) {
        return new MesQaInspectionRegulationSaveReqVO.InspectionItem()
                .setItemCode("PQC-" + java.util.UUID.randomUUID()).setItemName(name).setItemSort(sort)
                .setApplicableInspectionTypes(types).setFirstInspectionQuantity(first).setInspectionTool(tool)
                .setSourceOriginalItem(process.getProcessName() + " / " + name)
                .setSourceOriginalExcerpt("检验项目原文：" + name).setSourceNote("检验记录 表1·分表1·第" + sort + "行");
    }

    @Test
    void unfinishedSamplingAndNumericBoundsStaySeparateAndNeverReplacePublishedContent() {
        var request = validRequest();
        var item = request.getProcesses().get(0).getItems().get(0);
        item.setStandardText("  ").setInspectionMethod(null).setSamplingPlanText(null).setResultType("NUMERIC")
                .setStandardLowerLimit(BigDecimal.ZERO).setFirstInspectionQuantity(null)
                .setInspectionLevel(null).setAql(null).setFinalInspectionQuantity(null);
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID, "MES_QA")).thenReturn(publishedRegulation());
        var saved = service.saveDraft(request);
        assertEquals(List.of("standardText", "samplingPlanText", "inspectionMethod", "standardUpperLimit",
                        "firstInspectionQuantity", "inspectionLevel", "aql", "finalInspectionQuantity"),
                saved.getMissingFields().stream().map(field -> field.field()).toList());
        item.setFinalInspectionQuantity(3);
        var failure = assertThrows(ServiceException.class, () -> service.publish(request));
        assertEquals(QA_INSPECTION_REGULATION_ITEM_INVALID.getCode(), failure.getCode());
        assertTrue(failure.getMessage().contains("ID-QA-001/ID-001-WASH-APP"));
        assertTrue(failure.getMessage().contains("巡检 AQL"));
        verify(regulationMapper, never()).updateById(any(MesQaInspectionRegulationDO.class));
        verify(versionMapper, never()).updateById(any(MesQaInspectionRegulationVersionDO.class));
        verify(itemMapper, never()).deletePhysicallyByVersionId(any(Long.class));
        verify(commonRegulationProductBindingMapper, never()).insert(any(MesQaCommonRegulationProductBindingDO.class));
    }

    @Test
    void completingTheSameDraftRequiresItsRevisionAndOnlyThenAllowsPublication() {
        var request = validRequest();
        var original = validRequest();
        original.getProcesses().get(0).getItems().get(0).setStandardText(null).setInspectionMethod(null);
        var draft = publishedVersion().setLifecycleStatus("DRAFT").setVersionNo("G/1")
                .setDraftRevision(4L).setPublishedAt(null).setSnapshotJson(com.alibaba.fastjson.JSON.toJSONString(original));
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID, "MES_QA")).thenReturn(publishedRegulation());
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1")).thenReturn(draft);
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(
                item("FIRST", 5, null), item("PATROL", null, new BigDecimal("0.4")), item("FINAL", 3, null)));
        request.setExpectedDraftRevision(3L);
        assertThrows(ServiceException.class, () -> service.publish(request));
        verify(itemMapper, never()).deletePhysicallyByVersionId(any(Long.class));
        request.setExpectedDraftRevision(4L);
        var published = service.publish(request);
        assertEquals("PUBLISHED", published.getLifecycleStatus());
        assertEquals(VERSION_ID, published.getPublishedVersionId());
        assertEquals(5L, published.getDraftRevision());
        assertTrue(published.getMissingFields().isEmpty());
        verify(itemMapper).deletePhysicallyByVersionId(VERSION_ID);
        verify(itemMapper, org.mockito.Mockito.times(3)).insert(any(MesQaInspectionRegulationItemDO.class));
    }

    @Test
    void draftStillRejectsInvalidValuesDuplicateIdentitiesAndIncompleteCommonDocuments() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        var request = validRequest();
        var item = request.getProcesses().get(0).getItems().get(0);
        item.setStandardText(null).setAql(new BigDecimal("0.002"));
        assertThrows(ServiceException.class, () -> service.saveDraft(request));
        item.setAql(null).setFirstInspectionQuantity(0);
        assertThrows(ServiceException.class, () -> service.saveDraft(request));
        item.setFirstInspectionQuantity(null);
        request.getProcesses().get(0).setItems(List.of(item, item));
        assertThrows(ServiceException.class, () -> service.saveDraft(request));
        request.getProcesses().get(0).setItems(List.of(item));
        request.setOwnerModule("MES_QA_COMMON");
        assertThrows(ServiceException.class, () -> service.saveDraft(request));
        verifyNoInteractions(regulationMapper, processMapper, itemMapper);
    }

    @Test
    void productionRejectsMissingFrozenContentButHistoryStillShowsTheExactVersion() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion());
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(item("FIRST", 5, null).setStandardText(null)));
        assertThrows(ServiceException.class, () -> service.getPublishedVersion(DCC_PROJECT_ID, null));
        assertThrows(ServiceException.class, () -> service.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, VERSION_ID));
        assertNull(service.getPublishedVersion(DCC_PROJECT_ID, VERSION_ID)
                .getProcesses().get(0).getItems().get(0).getStandardText());
    }

    @Test
    void saveDraft_persistsDccRootQaProcessAndExpandedInspectionRows() {
        MesQaInspectionRegulationSaveReqVO reqVO = validRequest();
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(
                DCC_PROJECT_ID, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA)).thenReturn(null);
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationDO>getArgument(0).setId(REGULATION_ID);
            return 1;
        }).when(regulationMapper).insert(any(MesQaInspectionRegulationDO.class));
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1")).thenReturn(null);
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(VERSION_ID);
            return 1;
        }).when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID);
            return 1;
        }).when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));

        service.saveDraft(reqVO);

        ArgumentCaptor<MesQaInspectionRegulationDO> regulationCaptor =
                ArgumentCaptor.forClass(MesQaInspectionRegulationDO.class);
        verify(regulationMapper).insert(regulationCaptor.capture());
        assertEquals(DCC_PROJECT_ID, regulationCaptor.getValue().getDccProjectCodeId());
        assertNull(regulationCaptor.getValue().getRouteProcessId());
        ArgumentCaptor<MesQaInspectionRegulationProcessDO> processCaptor =
                ArgumentCaptor.forClass(MesQaInspectionRegulationProcessDO.class);
        verify(processMapper).insert(processCaptor.capture());
        assertEquals("ID-QA-001", processCaptor.getValue().getProcessCode());
        ArgumentCaptor<MesQaInspectionRegulationItemDO> itemCaptor =
                ArgumentCaptor.forClass(MesQaInspectionRegulationItemDO.class);
        verify(itemMapper, org.mockito.Mockito.times(3)).insert(itemCaptor.capture());
        itemCaptor.getAllValues().forEach(item -> assertEquals(QA_PROCESS_ID, item.getQaProcessId()));
    }

    @Test
    void saveDraft_replacesExistingDraftWithPhysicalChildCleanup() {
        MesQaInspectionRegulationSaveReqVO reqVO = validRequest();
        MesQaInspectionRegulationVersionDO draft = MesQaInspectionRegulationVersionDO.builder()
                .id(VERSION_ID)
                .regulationId(REGULATION_ID)
                .versionNo("G/1")
                .lifecycleStatus("DRAFT")
                .draftRevision(0L)
                .snapshotJson("{}")
                .build();
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(
                DCC_PROJECT_ID, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA))
                .thenReturn(publishedRegulation());
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1")).thenReturn(draft);
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID);
            return 1;
        }).when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));

        service.saveDraft(reqVO);

        verify(itemMapper).deletePhysicallyByVersionId(VERSION_ID);
        verify(processMapper).deletePhysicallyByVersionId(VERSION_ID);
        verify(itemMapper, never()).deleteByVersionId(VERSION_ID);
        verify(processMapper, never()).deleteByVersionId(VERSION_ID);
        verify(itemMapper, org.mockito.Mockito.times(3)).insert(any(MesQaInspectionRegulationItemDO.class));
    }

    @Test
    void saveDraft_mapsConcurrentActiveDccDuplicateToStableBusinessError() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(
                DCC_PROJECT_ID, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA)).thenReturn(null);
        when(regulationMapper.insert(any(MesQaInspectionRegulationDO.class)))
                .thenThrow(new DuplicateKeyException(
                        "Duplicate entry for key 'uk_mes_qa_regulation_active_dcc'"));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveDraft(validRequest()));

        assertEquals(1_040_600_310, ex.getCode());
    }

    @Test
    void publish_rejectsPublishedVersionMutation() {
        MesQaInspectionRegulationSaveReqVO reqVO = validRequest();
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(
                DCC_PROJECT_ID, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA))
                .thenReturn(publishedRegulation());
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1"))
                .thenReturn(MesQaInspectionRegulationVersionDO.builder()
                        .id(VERSION_ID).regulationId(REGULATION_ID).versionNo("G/1")
                        .lifecycleStatus("PUBLISHED").snapshotJson("{}").build());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.publish(reqVO));

        assertEquals(QA_INSPECTION_REGULATION_VERSION_IMMUTABLE.getCode(), ex.getCode());
    }

    @Test
    void publish_rejectsMissingFinalItemWhenFinalInspectionApplicable() {
        MesQaInspectionRegulationSaveReqVO reqVO = validRequest();
        reqVO.getProcesses().get(0).getItems().get(0)
                .setApplicableInspectionTypes(List.of("FIRST", "PATROL"));
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.publish(reqVO));

        assertEquals(QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID.getCode(), ex.getCode());
        verifyNoInteractions(regulationMapper, processMapper, itemMapper);
    }

    @Test
    void publish_rejectsFinalItemWhenFinalInspectionNotApplicable() {
        MesQaInspectionRegulationSaveReqVO reqVO = validRequest();
        reqVO.setFinalInspectionApplicable(false);
        reqVO.setFinalInspectionNotApplicableReason("当前项目不执行末检");
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.publish(reqVO));

        assertEquals(QA_INSPECTION_REGULATION_FINAL_APPLICABILITY_INVALID.getCode(), ex.getCode());
        verifyNoInteractions(regulationMapper, processMapper, itemMapper);
    }

    @Test
    void publish_allowsMissingFinalOnlyWhenExplicitlyNotApplicable() {
        MesQaInspectionRegulationSaveReqVO reqVO = validRequest();
        var range = new MesQaInspectionRegulationSaveReqVO.BatchRange();
        range.setName("装配组");
        range.setMode("ONLY");
        range.setStartKey("P:ID-QA-001");
        reqVO.setBatchRanges(List.of(range));
        reqVO.setFinalInspectionApplicable(false);
        reqVO.setFinalInspectionNotApplicableReason("当前项目不执行末检");
        reqVO.getInspectionTypeRules().stream()
                .filter(rule -> Objects.equals("FINAL", rule.getInspectionType()))
                .forEach(rule -> rule.setRequired(false));
        reqVO.getProcesses().get(0).getItems().get(0)
                .setApplicableInspectionTypes(List.of("FIRST", "PATROL"));
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(
                DCC_PROJECT_ID, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA)).thenReturn(null);
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationDO>getArgument(0).setId(REGULATION_ID);
            return 1;
        }).when(regulationMapper).insert(any(MesQaInspectionRegulationDO.class));
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1")).thenReturn(null);
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(VERSION_ID);
            return 1;
        }).when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID);
            return 1;
        }).when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));
        when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(List.of());
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(
                item("FIRST", 5, null), item("PATROL", null, new BigDecimal("0.400000"))));

        MesQaInspectionRegulationPublishedVersionRespVO result = service.publish(reqVO);

        assertEquals(false, result.getFinalInspectionApplicable());
        assertEquals(List.of(range), result.getBatchRanges());
        verify(itemMapper, org.mockito.Mockito.times(2)).insert(any(MesQaInspectionRegulationItemDO.class));
    }

    @Test
    void publish_freezesCurrentEquipmentEvenWhenClientOmitsItAndHistoryDoesNotReadLiveConfig() {
        MesQaInspectionRegulationSaveReqVO reqVO = validRequest();
        var equipmentService = org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "equipmentConfigService", equipmentService);
        String itemCode = reqVO.getProcesses().get(0).getItems().get(0).getItemCode();
        when(equipmentService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(
                DCC_PROJECT_ID, VERSION_ID, List.of(itemCode))).thenReturn(java.util.Map.of(itemCode, List.of(
                new cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentOption(
                        itemCode, 7001L, "EQ-7001", "目测灯箱", "EQ-7001", true, 0),
                new cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentOption(
                        itemCode, 7002L, "EQ-7002", "备用灯箱", "EQ-7002", false, 0))));
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(
                DCC_PROJECT_ID, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA))
                .thenReturn(null);
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationDO>getArgument(0).setId(REGULATION_ID);
            return 1;
        }).when(regulationMapper).insert(any(MesQaInspectionRegulationDO.class));
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1")).thenReturn(null);
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(VERSION_ID);
            return 1;
        }).when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID);
            return 1;
        }).when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));
        when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(List.of());
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(
                item("FIRST", 5, null), item("PATROL", null, new BigDecimal("0.400000")),
                item("FINAL", 3, null)));

        MesQaInspectionRegulationPublishedVersionRespVO result = service.publish(reqVO);

        MesQaInspectionRegulationPublishedVersionRespVO.EquipmentOption saved =
                result.getProcesses().get(0).getItems().get(0).getEquipmentOptions().get(0);
        assertEquals(7001L, saved.getEquipmentId());
        assertEquals("EQ-7001", saved.getEquipmentCode());
        assertEquals("目测灯箱", saved.getEquipmentName());
        assertEquals("EQ-7001", saved.getEquipmentNumber());
        assertEquals(true, saved.getDefaultFlag());
        assertEquals(1, saved.getSort());
        var second = result.getProcesses().get(0).getItems().get(0).getEquipmentOptions().get(1);
        assertEquals(7002L, second.getEquipmentId());
        assertEquals(2, second.getSort());
        var updates = ArgumentCaptor.forClass(MesQaInspectionRegulationVersionDO.class);
        verify(versionMapper).updateById(updates.capture());
        var storedVersion = publishedVersion().setSnapshotJson(updates.getValue().getSnapshotJson())
                .setLifecycleStatus("RETIRED");
        assertTrue(storedVersion.getSnapshotJson().contains("EQ-7001"));
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectById(VERSION_ID)).thenReturn(storedVersion);
        org.mockito.Mockito.reset(equipmentService);
        var historical = service.getPublishedVersion(DCC_PROJECT_ID, VERSION_ID);
        assertEquals("EQ-7001", historical.getProcesses().get(0).getItems().get(0)
                .getEquipmentOptions().get(0).getEquipmentNumber());
        verifyNoInteractions(equipmentService);
    }

    @Test
    void simplePublishFreezesNewBindingsAndReadsThemFromHistory() {
        MesQaInspectionRegulationSaveReqVO reqVO = validRequest();
        var equipmentService = org.mockito.Mockito.mock(
                cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "equipmentConfigService", equipmentService);
        var inputItem = reqVO.getProcesses().get(0).getItems().get(0);
        inputItem.setEquipmentOptions(List.of(new MesQaInspectionRegulationSaveReqVO.EquipmentOption()
                .setEquipmentId(7001L).setEquipmentNumber("EQ-7001").setDefaultFlag(true),
                new MesQaInspectionRegulationSaveReqVO.EquipmentOption().setEquipmentId(7002L).setEquipmentNumber("EQ-7002")));
        var machinery = org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.dv.machinery.MesDvMachineryMapper.class);
        when(machinery.selectById(7001L)).thenReturn(new cn.iocoder.yudao.module.mes.dal.dataobject.dv.machinery.MesDvMachineryDO().setCode("EQ-7001").setName("目测灯箱"));
        when(machinery.selectById(7002L)).thenReturn(new cn.iocoder.yudao.module.mes.dal.dataobject.dv.machinery.MesDvMachineryDO().setCode("EQ-7002").setName("备用灯箱"));
        var configured = new java.util.concurrent.atomic.AtomicBoolean();
        when(equipmentService.replaceItemConfigs(any())).thenAnswer(call -> { configured.set(true); return null; });
        when(equipmentService.listEnabledEquipmentOptionsByProjectVersionAndItemCodes(any(), any(), any()))
                .thenAnswer(call -> configured.get() ? java.util.Map.of(inputItem.getItemCode(), List.of(
                    new cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentOption(
                        inputItem.getItemCode(), 7001L, "EQ-7001", "目测灯箱", "EQ-7001", true, 0),
                    new cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentOption(
                        inputItem.getItemCode(), 7002L, "EQ-7002", "备用灯箱", "EQ-7002", false, 1))) : java.util.Map.of());
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(
                DCC_PROJECT_ID, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA))
                .thenReturn(null);
        when(regulationMapper.selectByIdForUpdate(REGULATION_ID)).thenReturn(
                publishedRegulation().setLifecycleStatus("DRAFT").setCurrentVersionId(null));
        when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID)).thenReturn(null);
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation());
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationDO>getArgument(0).setId(REGULATION_ID);
            return 1;
        }).when(regulationMapper).insert(any(MesQaInspectionRegulationDO.class));
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1")).thenReturn(null, publishedVersion().setLifecycleStatus("DRAFT").setDraftRevision(1L));
        when(versionMapper.update(any(), any())).thenReturn(1);
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(VERSION_ID);
            return 1;
        }).when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID);
            return 1;
        }).when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));
        when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(List.of());
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenAnswer(call -> List.of(
                item("FIRST", 5, null).setItemCode(inputItem.getItemCode()), item("PATROL", null, new BigDecimal("0.400000")).setItemCode(inputItem.getItemCode()),
                item("FINAL", 3, null).setItemCode(inputItem.getItemCode())));

        MesQaInspectionRegulationPublishedVersionRespVO result = new MesSimplePqcPublishService(service, equipmentService, machinery, regulationMapper).publish(reqVO);

        MesQaInspectionRegulationPublishedVersionRespVO.EquipmentOption saved =
                result.getProcesses().get(0).getItems().get(0).getEquipmentOptions().get(0);
        assertEquals(7001L, saved.getEquipmentId());
        assertEquals("EQ-7001", saved.getEquipmentCode());
        assertEquals("目测灯箱", saved.getEquipmentName());
        assertEquals("EQ-7001", saved.getEquipmentNumber());
        assertEquals(true, saved.getDefaultFlag());
        assertEquals(1, saved.getSort());
        assertEquals("EQ-7002", result.getProcesses().get(0).getItems().get(0).getEquipmentOptions().get(1).getEquipmentNumber());
        var updates = ArgumentCaptor.forClass(MesQaInspectionRegulationVersionDO.class);
        verify(versionMapper).updateById(updates.capture());
        var storedVersion = publishedVersion().setSnapshotJson(updates.getValue().getSnapshotJson())
                .setLifecycleStatus("RETIRED");
        assertTrue(storedVersion.getSnapshotJson().contains("EQ-7001"));
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectById(VERSION_ID)).thenReturn(storedVersion);
        org.mockito.Mockito.reset(equipmentService);
        var historical = service.getPublishedVersion(DCC_PROJECT_ID, VERSION_ID);
        assertEquals("EQ-7001", historical.getProcesses().get(0).getItems().get(0)
                .getEquipmentOptions().get(0).getEquipmentNumber());
        verifyNoInteractions(equipmentService);
    }

    @Test
    void publish_retiresAllExistingPublishedVersionsWhenCurrentPointerIsStale() {
        MesQaInspectionRegulationSaveReqVO reqVO = validRequest();
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(
                DCC_PROJECT_ID, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA))
                .thenReturn(publishedRegulation());
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1")).thenReturn(null);
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(72L);
            return 1;
        }).when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(73L);
            return 1;
        }).when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));
        when(processMapper.selectListByVersionId(72L)).thenReturn(List.of(qaProcess()
                .setId(73L).setRegulationVersionId(72L)));
        when(itemMapper.selectListByVersionId(72L)).thenReturn(List.of(
                item("FIRST", 5, null).setRegulationVersionId(72L).setQaProcessId(73L),
                item("PATROL", null, new BigDecimal("0.400000")).setRegulationVersionId(72L)
                        .setQaProcessId(73L),
                item("FINAL", 3, null).setRegulationVersionId(72L).setQaProcessId(73L)));
        when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(List.of(
                publishedVersion(),
                publishedVersion().setId(66L).setPublishedAt(LocalDateTime.of(2026, 8, 12, 10, 0))));

        service.publish(reqVO);

        ArgumentCaptor<MesQaInspectionRegulationVersionDO> versionCaptor =
                ArgumentCaptor.forClass(MesQaInspectionRegulationVersionDO.class);
        verify(versionMapper, org.mockito.Mockito.times(3)).updateById(versionCaptor.capture());
        assertEquals(List.of(62L, 66L), versionCaptor.getAllValues().stream()
                .filter(version -> Objects.equals("RETIRED", version.getLifecycleStatus()))
                .map(MesQaInspectionRegulationVersionDO::getId)
                .sorted()
                .toList());
        assertTrue(versionCaptor.getAllValues().stream()
                .anyMatch(version -> Objects.equals(72L, version.getId())
                        && Objects.equals("PUBLISHED", version.getLifecycleStatus())));
    }

    @Test
    void saveDraft_rejectsDisabledDccProject() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(
                DccProjectCodeDO.builder().id(DCC_PROJECT_ID).status("DISABLE").build());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.saveDraft(validRequest()));

        assertEquals(QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID.getCode(), ex.getCode());
    }

    @Test
    void saveDraft_rejectsLegacyResultTypes() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());

        for (String legacyResultType : List.of("NUMBER", "CHOICE")) {
            MesQaInspectionRegulationSaveReqVO reqVO = validRequest();
            reqVO.getProcesses().get(0).getItems().get(0).setResultType(legacyResultType);

            ServiceException ex = assertThrows(ServiceException.class, () -> service.saveDraft(reqVO));

            assertEquals(QA_INSPECTION_REGULATION_ITEM_INVALID.getCode(), ex.getCode());
        }
    }

    @Test
    void getProjectStatuses_preservesRequestedDccOrder() {
        MesQaInspectionRegulationDO configured = publishedRegulation().setDccProjectCodeId(200L);
        when(regulationMapper.selectListByDccProjectCodeIds(List.of(300L, 200L)))
                .thenReturn(List.of(configured));

        List<MesQaInspectionRegulationProjectStatusRespVO> result =
                service.getProjectStatuses(List.of(300L, 200L));

        assertEquals(300L, result.get(0).getDccProjectCodeId());
        assertEquals(false, result.get(0).getConfigured());
        assertEquals(200L, result.get(1).getDccProjectCodeId());
        assertEquals(true, result.get(1).getConfigured());
    }

    @Test
    void getProjectStatuses_separatesLatestDraftEditTargetFromPublishedProductionTarget() {
        MesQaInspectionRegulationDO configured = publishedRegulation();
        MesQaInspectionRegulationVersionDO draft = MesQaInspectionRegulationVersionDO.builder()
                .id(64L).regulationId(REGULATION_ID).versionNo("G/1").lifecycleStatus("DRAFT").build();
        MesQaInspectionRegulationVersionDO latestPublished = publishedVersion()
                .setId(66L)
                .setVersionNo("G/2")
                .setPublishedAt(LocalDateTime.of(2026, 8, 12, 10, 0));
        lenient().when(regulationMapper.selectListByDccProjectCodeIds(List.of(DCC_PROJECT_ID)))
                .thenReturn(List.of(configured));
        lenient().when(versionMapper.selectLatestDraftByRegulationId(REGULATION_ID)).thenReturn(draft);
        lenient().when(regulationMapper.selectByIdForUpdate(REGULATION_ID)).thenReturn(publishedRegulation());
        lenient().when(versionMapper.update(any(MesQaInspectionRegulationVersionDO.class), any(com.baomidou.mybatisplus.core.conditions.Wrapper.class))).thenReturn(1);
        lenient().when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID))
                .thenReturn(latestPublished);

        MesQaInspectionRegulationProjectStatusRespVO status =
                service.getProjectStatuses(List.of(DCC_PROJECT_ID)).get(0);

        assertEquals(REGULATION_ID, longProperty(status, "getEditRegulationId"));
        assertEquals(64L, longProperty(status, "getEditVersionId"));
        assertEquals(REGULATION_ID, longProperty(status, "getPublishedRegulationId"));
        assertEquals(66L, longProperty(status, "getCurrentVersionId"));
        assertEquals(66L, longProperty(status, "getPublishedVersionId"));
        assertEquals("G/2", status.getPublishedVersionNo());
        assertEquals(true, booleanProperty(status, "getProductionReady"));
    }

    @Test
    void listVersions_returnsAllDraftPublishedAndRetiredOptions() {
        MesQaInspectionRegulationVersionDO retired = publishedVersion()
                .setId(60L)
                .setVersionNo("B/0")
                .setLifecycleStatus("RETIRED")
                .setRetiredAt(LocalDateTime.of(2026, 1, 3, 9, 0));
        MesQaInspectionRegulationVersionDO published = publishedVersion()
                .setId(61L)
                .setVersionNo("B/1");
        MesQaInspectionRegulationVersionDO draft = publishedVersion()
                .setId(62L)
                .setVersionNo("B/2")
                .setLifecycleStatus("DRAFT")
                .setPublishedAt(null);
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID, "MES_QA")).thenReturn(
                publishedRegulation().setCurrentVersionId(61L));
        when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(
                List.of(retired, published, draft));

        List<MesQaInspectionRegulationVersionOptionRespVO> result = service.listVersions(DCC_PROJECT_ID, "MES_QA");

        assertEquals(List.of("B/0", "B/1", "B/2"),
                result.stream().map(MesQaInspectionRegulationVersionOptionRespVO::getVersionNo).toList());
        assertEquals(List.of("RETIRED", "PUBLISHED", "DRAFT"),
                result.stream().map(MesQaInspectionRegulationVersionOptionRespVO::getLifecycleStatus).toList());
        assertEquals(List.of(false, true, false),
                result.stream().map(MesQaInspectionRegulationVersionOptionRespVO::getCurrentPublished).toList());
    }

    @Test
    void resetForTesting_deletesOnlySelectedDccRegulationTreeWhenNoProductionReferences() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(List.of(
                publishedVersion(),
                publishedVersion().setId(72L).setVersionNo("G/1").setLifecycleStatus("DRAFT")));
        when(activeOrderMapper.selectCountByQaRegulationOrVersionIds(REGULATION_ID, List.of(VERSION_ID, 72L)))
                .thenReturn(0L);
        when(pqcInspectionTaskMapper.selectCountByRegulationVersionIds(List.of(VERSION_ID, 72L)))
                .thenReturn(0L);
        when(processMapper.selectCountByVersionIds(List.of(VERSION_ID, 72L))).thenReturn(3L);
        when(itemMapper.selectCountByVersionIds(List.of(VERSION_ID, 72L))).thenReturn(18L);
        when(itemMapper.selectListByVersionIds(List.of(VERSION_ID, 72L))).thenReturn(List.of(
                item("FIRST", 5, null), item("PATROL", null, new BigDecimal("0.4"))));

        var result = service.resetForTesting(DCC_PROJECT_ID);

        assertEquals(DCC_PROJECT_ID, result.getDccProjectCodeId());
        assertEquals(REGULATION_ID, result.getRegulationId());
        assertEquals(2, result.getVersionCount());
        assertEquals(3, result.getProcessCount());
        assertEquals(18, result.getItemCount());
        assertEquals(0, result.getItemEquipmentCount());
        verify(itemMapper).deleteByVersionIds(List.of(VERSION_ID, 72L));
        verify(processMapper).deleteByVersionIds(List.of(VERSION_ID, 72L));
        verify(versionMapper).deleteByRegulationId(REGULATION_ID);
        verify(regulationMapper).deleteById(REGULATION_ID);
        var equipmentService = (cn.iocoder.yudao.module.mes.service.pro.processpool.pqc.MesPqcItemEquipmentConfigService)
                org.springframework.test.util.ReflectionTestUtils.getField(service, "equipmentConfigService");
        var order = org.mockito.Mockito.inOrder(itemMapper, equipmentService);
        order.verify(itemMapper).deleteByVersionIds(List.of(VERSION_ID, 72L));
        order.verify(equipmentService).deleteUnusedItemConfigs(List.of(item("FIRST", 5, null).getItemCode()));
    }

    @Test
    void resetForTesting_rejectsReferencedRegulationWithoutDeletingAnything() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(List.of(publishedVersion()));
        when(activeOrderMapper.selectCountByQaRegulationOrVersionIds(REGULATION_ID, List.of(VERSION_ID)))
                .thenReturn(1L);
        when(pqcInspectionTaskMapper.selectCountByRegulationVersionIds(List.of(VERSION_ID)))
                .thenReturn(2L);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.resetForTesting(DCC_PROJECT_ID));

        assertEquals(QA_INSPECTION_REGULATION_RESET_REFERENCED.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("生产订单引用 1 条，PQC 任务引用 2 条"));
        assertTrue(ex.getMessage().contains("未删除任何规程或版本"));
        verify(itemMapper, never()).deleteByVersionIds(any());
        verify(processMapper, never()).deleteByVersionIds(any());
        verify(versionMapper, never()).deleteByRegulationId(any());
        verify(regulationMapper, never()).deleteById(any());
    }

    @Test
    void getPublishedVersion_rejectsWhenNoPublishedVersionExists() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID)).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.getPublishedVersion(DCC_PROJECT_ID, null));

        assertEquals(QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS.getCode(), ex.getCode());
    }

    @Test
    void getPublishedVersion_usesLatestPublishedVersionWhenCurrentPointerIsStale() {
        MesQaInspectionRegulationVersionDO latestPublished = publishedVersion()
                .setId(66L)
                .setVersionNo("G/2")
                .setPublishedAt(LocalDateTime.of(2026, 8, 12, 10, 0));
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectLatestPublishedByRegulationId(REGULATION_ID)).thenReturn(latestPublished);
        when(processMapper.selectListByVersionId(66L)).thenReturn(List.of(qaProcess()
                .setRegulationVersionId(66L)));
        when(itemMapper.selectListByVersionId(66L)).thenReturn(List.of(
                item("FIRST", 5, null).setRegulationVersionId(66L),
                item("PATROL", null, new BigDecimal("0.400000")).setRegulationVersionId(66L),
                item("FINAL", 3, null).setRegulationVersionId(66L)));

        MesQaInspectionRegulationPublishedVersionRespVO result =
                service.getPublishedVersion(DCC_PROJECT_ID, null);

        assertEquals(66L, result.getPublishedVersionId());
        assertEquals("G/2", result.getVersionNo());
    }

    @Test
    void getPublishedVersion_allowsExplicitRetiredFrozenVersion() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion().setLifecycleStatus("RETIRED"));
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(
                item("FIRST", 5, null), item("PATROL", null, new BigDecimal("0.400000")),
                item("FINAL", 3, null)));

        MesQaInspectionRegulationPublishedVersionRespVO result =
                service.getPublishedVersion(DCC_PROJECT_ID, VERSION_ID);

        assertEquals(VERSION_ID, result.getPublishedVersionId());
        assertEquals("RETIRED", result.getLifecycleStatus());
    }

    @Test
    void getLockedVersionForOrder_returnsRetiredQaAggregateWithoutEnabledDccCheck() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(
                DccProjectCodeDO.builder().id(DCC_PROJECT_ID).status("DISABLE").build());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion()
                .setLifecycleStatus("RETIRED"));
        MesQaInspectionRegulationProcessDO first = qaProcess();
        MesQaInspectionRegulationProcessDO second = qaProcess()
                .setId(64L)
                .setProcessCode("ID-QA-002")
                .setProcessName("精洗")
                .setSort(2);
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(first, second));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(
                item("FIRST", 5, null), item("PATROL", null, new BigDecimal("0.400000")),
                item("FINAL", 3, null), item("PATROL", null, new BigDecimal("0.400000"))
                        .setId(82L).setQaProcessId(64L).setItemCode("ID-002")));

        MesQaInspectionRegulationPublishedVersionRespVO result =
                service.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, VERSION_ID);

        assertEquals(VERSION_ID, result.getPublishedVersionId());
        assertEquals("RETIRED", result.getLifecycleStatus());
        assertEquals(List.of(QA_PROCESS_ID, 64L), result.getProcesses().stream()
                .map(MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess::getQaProcessId).toList());
        assertEquals(List.of("清洗", "精洗"), result.getProcesses().stream()
                .map(MesQaInspectionRegulationPublishedVersionRespVO.InspectionProcess::getProcessName).toList());
        assertEquals(List.of("FIRST", "PATROL", "FINAL"), result.getProcesses().get(0)
                .getItems().get(0).getApplicableInspectionTypes());
    }

    @Test
    void getLockedVersionForOrder_rejectsRegulationOutsideDccProject() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setDccProjectCodeId(999L));

        ServiceException ex = assertThrows(ServiceException.class, () ->
                service.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, VERSION_ID));

        assertEquals(QA_INSPECTION_REGULATION_DCC_PROJECT_INVALID.getCode(), ex.getCode());
        verifyNoInteractions(versionMapper, processMapper, itemMapper);
    }

    @Test
    void getLockedVersionForOrder_rejectsVersionOutsideRegulation() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion()
                .setRegulationId(999L));

        ServiceException ex = assertThrows(ServiceException.class, () ->
                service.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, VERSION_ID));

        assertEquals(QA_INSPECTION_REGULATION_VERSION_NOT_EXISTS.getCode(), ex.getCode());
        verifyNoInteractions(processMapper, itemMapper);
    }

    @Test
    void getLockedVersionForOrder_rejectsDraftVersion() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion()
                .setLifecycleStatus("DRAFT"));

        ServiceException ex = assertThrows(ServiceException.class, () ->
                service.getLockedVersionForOrder(DCC_PROJECT_ID, REGULATION_ID, VERSION_ID));

        assertEquals(QA_INSPECTION_REGULATION_VERSION_NOT_PUBLISHED.getCode(), ex.getCode());
        verifyNoInteractions(processMapper, itemMapper);
    }

    @Test
    void bindingUsesSelectedProjectAndKeepsOtherProjectsIndependentWithoutMdm() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject().setProductMasterId(null));
        when(dccProjectCodeMapper.selectById(148L)).thenReturn(enabledDccProject().setId(148L).setProductMasterId(null));
        when(commonRegulationSetMapper.selectById(71L)).thenReturn(commonRegulationSet(71L, 72L));
        when(commonRegulationSetVersionMapper.selectById(72L)).thenReturn(
                MesQaCommonRegulationSetVersionDO.builder().id(72L).setId(71L)
                        .versionNo("A/1").lifecycleStatus("PUBLISHED").build());
        when(commonRegulationSetVersionMemberMapper.selectListBySetVersionId(72L)).thenReturn(List.of(
                MesQaCommonRegulationSetVersionMemberDO.builder().setVersionId(72L)
                        .regulationId(REGULATION_ID).regulationVersionId(VERSION_ID).sort(10).build()));
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setDccProjectCodeId(null).setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON));
        var request = new MesQaCommonRegulationBindReqVO();
        request.setCommonRegulationSetVersionId(72L);
        request.setDccProjectCodeId(DCC_PROJECT_ID);
        assertEquals(DCC_PROJECT_ID, service.bindCommonRegulationVersion(request).getProductDccProjectCodeId());
        request.setDccProjectCodeId(148L);
        assertEquals(148L, service.bindCommonRegulationVersion(request).getProductDccProjectCodeId());
        var bindings = ArgumentCaptor.forClass(cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation
                .MesQaCommonRegulationProductBindingDO.class);
        verify(commonRegulationProductBindingMapper, org.mockito.Mockito.times(2)).insert(bindings.capture());
        assertEquals(List.of(DCC_PROJECT_ID,148L), bindings.getAllValues().stream()
                .map(cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation.MesQaCommonRegulationProductBindingDO::getProductDccProjectCodeId).toList());
        assertTrue(bindings.getAllValues().stream().allMatch(binding -> binding.getProductId() == null));
        verify(commonRegulationProductBindingMapper).updateEnabledStatusByProjectId(DCC_PROJECT_ID, "DISABLED");
        verify(commonRegulationProductBindingMapper).updateEnabledStatusByProjectId(148L, "DISABLED");
    }

    @Test
    void bindCommonRegulationVersion_rejectsMissingSetVersionWithoutLegacyFallback() {
        DccProjectCodeDO projectCode = enabledDccProject().setProductMasterId(null);
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(projectCode);
        MesQaCommonRegulationBindReqVO reqVO = new MesQaCommonRegulationBindReqVO();
        reqVO.setDccProjectCodeId(DCC_PROJECT_ID);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.bindCommonRegulationVersion(reqVO));

        assertEquals(QA_COMMON_REGULATION_SET_INVALID.getCode(), ex.getCode());
        verifyNoInteractions(commonRegulationProductBindingMapper);
    }

    @Test
    void bindingListCreatesSeparatePublishedCompositionInRequestedOrder() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID))
                .thenReturn(enabledDccProject().setProductMasterId(null));
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON));
        when(versionMapper.selectById(82L)).thenReturn(publishedVersion().setId(82L).setRegulationId(81L));
        when(regulationMapper.selectById(81L)).thenReturn(publishedRegulation().setId(81L)
                .setCurrentVersionId(82L).setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON));
        doAnswer(invocation -> {
            invocation.<MesQaCommonRegulationSetDO>getArgument(0).setId(71L);
            return 1;
        }).when(commonRegulationSetMapper).insert(any(MesQaCommonRegulationSetDO.class));
        var editor = org.mockito.Mockito.spy(service);
        org.mockito.Mockito.doReturn(MesQaCommonRegulationSetRespVO.Version.builder().id(72L).build())
                .when(editor).saveCommonRegulationSetVersion(any(), any());
        org.mockito.Mockito.doReturn(cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo
                .MesQaCommonRegulationBindingRespVO.builder().bindingId(91L).build())
                .when(editor).bindCommonRegulationVersion(any());
        var request = bindingListRequest(List.of(82L, VERSION_ID));

        assertEquals(91L, editor.saveCommonRegulationBindingList(request).getBindingId());

        var set = ArgumentCaptor.forClass(MesQaCommonRegulationSetDO.class);
        verify(commonRegulationSetMapper).insert(set.capture());
        assertEquals("QA-COMMON-PROJECT-" + DCC_PROJECT_ID, set.getValue().getSetCode());
        var version = ArgumentCaptor.forClass(MesQaCommonRegulationSetVersionSaveReqVO.class);
        verify(editor).saveCommonRegulationSetVersion(version.capture(), any());
        assertEquals(71L, version.getValue().getSetId());
        assertEquals("PUBLISHED", version.getValue().getLifecycleStatus());
        assertEquals(List.of(82L, VERSION_ID), version.getValue().getMembers().stream()
                .map(MesQaCommonRegulationSetVersionSaveReqVO.Member::getCommonRegulationVersionId).toList());
        assertEquals(List.of(10, 20), version.getValue().getMembers().stream()
                .map(MesQaCommonRegulationSetVersionSaveReqVO.Member::getSort).toList());
        var bind = ArgumentCaptor.forClass(MesQaCommonRegulationBindReqVO.class);
        verify(editor).bindCommonRegulationVersion(bind.capture());
        assertEquals(72L, bind.getValue().getCommonRegulationSetVersionId());
        verify(commonRegulationSetMapper, never()).updateById(any(MesQaCommonRegulationSetDO.class));
    }

    @Test
    void bindingListRejectsDuplicatesBeforeAnyCompositionWrite() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID))
                .thenReturn(enabledDccProject().setProductMasterId(null));
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON));

        var failure = assertThrows(ServiceException.class,
                () -> service.saveCommonRegulationBindingList(bindingListRequest(List.of(VERSION_ID, VERSION_ID))));

        assertTrue(failure.getMessage().contains("不能重复绑定"));
        verifyNoInteractions(commonRegulationSetMapper, commonRegulationSetVersionMapper,
                commonRegulationSetVersionMemberMapper);
        verify(commonRegulationProductBindingMapper, never()).updateEnabledStatusByProjectId(any(), any());
    }

    @Test
    void bindingListRejectsUnpublishedMemberWithoutChangingSavedBinding() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID))
                .thenReturn(enabledDccProject().setProductMasterId(null));
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion().setLifecycleStatus("DRAFT"));

        var failure = assertThrows(ServiceException.class,
                () -> service.saveCommonRegulationBindingList(bindingListRequest(List.of(VERSION_ID))));

        assertEquals(QA_INSPECTION_REGULATION_VERSION_NOT_PUBLISHED.getCode(), failure.getCode());
        verifyNoInteractions(commonRegulationSetMapper, commonRegulationSetVersionMapper,
                commonRegulationSetVersionMemberMapper);
        verify(commonRegulationProductBindingMapper, never()).updateEnabledStatusByProjectId(any(), any());
    }

    @Test
    void bindingListRejectsProductQaRegulationAsCommonMember() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID))
                .thenReturn(enabledDccProject().setProductMasterId(null));
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation());

        assertThrows(ServiceException.class,
                () -> service.saveCommonRegulationBindingList(bindingListRequest(List.of(VERSION_ID))));

        verifyNoInteractions(commonRegulationSetMapper, commonRegulationSetVersionMapper,
                commonRegulationSetVersionMemberMapper);
    }

    @Test
    void unchangedBindingListKeepsSharedPublishedSetAndRetiredMemberSnapshot() {
        var current = cn.iocoder.yudao.module.mes.dal.dataobject.qa.regulation
                .MesQaCommonRegulationProductBindingDO.builder().id(91L).productDccProjectCodeId(DCC_PROJECT_ID)
                .commonRegulationSetId(71L).commonRegulationSetVersionId(72L)
                .regulationId(REGULATION_ID).regulationVersionId(VERSION_ID).bindingStatus("ENABLED").build();
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID))
                .thenReturn(enabledDccProject().setProductMasterId(null));
        when(commonRegulationProductBindingMapper.selectEnabledByProjectId(DCC_PROJECT_ID)).thenReturn(current);
        when(commonRegulationSetMapper.selectById(71L)).thenReturn(commonRegulationSet(71L, 72L));
        when(commonRegulationSetVersionMapper.selectById(72L)).thenReturn(
                MesQaCommonRegulationSetVersionDO.builder().id(72L).setId(71L)
                        .versionNo("A/3").lifecycleStatus("PUBLISHED").build());
        when(commonRegulationSetVersionMemberMapper.selectListBySetVersionId(72L)).thenReturn(List.of(
                MesQaCommonRegulationSetVersionMemberDO.builder().setVersionId(72L)
                        .regulationVersionId(VERSION_ID).sort(10).build()));
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion().setLifecycleStatus("RETIRED"));
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON));

        var saved = service.saveCommonRegulationBindingList(bindingListRequest(List.of(VERSION_ID)));

        assertEquals(91L, saved.getBindingId());
        assertEquals(72L, saved.getCommonRegulationSetVersionId());
        verify(commonRegulationSetMapper, never()).insert(any(MesQaCommonRegulationSetDO.class));
        verify(commonRegulationSetVersionMapper, never()).insert(any(MesQaCommonRegulationSetVersionDO.class));
        verify(commonRegulationProductBindingMapper, never()).updateEnabledStatusByProjectId(any(), any());
    }

    @Test
    void emptyBindingListExplicitlyUnbindsTheSelectedProduct() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID))
                .thenReturn(enabledDccProject().setProductMasterId(null));

        assertNull(service.saveCommonRegulationBindingList(bindingListRequest(List.of())));

        verify(commonRegulationProductBindingMapper).updateEnabledStatusByProjectId(DCC_PROJECT_ID, "DISABLED");
        verifyNoInteractions(commonRegulationSetMapper, commonRegulationSetVersionMapper,
                commonRegulationSetVersionMemberMapper);
    }

    private cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationBindingListSaveReqVO
            bindingListRequest(List<Long> versionIds) {
        var request = new cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo
                .MesQaCommonRegulationBindingListSaveReqVO();
        request.setDccProjectCodeId(DCC_PROJECT_ID);
        request.setCommonRegulationVersionIds(versionIds);
        request.setChangeReason("绑定列表测试");
        return request;
    }

    @Test
    void listCommonRegulationSets_exposesMemberFinalInspectionSnapshot() {
        long setId = 71L;
        long setVersionId = 72L;
        long memberId = 73L;
        when(commonRegulationSetMapper.selectListOrderByCode())
                .thenReturn(List.of(commonRegulationSet(setId, setVersionId)));
        when(commonRegulationSetVersionMapper.selectListBySetId(setId)).thenReturn(List.of(
                MesQaCommonRegulationSetVersionDO.builder()
                        .id(setVersionId)
                        .setId(setId)
                        .versionNo("B/1")
                        .lifecycleStatus(MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED)
                        .build()));
        when(commonRegulationSetVersionMemberMapper.selectListBySetVersionIds(List.of(setVersionId)))
                .thenReturn(List.of(MesQaCommonRegulationSetVersionMemberDO.builder()
                        .id(memberId)
                        .setVersionId(setVersionId)
                        .regulationId(REGULATION_ID)
                        .regulationVersionId(VERSION_ID)
                        .sort(10)
                        .memberRole("美联初包装")
                        .build()));
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(publishedRegulation()
                .setRegulationName("新版通用名称")
                .setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON));
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion()
                .setSnapshotJson("{\"regulationName\":\"旧版通用名称\"}")
                .setFinalInspectionApplicable(false)
                .setFinalInspectionNotApplicableReason("E2E验证：按压式球囊扩充压力泵过程")
                .setInspectionTypeRulesJson("[{\"key\":\"FINAL\",\"inspectionType\":\"FINAL\"," +
                        "\"label\":\"末检\",\"required\":false,\"notApplicableReason\":" +
                        "\"E2E验证：按压式球囊扩充压力泵过程\"}]"));
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(item("FIRST", 5, null)));

        List<MesQaCommonRegulationSetRespVO> result = service.listCommonRegulationSets();

        MesQaCommonRegulationSetRespVO.Member member =
                result.get(0).getVersions().get(0).getMembers().get(0);
        assertEquals("旧版通用名称", member.getCommonRegulationName());
        assertEquals(false, member.getFinalInspectionApplicable());
        assertEquals("E2E验证：按压式球囊扩充压力泵过程",
                member.getFinalInspectionNotApplicableReason());
        assertEquals("FINAL", member.getInspectionTypeRules().get(0).getKey());
        assertEquals(false, member.getInspectionTypeRules().get(0).getRequired());
        assertEquals(1, member.getProcesses().size());
    }

    @Test
    void saveCommonRegulationSetVersion_rejectsPublishedVersionMutationBeforeMemberReplace() {
        long setId = 71L;
        long setVersionId = 72L;
        when(commonRegulationSetMapper.selectById(setId)).thenReturn(commonRegulationSet(setId, setVersionId));
        when(commonRegulationSetVersionMapper.selectById(setVersionId)).thenReturn(
                MesQaCommonRegulationSetVersionDO.builder()
                        .id(setVersionId)
                        .setId(setId)
                        .versionNo("A/1")
                        .lifecycleStatus(MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED)
                        .build());
        MesQaCommonRegulationSetVersionSaveReqVO reqVO = commonSetVersionSaveRequest(setId, setVersionId);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.saveCommonRegulationSetVersion(reqVO));

        assertEquals(QA_COMMON_REGULATION_SET_INVALID.getCode(), ex.getCode());
        verify(commonRegulationSetVersionMapper, never()).updateById(any(MesQaCommonRegulationSetVersionDO.class));
        verify(commonRegulationSetVersionMemberMapper, never()).deleteBySetVersionId(setVersionId);
        verify(commonRegulationSetVersionMemberMapper, never())
                .insert((MesQaCommonRegulationSetVersionMemberDO)
                        any(MesQaCommonRegulationSetVersionMemberDO.class));
    }

    @Test
    void deleteCommonRegulationSetVersion_rejectsCurrentPublishedVersion() {
        long setId = 71L;
        long setVersionId = 72L;
        when(commonRegulationSetVersionMapper.selectById(setVersionId)).thenReturn(
                MesQaCommonRegulationSetVersionDO.builder()
                        .id(setVersionId)
                        .setId(setId)
                        .versionNo("A/1")
                        .lifecycleStatus(MesQaCommonRegulationSetVersionDO.STATUS_PUBLISHED)
                        .build());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.deleteCommonRegulationSetVersion(setVersionId));

        assertEquals(QA_COMMON_REGULATION_SET_INVALID.getCode(), ex.getCode());
        verifyNoInteractions(commonRegulationSetMapper, commonRegulationSetVersionMemberMapper,
                commonRegulationProductBindingMapper);
    }

    @Test
    void upgradeCommonSetItems_publishesNewMemberWithExplicitCreationBaseline() {
        var common = publishedRegulation().setOwnerModule(MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA_COMMON);
        when(commonRegulationSetMapper.selectById(71L)).thenReturn(commonRegulationSet(71L, 81L));
        when(commonRegulationSetVersionMapper.selectById(81L)).thenReturn(
                MesQaCommonRegulationSetVersionDO.builder().id(81L).setId(71L)
                        .lifecycleStatus("PUBLISHED").versionNo("A/1").build());
        when(commonRegulationSetVersionMemberMapper.selectListBySetVersionId(81L)).thenReturn(List.of(
                MesQaCommonRegulationSetVersionMemberDO.builder().id(91L).setVersionId(81L)
                        .regulationVersionId(VERSION_ID).build()));
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion());
        when(regulationMapper.selectById(REGULATION_ID)).thenReturn(common);
        when(regulationMapper.selectByIdForUpdate(REGULATION_ID)).thenReturn(common);
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(72L);
            return 1;
        }).when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID);
            return 1;
        }).when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));
        when(processMapper.selectListByVersionId(72L)).thenReturn(List.of(qaProcess().setRegulationVersionId(72L)));
        var upgradeService = org.mockito.Mockito.spy(service);
        org.mockito.Mockito.doReturn(MesQaCommonRegulationSetRespVO.Version.builder().id(82L).build())
                .when(upgradeService).saveCommonRegulationSetVersion(any());
        var template = validRequest();
        var member = new cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationSetItemsUpgradeReqVO.Member();
        member.setCommonRegulationId(REGULATION_ID);
        member.setSourceCommonRegulationVersionId(VERSION_ID);
        member.setCommonRegulationCode(template.getRegulationCode());
        member.setCommonRegulationName(template.getRegulationName());
        member.setVersionNo(template.getVersionNo());
        member.setFinalInspectionApplicable(template.getFinalInspectionApplicable());
        member.setInspectionTypeRules(template.getInspectionTypeRules());
        member.setProcesses(template.getProcesses());
        var request = new cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo.MesQaCommonRegulationSetItemsUpgradeReqVO();
        request.setSetId(71L);
        request.setSourceSetVersionId(81L);
        request.setVersionNo("A/2");
        request.setEffectiveDate(template.getEffectiveDate());
        request.setMembers(List.of(member));

        assertEquals(82L, upgradeService.upgradeCommonRegulationSetItems(request).getId());
        verifyNoInteractions(dccProjectCodeMapper);
        var created = ArgumentCaptor.forClass(MesQaInspectionRegulationVersionDO.class);
        verify(versionMapper).insert(created.capture());
        assertEquals(1L, created.getValue().getDraftRevision());
        assertEquals("PUBLISHED", created.getValue().getLifecycleStatus());
        var setRequest = ArgumentCaptor.forClass(MesQaCommonRegulationSetVersionSaveReqVO.class);
        verify(upgradeService).saveCommonRegulationSetVersion(setRequest.capture());
        assertEquals(72L, setRequest.getValue().getMembers().get(0).getCommonRegulationVersionId());
    }

    private static MesQaCommonRegulationSetDO commonRegulationSet(long setId, long currentVersionId) {
        return MesQaCommonRegulationSetDO.builder()
                .id(setId)
                .setCode("PKG-A")
                .setName("包装检验 A 套")
                .setStatus(MesQaCommonRegulationSetDO.STATUS_ENABLED)
                .currentVersionId(currentVersionId)
                .build();
    }

    private static MesQaCommonRegulationSetVersionSaveReqVO commonSetVersionSaveRequest(
            long setId, long setVersionId) {
        MesQaCommonRegulationSetVersionSaveReqVO reqVO = new MesQaCommonRegulationSetVersionSaveReqVO();
        reqVO.setId(setVersionId);
        reqVO.setSetId(setId);
        reqVO.setVersionNo("A/1");
        reqVO.setLifecycleStatus(MesQaCommonRegulationSetVersionDO.STATUS_DRAFT);
        MesQaCommonRegulationSetVersionSaveReqVO.Member member =
                new MesQaCommonRegulationSetVersionSaveReqVO.Member();
        member.setCommonRegulationVersionId(VERSION_ID);
        member.setSort(10);
        reqVO.setMembers(List.of(member));
        return reqVO;
    }

    @Test
    void draftSaveDoesNotCommitAssociationEdits() {
        prepareAssociationPublication();
        prepareCommonAssociation(900L, 899L);
        prepareCommonAssociation(902L, 901L);
        var request = validRequest();
        request.setCommonRegulationVersionIds(List.of(902L, 900L));

        service.saveDraft(request);

        var version = ArgumentCaptor.forClass(MesQaInspectionRegulationVersionDO.class);
        verify(versionMapper).insert(version.capture());
        assertEquals(List.of(902L, 900L), com.alibaba.fastjson.JSON.parseObject(version.getValue().getSnapshotJson())
                .getJSONArray("commonRegulationVersionIds").toJavaList(Long.class));
        verify(commonRegulationProductBindingMapper, never()).insert(any(MesQaCommonRegulationProductBindingDO.class));
        verify(commonRegulationProductBindingMapper, never()).updateEnabledStatusByProjectId(any(), any());
        verifyNoInteractions(commonRegulationSetMapper, activeOrderMapper, pqcInspectionTaskMapper);
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectById(VERSION_ID)).thenReturn(version.getValue());
        assertEquals(List.of(902L, 900L), service.getPublishedVersion(DCC_PROJECT_ID, VERSION_ID)
                .getCommonRegulationVersions().stream().map(v -> v.getCommonRegulationVersionId()).toList());
    }

    private void prepareCommonAssociation(long versionId, long regulationId) {
        var version = publishedVersion().setId(versionId).setRegulationId(regulationId);
        lenient().when(versionMapper.selectById(versionId)).thenReturn(version);
        lenient().when(versionMapper.selectByIdForUpdate(versionId)).thenReturn(version);
        when(regulationMapper.selectById(regulationId)).thenReturn(publishedRegulation().setId(regulationId)
                .setOwnerModule("MES_QA_COMMON").setCurrentVersionId(versionId));
    }

    @Test
    void draftOmittedAssociationsRetainSnapshotWhileExplicitEmptyClearsIt() {
        prepareAssociationPublication();
        prepareCommonAssociation(900L, 899L);
        var draft = publishedVersion().setVersionNo("G/1").setLifecycleStatus("DRAFT").setDraftRevision(0L)
                .setSnapshotJson("{\"commonRegulationVersionIds\":[900]}");
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID, "MES_QA"))
                .thenReturn(publishedRegulation());
        when(versionMapper.selectByRegulationIdAndVersionNoForUpdate(REGULATION_ID, "G/1")).thenReturn(draft);
        when(versionMapper.update(any(), any())).thenReturn(1);
        service.saveDraft(validRequest());
        assertEquals(List.of(900L), com.alibaba.fastjson.JSON.parseObject(draft.getSnapshotJson())
                .getJSONArray("commonRegulationVersionIds").toJavaList(Long.class));
        var clear = validRequest();
        clear.setExpectedDraftRevision(1L);
        clear.setCommonRegulationVersionIds(List.of());
        service.saveDraft(clear);
        assertEquals(List.of(), com.alibaba.fastjson.JSON.parseObject(draft.getSnapshotJson())
                .getJSONArray("commonRegulationVersionIds").toJavaList(Long.class));
        verify(commonRegulationProductBindingMapper, never()).updateEnabledStatusByProjectId(any(), any());
    }

    @Test
    void draftRejectsDuplicateAssociationsAndUnpublishedVersions() {
        prepareAssociationPublication();
        prepareCommonAssociation(900L, 899L);
        var request = validRequest();
        request.setCommonRegulationVersionIds(List.of(900L, 900L));
        assertThrows(ServiceException.class, () -> service.saveDraft(request));
        when(versionMapper.selectByIdForUpdate(900L)).thenReturn(publishedVersion().setId(900L)
                .setRegulationId(899L).setLifecycleStatus("DRAFT"));
        request.setCommonRegulationVersionIds(List.of(900L));
        assertThrows(ServiceException.class, () -> service.saveDraft(request));
        verify(versionMapper, never()).insert(any(MesQaInspectionRegulationVersionDO.class));
    }

    @Test
    void publishEmptyAssociationsUnbindsAndSnapshotsExplicitEmptyList() {
        prepareAssociationPublication();
        var request = validRequest();
        request.setCommonRegulationVersionIds(List.of());

        var published = service.publish(request);

        assertEquals(List.of(), published.getCommonRegulationVersions());
        verify(commonRegulationProductBindingMapper).updateEnabledStatusByProjectId(DCC_PROJECT_ID, "DISABLED");
        var version = ArgumentCaptor.forClass(MesQaInspectionRegulationVersionDO.class);
        verify(versionMapper).insert(version.capture());
        assertEquals(List.of(), com.alibaba.fastjson.JSON.parseObject(version.getValue().getSnapshotJson())
                .getJSONArray("commonRegulationVersionIds").toJavaList(Long.class));
    }

    @Test
    void publishAssociationsAreReturnedAndReloadedFromVersionSnapshot() {
        prepareAssociationPublication();
        when(versionMapper.selectById(902L)).thenReturn(publishedVersion().setId(902L).setRegulationId(901L));
        when(versionMapper.selectByIdForUpdate(902L)).thenReturn(publishedVersion().setId(902L).setRegulationId(901L));
        when(regulationMapper.selectById(901L)).thenReturn(publishedRegulation().setId(901L)
                .setOwnerModule("MES_QA_COMMON").setCurrentVersionId(902L));
        var editor = org.mockito.Mockito.spy(service);
        org.mockito.Mockito.doReturn(null).when(editor).saveCommonRegulationBindingList(any());
        var request = validRequest();
        request.setCommonRegulationVersionIds(List.of(902L));

        var published = editor.publish(request);

        assertEquals(902L, published.getCommonRegulationVersions().get(0).getCommonRegulationVersionId());
        var binding = ArgumentCaptor.forClass(cn.iocoder.yudao.module.mes.controller.admin.qa.regulation.vo
                .MesQaCommonRegulationBindingListSaveReqVO.class);
        verify(editor).saveCommonRegulationBindingList(binding.capture());
        assertEquals(List.of(902L), binding.getValue().getCommonRegulationVersionIds());
        var saved = ArgumentCaptor.forClass(MesQaInspectionRegulationVersionDO.class);
        verify(versionMapper).insert(saved.capture());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectById(VERSION_ID)).thenReturn(saved.getValue());
        assertEquals(902L, service.getPublishedVersion(DCC_PROJECT_ID, VERSION_ID)
                .getCommonRegulationVersions().get(0).getCommonRegulationVersionId());
    }

    @Test
    void historicalProductAssociationKeepsCommonVersionNameAfterCommonUpgrade() {
        var request = validRequest();
        request.setCommonRegulationVersionIds(List.of(902L));
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(DCC_PROJECT_ID)).thenReturn(publishedRegulation());
        when(versionMapper.selectById(VERSION_ID)).thenReturn(publishedVersion()
                .setLifecycleStatus("RETIRED")
                .setSnapshotJson(com.alibaba.fastjson.JSON.toJSONString(request)));
        when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(item("FIRST", 5, null)));
        when(versionMapper.selectById(902L)).thenReturn(publishedVersion()
                .setId(902L).setRegulationId(901L).setVersionNo("A/8").setLifecycleStatus("RETIRED")
                .setSnapshotJson("{\"regulationName\":\"大中包装原名称\"}"));
        when(regulationMapper.selectById(901L)).thenReturn(publishedRegulation().setId(901L)
                .setOwnerModule("MES_QA_COMMON").setCurrentVersionId(903L)
                .setRegulationName("大中包装升版名称"));

        var association = service.getPublishedVersion(DCC_PROJECT_ID, VERSION_ID)
                .getCommonRegulationVersions().get(0);

        assertEquals(902L, association.getCommonRegulationVersionId());
        assertEquals("A/8", association.getVersionNo());
        assertEquals("大中包装原名称", association.getCommonRegulationName());
        verifyNoInteractions(commonRegulationProductBindingMapper);
    }

    @Test
    void currentProductBindingKeepsSelectedCommonVersionNameAfterCommonUpgrade() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(commonRegulationProductBindingMapper.selectEnabledByProjectId(DCC_PROJECT_ID))
                .thenReturn(MesQaCommonRegulationProductBindingDO.builder()
                        .id(904L).productDccProjectCodeId(DCC_PROJECT_ID)
                        .regulationId(901L).regulationVersionId(902L).build());
        when(versionMapper.selectById(902L)).thenReturn(publishedVersion()
                .setId(902L).setRegulationId(901L).setVersionNo("A/8").setLifecycleStatus("RETIRED")
                .setSnapshotJson("{\"regulationName\":\"大中包装原名称\"}"));
        when(regulationMapper.selectById(901L)).thenReturn(publishedRegulation().setId(901L)
                .setOwnerModule("MES_QA_COMMON").setCurrentVersionId(903L)
                .setRegulationName("大中包装升版名称"));

        var binding = service.getCurrentCommonRegulationBinding(DCC_PROJECT_ID);

        assertEquals(902L, binding.getCommonRegulationVersionId());
        assertEquals("A/8", binding.getVersionNo());
        assertEquals("大中包装原名称", binding.getCommonRegulationName());
    }

    @Test
    void commonLibraryRejectsMissingHistoricalNameInsteadOfUsingCurrentName() {
        when(regulationMapper.selectCommonList()).thenReturn(List.of(publishedRegulation()
                .setOwnerModule("MES_QA_COMMON").setRegulationName("当前名称")));
        when(versionMapper.selectListByRegulationId(REGULATION_ID)).thenReturn(List.of(
                publishedVersion().setLifecycleStatus("RETIRED").setSnapshotJson("{}")));

        ServiceException error = assertThrows(ServiceException.class, service::listCommonRegulationReleasedVersions);

        assertEquals(cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants
                .QA_INSPECTION_REGULATION_SNAPSHOT_INVALID.getCode(), error.getCode());
        assertTrue(error.getMessage().contains("缺少发布时的规程名称"));
    }

    @Test
    void invalidAssociationStopsPublicationBeforeRetiringCurrentVersion() {
        prepareAssociationPublication();
        var request = validRequest();
        request.setCommonRegulationVersionIds(List.of(999L));

        assertThrows(ServiceException.class, () -> service.publish(request));

        verify(versionMapper, never()).updateById(any(MesQaInspectionRegulationVersionDO.class));
        verify(commonRegulationProductBindingMapper, never()).updateEnabledStatusByProjectId(any(), any());
        assertTrue(org.springframework.core.annotation.AnnotatedElementUtils.findMergedAnnotation(
                getPublishMethod(), org.springframework.transaction.annotation.Transactional.class)
                .rollbackFor().length > 0);
    }

    private static java.lang.reflect.Method getPublishMethod() {
        try {
            return MesQaInspectionRegulationServiceImpl.class.getMethod("publish", MesQaInspectionRegulationSaveReqVO.class);
        } catch (NoSuchMethodException ex) {
            throw new AssertionError(ex);
        }
    }

    private void prepareAssociationPublication() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        when(regulationMapper.selectByDccProjectCodeId(
                DCC_PROJECT_ID, MesQaInspectionRegulationDO.OWNER_MODULE_MES_QA)).thenReturn(null);
        lenient().doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationDO>getArgument(0).setId(REGULATION_ID);
            return 1;
        }).when(regulationMapper).insert(any(MesQaInspectionRegulationDO.class));
        lenient().doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationVersionDO>getArgument(0).setId(VERSION_ID);
            return 1;
        }).when(versionMapper).insert(any(MesQaInspectionRegulationVersionDO.class));
        lenient().doAnswer(invocation -> {
            invocation.<MesQaInspectionRegulationProcessDO>getArgument(0).setId(QA_PROCESS_ID);
            return 1;
        }).when(processMapper).insert(any(MesQaInspectionRegulationProcessDO.class));
        lenient().when(processMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(qaProcess()));
        lenient().when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(
                item("FIRST", 5, null), item("PATROL", null, new BigDecimal("0.400000")), item("FINAL", 3, null)));
    }

    private static DccProjectCodeDO enabledDccProject() {
        return DccProjectCodeDO.builder()
                .id(DCC_PROJECT_ID)
                .productMasterId(null)
                .projectCode("ID")
                .projectName("球囊扩张压力泵")
                .docControlNo("112")
                .status("ENABLE")
                .build();
    }

    private static MesQaInspectionRegulationDO publishedRegulation() {
        return MesQaInspectionRegulationDO.builder()
                .id(REGULATION_ID)
                .dccProjectCodeId(DCC_PROJECT_ID)
                .ownerModule("MES_QA")
                .regulationCode("PQC-ID-001")
                .regulationName("（椎体）球囊扩张压力泵组装过程检验规程")
                .lifecycleStatus("PUBLISHED")
                .currentVersionId(VERSION_ID)
                .build();
    }

    private static MesQaInspectionRegulationVersionDO publishedVersion() {
        return MesQaInspectionRegulationVersionDO.builder()
                .id(VERSION_ID)
                .regulationId(REGULATION_ID)
                .versionNo("G/0")
                .lifecycleStatus("PUBLISHED")
                .effectiveDate(LocalDate.of(2025, 9, 30))
                .publishedAt(LocalDateTime.of(2026, 8, 11, 10, 0))
                .finalInspectionApplicable(true)
                .inspectionTypeRulesJson("[{\"key\":\"FINAL\",\"inspectionType\":\"FINAL\"," +
                        "\"label\":\"末检\",\"required\":true,\"fixedQuantity\":3}]")
                .snapshotJson("{\"regulationCode\":\"PQC-ID-001\"," +
                        "\"regulationName\":\"（椎体）球囊扩张压力泵组装过程检验规程\"}")
                .build();
    }

    private static Long longProperty(Object target, String getter) {
        return (Long) property(target, getter);
    }

    private static Boolean booleanProperty(Object target, String getter) {
        return (Boolean) property(target, getter);
    }

    private static Object property(Object target, String getter) {
        try {
            Method method = target.getClass().getMethod(getter);
            return method.invoke(target);
        } catch (ReflectiveOperationException ex) {
            throw new AssertionError(target.getClass().getSimpleName() + "." + getter + " is required", ex);
        }
    }

    private static MesQaInspectionRegulationProcessDO qaProcess() {
        return MesQaInspectionRegulationProcessDO.builder()
                .id(QA_PROCESS_ID)
                .regulationVersionId(VERSION_ID)
                .processCode("ID-QA-001")
                .processName("清洗")
                .sort(1)
                .build();
    }

    private static MesQaInspectionRegulationItemDO item(
            String inspectionType, Integer quantity, BigDecimal patrolRatio) {
        return MesQaInspectionRegulationItemDO.builder()
                .id((long) inspectionType.hashCode())
                .regulationVersionId(VERSION_ID)
                .qaProcessId(QA_PROCESS_ID)
                .itemSort(1)
                .inspectionType(inspectionType)
                .itemCode("ID-001-WASH-APP")
                .itemName("外观")
                .inspectionMethod("目视检查")
                .inspectionTool("目测")
                .samplingPlanText("AQL=0.4")
                .standardText("表面清洁")
                .resultType("BOOLEAN")
                .firstInspectionQuantity(quantity)
                .inspectionLevel("I").aql(patrolRatio)
                .critical(false)
                .build();
    }

    @Test
    void publishRejectsObsoleteSplitPatrolRulesBeforePersisting() {
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());
        var request = validRequest();
        request.setInspectionTypeRules(List.of(inspectionTypeRule("FIRST", "FIRST", null),
                inspectionTypeRule("PATROL_AM", "PATROL", null), inspectionTypeRule("PATROL_PM", "PATROL", null),
                inspectionTypeRule("FINAL", "FINAL", 3)));
        var error = assertThrows(ServiceException.class, () -> service.publish(request));
        assertEquals(QA_INSPECTION_REGULATION_ITEM_INVALID.getCode(), error.getCode());
        assertTrue(error.getMessage().contains("FIRST、PATROL、FINAL"));
        verify(regulationMapper, never()).insert(any(MesQaInspectionRegulationDO.class));
        verify(versionMapper, never()).insert(any(MesQaInspectionRegulationVersionDO.class));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"FIRST", "PATROL"})
    void publishRejectsMissingEnabledTypeWithItsNameAndProcessBeforeAnyWrite(String missingType) {
        var request = requestWithoutFinalInspection();
        request.getProcesses().get(0).getItems().get(0).setApplicableInspectionTypes(
                List.of("FIRST".equals(missingType) ? "PATROL" : "FIRST"));
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());

        var error = assertThrows(ServiceException.class, () -> service.publish(request));

        assertEquals(QA_INSPECTION_REGULATION_ITEM_INVALID.getCode(), error.getCode());
        assertTrue(error.getMessage().contains("FIRST".equals(missingType) ? "首检（FIRST）" : "巡检（PATROL）"));
        assertTrue(error.getMessage().contains("清洗（ID-QA-001）"));
        verifyNoInteractions(regulationMapper, versionMapper, processMapper, itemMapper,
                itemEquipmentMapper, commonRegulationProductBindingMapper);
    }

    @Test
    void firstOnlyConfigurationStillSavesAsDraftButCannotBePublished() {
        var request = requestWithoutFinalInspection();
        request.getProcesses().get(0).getItems().get(0).setApplicableInspectionTypes(List.of("FIRST"));
        prepareAssociationPublication();

        var draft = service.saveDraft(request);

        assertEquals("DRAFT", draft.getLifecycleStatus());
        var savedVersion = ArgumentCaptor.forClass(MesQaInspectionRegulationVersionDO.class);
        verify(versionMapper).insert(savedVersion.capture());
        var saved = com.alibaba.fastjson.JSON.parseObject(savedVersion.getValue().getSnapshotJson(),
                MesQaInspectionRegulationSaveReqVO.class);
        assertEquals(List.of("FIRST"), saved.getProcesses().get(0).getItems().get(0).getApplicableInspectionTypes());
        var error = assertThrows(ServiceException.class, () -> service.publish(request));
        assertTrue(error.getMessage().contains("巡检（PATROL）"));
        verify(versionMapper, never()).updateById(any(MesQaInspectionRegulationVersionDO.class));
    }

    @Test
    void publicationAcceptsInspectionTypeCoverageDistributedAcrossProcesses() {
        var request = requestWithoutFinalInspection();
        var firstProcess = request.getProcesses().get(0);
        firstProcess.getItems().get(0).setApplicableInspectionTypes(List.of("FIRST"));
        var patrolProcess = com.alibaba.fastjson.JSON.parseObject(com.alibaba.fastjson.JSON.toJSONString(firstProcess),
                MesQaInspectionRegulationSaveReqVO.InspectionProcess.class);
        patrolProcess.setProcessCode("ID-QA-PACK").setProcessName("包装").setSort(2);
        patrolProcess.getItems().get(0).setItemCode("ID-PACK-APP").setApplicableInspectionTypes(List.of("PATROL"));
        request.setProcesses(List.of(firstProcess, patrolProcess));
        prepareAssociationPublication();
        when(itemMapper.selectListByVersionId(VERSION_ID)).thenReturn(List.of(
                item("FIRST", 5, null), item("PATROL", null, new BigDecimal("0.4"))));

        assertEquals("PUBLISHED", service.publish(request).getLifecycleStatus());

        verify(processMapper, org.mockito.Mockito.times(2)).insert(any(MesQaInspectionRegulationProcessDO.class));
    }

    @Test
    void publicationRejectsItemsWhoseInspectionRuleIsDisabled() {
        var request = requestWithoutFinalInspection();
        request.getInspectionTypeRules().get(1).setRequired(false);
        when(dccProjectCodeMapper.selectById(DCC_PROJECT_ID)).thenReturn(enabledDccProject());

        var error = assertThrows(ServiceException.class, () -> service.publish(request));

        assertTrue(error.getMessage().contains("清洗（ID-QA-001）"));
        assertTrue(error.getMessage().contains("巡检（PATROL）"));
        assertTrue(error.getMessage().contains("对应检验规则未启用"));
        verifyNoInteractions(regulationMapper, versionMapper, processMapper, itemMapper);
    }

    private static MesQaInspectionRegulationSaveReqVO requestWithoutFinalInspection() {
        var request = validRequest();
        request.setFinalInspectionApplicable(false).setFinalInspectionNotApplicableReason("本产品不适用末检");
        request.getInspectionTypeRules().get(2).setRequired(false);
        request.getProcesses().get(0).getItems().get(0).setApplicableInspectionTypes(List.of("FIRST", "PATROL"));
        return request;
    }

    private static MesQaInspectionRegulationSaveReqVO validRequest() {
        MesQaInspectionRegulationSaveReqVO reqVO = new MesQaInspectionRegulationSaveReqVO();
        reqVO.setDccProjectCodeId(DCC_PROJECT_ID);
        reqVO.setRegulationCode("PQC-ID-001");
        reqVO.setRegulationName("（椎体）球囊扩张压力泵组装过程检验规程");
        reqVO.setVersionNo("G/1");
        reqVO.setExpectedDraftRevision(0L);
        reqVO.setEffectiveDate(LocalDate.of(2026, 8, 11));
        reqVO.setFinalInspectionApplicable(true);
        reqVO.setInspectionTypeRules(List.of(
                inspectionTypeRule("FIRST", "FIRST", null),
                inspectionTypeRule("PATROL", "PATROL", null),
                inspectionTypeRule("FINAL", "FINAL", 3)));

        MesQaInspectionRegulationSaveReqVO.InspectionItem item =
                new MesQaInspectionRegulationSaveReqVO.InspectionItem();
        item.setItemSort(1);
        item.setItemCode("ID-001-WASH-APP");
        item.setItemName("外观");
        item.setInspectionMethod("目视检查");
        item.setInspectionTool("目测");
        item.setSamplingPlanText("首件：5件；AQL=0.4");
        item.setStandardText("表面清洁");
        item.setResultType("BOOLEAN");
        item.setApplicableInspectionTypes(List.of("FIRST", "PATROL", "FINAL"));
        item.setFirstInspectionQuantity(5);
        item.setFinalInspectionQuantity(3);
        item.setAql(new BigDecimal("0.400000"));
        item.setInspectionLevel("I");
        item.setCritical(false);

        MesQaInspectionRegulationSaveReqVO.InspectionProcess process =
                new MesQaInspectionRegulationSaveReqVO.InspectionProcess();
        process.setProcessCode("ID-QA-001");
        process.setProcessName("清洗");
        process.setSort(1);
        process.setItems(List.of(item));
        reqVO.setProcesses(List.of(process));
        return reqVO;
    }

    private static MesQaInspectionRegulationSaveReqVO.InspectionTypeRule inspectionTypeRule(
            String key, String type, Integer fixedQuantity) {
        MesQaInspectionRegulationSaveReqVO.InspectionTypeRule rule =
                new MesQaInspectionRegulationSaveReqVO.InspectionTypeRule();
        rule.setKey(key);
        rule.setInspectionType(type);
        rule.setLabel(key);
        rule.setRequired(true);
        rule.setFixedQuantity(fixedQuantity);
        return rule;
    }
}
