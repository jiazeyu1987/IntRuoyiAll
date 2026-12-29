package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.module.dcc.controller.admin.signature.governance.vo.SignatureGovernanceRecordRespVO;
import cn.iocoder.yudao.module.dcc.dal.mysql.signature.governance.SignatureGovernanceRecordMapper;
import cn.iocoder.yudao.module.dcc.signature.service.records.SignatureGovernanceRecordServiceImpl;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureQueryService;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.DccControlledFileSignatureExportSummaryRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.vo.DccElectronicSignatureAuthorizationAuditPageReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.vo.DccElectronicSignatureAuthorizationAuditRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.vo.DccElectronicSignatureAuthorizationPageReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.vo.DccElectronicSignatureAuthorizationRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.vo.DccElectronicSignaturePageReqVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.vo.DccElectronicSignatureRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.vo.DccSignatureAuthorizationRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.vo.DccSignatureEvidenceRespVO;
import cn.iocoder.yudao.module.dcc.controller.admin.signature.vo.DccSignatureVerifyRespVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileSignatureBindingDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileSignatureDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccElectronicSignatureAuthorizationAuditDO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccElectronicSignatureAuthorizationDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileSignatureMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileSignatureReissueLogMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccElectronicSignatureAuthorizationAuditMapper;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccElectronicSignatureAuthorizationMapper;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.api.permission.dto.ApprovalAuthorityRevisionDTO;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_AUTH_REASON_REQUIRED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_EXPORT_BLOCKED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_BINDING_MIGRATION_BLOCKED;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.CALLS_REAL_METHODS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class DccElectronicSignatureManagementServiceTest extends BaseMockitoUnitTest {

    @Mock
    private DccControlledFileQueryService controlledFileQueryService;

    @Mock
    private DccControlledFileSignatureMapper signatureMapper;
    @Mock
    private DccControlledFileSignatureReissueLogMapper signatureReissueLogMapper;
    @Mock
    private DccControlledFileMapper controlledFileMapper;
    @Mock
    private DccElectronicSignatureAuthorizationMapper authorizationMapper;
    @Mock
    private DccElectronicSignatureAuthorizationAuditMapper authorizationAuditMapper;
    @Mock
    private cn.iocoder.yudao.module.dcc.dal.mysql.file.DccSignatureAuthorizationUserMapper authorizationUserMapper;
    @Mock
    private AdminUserService adminUserService;
    @Mock
    private DeptService deptService;
    @Mock
    private DccElectronicSignatureAuthorizationService authorizationService;
    @Mock
    private DccElectronicSignatureAuthorizationAuditService authorizationAuditService;
    @Mock
    private DccSignatureEvidenceProperties signatureEvidenceProperties;
    @Mock
    private FileService fileService;
    @Mock
    private DccControlledFileSignatureBindingService signatureBindingService;
    @Mock
    private DccElectronicSignatureImageService signatureImageService;
    @Mock private ApprovalAuthorityApi authority;

    @Mock private ElectronicSignatureQueryService signatureQueryService;
    @Mock private SignatureGovernanceRecordMapper records;

    @org.junit.jupiter.api.BeforeEach
    void useUnifiedExporter() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "signatureRecords",
                new SignatureGovernanceRecordServiceImpl(records, signatureImageService, signatureQueryService));
    }

    private void expectInspection(DccControlledFileSignatureDO signature, String status) {
        when(signatureQueryService.inspect(signature.getId()))
                .thenReturn(DccSignatureInspectionFixture.inspection(signature, status, "bpm-pi-8001"));
    }

    private void expectPdfRecord(DccControlledFileSignatureDO signature, String signer) {
        var row = new SignatureGovernanceRecordRespVO();
        row.setGlobalId("UNIFIED-" + signature.getId());
        row.setSourceTable("system_electronic_signature");
        row.setSourceRecordId(signature.getId());
        row.setSourceCode("DCC");
        row.setSourceLabel("文控");
        row.setSignerName(signer);
        row.setSignerUserId(signature.getActorId());
        row.setSignedAt(signature.getSignedAt());
        row.setBusinessOccurredAt(signature.getBusinessOccurredAt());
        row.setComment(signature.getComment());
        row.setEvidenceHash("hash");
        row.setSignatureImageId(signature.getSignatureImageId());
        row.setSignatureImageFileId(signature.getSignatureImageFileId());
        row.setSignatureImageSha256(signature.getSignatureImageSha256());
        when(records.selectSignatureRecordByGlobalId(row.getGlobalId())).thenReturn(row);
    }

    @InjectMocks
    private DccElectronicSignatureManagementServiceImpl service;
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test
    void getSignaturePage_enrichesControlledFileAndActorMetadata() {
        DccElectronicSignaturePageReqVO reqVO = new DccElectronicSignaturePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        DccControlledFileSignatureDO signature = DccControlledFileSignatureDO.builder()
                .id(1L)
                .controlledFileId(900L)
                .revisionId(900L)
                .versionNo("A.1")
                .taskId("task-1")
                .actorId(99L)
                .actionType("APPROVE")
                .meaningCode("REVIEW_APPROVE")
                .signatureMode("PASSWORD")
                .comment("looks good")
                .sourceFileId(7001L)
                .sourceFileHash("0e7b12ca44fe9911")
                .controlledCopyFileId(7002L)
                .controlledCopyHashStatus("NOT_APPLICABLE")
                .controlledCopyHash("1f8c22ee44aa")
                .evidenceHash("6f2c91ab03d4aabb")
                .evidenceStatus("VALID")
                .actorNicknameSnapshot("签署时姓名")
                .fileNumberSnapshot("DCC-ORIGINAL")
                .businessOccurredAt(LocalDateTime.of(2026, 5, 15, 18, 0))
                .signedAt(LocalDateTime.of(2026, 5, 16, 19, 50, 0))
                .build();
        when(signatureMapper.selectPage(any(DccElectronicSignaturePageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(signature), 1L));
        when(controlledFileMapper.selectBatchIds(Set.of(900L))).thenReturn(List.of(
                DccControlledFileDO.builder()
                        .id(900L)
                        .title("受控文件A")
                        .fileNumber("DCC-001")
                        .status("PENDING_MATRIX_REVIEW")
                        .build()));
        when(adminUserService.getUserList(Set.of(99L))).thenReturn(List.of(
                AdminUserDO.builder()
                        .id(99L)
                        .username("auditor")
                        .nickname("审核员")
                        .build()));
        when(fileService.getFile(7001L)).thenReturn(FileDO.builder()
                .id(7001L)
                .path("dcc/source/DCC-001-A.1.pdf")
                .build());
        when(fileService.getFile(7002L)).thenReturn(FileDO.builder()
                .id(7002L)
                .path("dcc/controlled-copy/DCC-001-A.1.pdf")
                .build());

        when(controlledFileQueryService.canReadDetail(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any())).thenReturn(true, false);
        PageResult<DccElectronicSignatureRespVO> result = service.getSignaturePage(reqVO);
        assertTrue(result.getList().get(0).getCanReadDetail());
        assertFalse(result.getList().get(0).getControlledFileDeleted());
        var unreadable = service.getSignaturePage(reqVO).getList().get(0);
        assertFalse(unreadable.getCanReadDetail());
        assertFalse(unreadable.getControlledFileDeleted());

        assertEquals(1L, result.getTotal());
        assertEquals("受控文件A", result.getList().get(0).getControlledFileTitle());
        assertEquals("DCC-001", result.getList().get(0).getControlledFileNumber());
        assertEquals("DCC-ORIGINAL", result.getList().get(0).getFileNumber());
        assertEquals("签署时姓名", result.getList().get(0).getSignerName());
        assertEquals(LocalDateTime.of(2026, 5, 15, 18, 0), result.getList().get(0).getBusinessOccurredAt());
        assertEquals("auditor", result.getList().get(0).getActorUsername());
        assertEquals("审核员", result.getList().get(0).getActorNickname());
        assertEquals(900L, result.getList().get(0).getRevisionId());
        assertEquals("A.1", result.getList().get(0).getVersionNo());
        assertEquals("REVIEW_APPROVE", result.getList().get(0).getMeaningCode());
        assertEquals("6f2c91ab03d4", result.getList().get(0).getEvidenceHashShort());
        assertEquals("VALID", result.getList().get(0).getEvidenceStatus());
        assertEquals("dcc/source/DCC-001-A.1.pdf", result.getList().get(0).getSourceObjectKey());
        assertEquals("A.1", result.getList().get(0).getSourceVersionId());
        assertEquals("dcc/controlled-copy/DCC-001-A.1.pdf", result.getList().get(0).getControlledCopyObjectKey());
        assertEquals("A.1", result.getList().get(0).getControlledCopyVersionId());
    }

    @Test
    void getSignaturePage_marksPublishedUnboundEvidenceInvalid() throws Exception {
        DccElectronicSignaturePageReqVO reqVO = new DccElectronicSignaturePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        DccControlledFileDO file = signedFile();
        file.setPublishedFileId(800L);
        DccControlledFileSignatureDO signature = completeSignature(hmacSha256Hex("secret", canonicalPayload(file)));
        when(signatureMapper.selectPage(any(DccElectronicSignaturePageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(signature), 1L));
        when(controlledFileMapper.selectBatchIds(Set.of(900L))).thenReturn(List.of(file));
        when(adminUserService.getUserList(Set.of(101L))).thenReturn(List.of(
                AdminUserDO.builder().id(101L).username("auditor").nickname("审核员").build()));
        when(signatureBindingService.verifyPublishedCopyBinding(signature, file))
                .thenReturn(DccControlledFileSignatureBindingVerification.invalid("CONTROLLED_COPY_BINDING_MISSING"));

        PageResult<DccElectronicSignatureRespVO> result = service.getSignaturePage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals("INVALID", result.getList().get(0).getEvidenceStatus());
        assertEquals("INVALID", result.getList().get(0).getControlledCopyHashStatus());
    }

    @Test
    void getSignaturePage_returnsHistoricalUnboundAndValidRowsForSignerFilter() {
        DccElectronicSignaturePageReqVO reqVO = new DccElectronicSignaturePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setSignerUserId(113L);
        DccControlledFileSignatureDO historical = DccControlledFileSignatureDO.builder()
                .id(2001L)
                .controlledFileId(901L)
                .revisionId(901L)
                .versionNo("A.0")
                .taskId("history-task-return")
                .actorId(113L)
                .actorUsernameSnapshot("aoteman")
                .actorNicknameSnapshot("芋道1")
                .actionType("RETURN")
                .evidenceStatus("HISTORICAL_UNBOUND")
                .signedAt(LocalDateTime.of(2026, 5, 26, 9, 0, 0))
                .build();
        DccControlledFileSignatureDO valid = DccControlledFileSignatureDO.builder()
                .id(2002L)
                .controlledFileId(902L)
                .revisionId(902L)
                .versionNo("A.1")
                .taskId("bpm-task-review")
                .actorId(113L)
                .actorUsernameSnapshot("aoteman")
                .actorNicknameSnapshot("芋道1")
                .actionType("APPROVE")
                .meaningCode("MATRIX_REVIEW_APPROVE")
                .sourceFileHash("0e7b12ca44fe9911")
                .controlledCopyHashStatus("NOT_APPLICABLE")
                .evidencePayloadVersion("v1")
                .evidenceKeyVersion("kv1")
                .evidenceHash("6f2c91ab03d4aabb")
                .evidenceHashAlgorithm("HMAC_SHA256")
                .evidenceStatus("VALID")
                .signedAt(LocalDateTime.of(2026, 5, 26, 10, 0, 0))
                .build();
        when(signatureMapper.selectPage(any(DccElectronicSignaturePageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(historical, valid), 2L));
        when(controlledFileMapper.selectBatchIds(Set.of(901L, 902L))).thenReturn(List.of(
                DccControlledFileDO.builder()
                        .id(901L)
                        .title("历史退回文件")
                        .fileNumber("DCC-HIS-RETURN")
                        .status("ARCHIVED")
                        .build(),
                DccControlledFileDO.builder()
                        .id(902L)
                        .title("新审核文件")
                        .fileNumber("CODEX-E2E-RETURN-2440108")
                        .status("APPROVING")
                        .build()));
        when(adminUserService.getUserList(Set.of(113L))).thenReturn(List.of(
                AdminUserDO.builder()
                        .id(113L)
                        .username("aoteman")
                        .nickname("芋道1")
                        .build()));

        PageResult<DccElectronicSignatureRespVO> result = service.getSignaturePage(reqVO);

        assertEquals(2L, result.getTotal());
        assertEquals(2, result.getList().size());
        assertEquals(2001L, result.getList().get(0).getId());
        assertEquals("RETURNED", result.getList().get(0).getTaskActionResult());
        assertEquals("HISTORICAL_UNBOUND", result.getList().get(0).getEvidenceStatus());
        assertEquals(2002L, result.getList().get(1).getId());
        assertEquals("APPROVED", result.getList().get(1).getTaskActionResult());
        assertEquals("MATRIX_REVIEW_APPROVE", result.getList().get(1).getMeaningCode());
        assertEquals("VALID", result.getList().get(1).getEvidenceStatus());
    }

    @Test
    void getSignaturePage_historicalUnboundUnsupportedActionRemainsVisibleForAudit() {
        DccElectronicSignaturePageReqVO reqVO = new DccElectronicSignaturePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setSignerUserId(113L);
        DccControlledFileSignatureDO historical = DccControlledFileSignatureDO.builder()
                .id(2004L)
                .controlledFileId(906L)
                .revisionId(906L)
                .versionNo("A.0")
                .taskId("legacy-task-archive")
                .actorId(113L)
                .actorUsernameSnapshot("aoteman")
                .actorNicknameSnapshot("芋道1")
                .actionType("LEGACY_ARCHIVE")
                .evidenceStatus("HISTORICAL_UNBOUND")
                .signedAt(LocalDateTime.of(2026, 5, 26, 9, 30, 0))
                .build();
        when(signatureMapper.selectPage(any(DccElectronicSignaturePageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(historical), 1L));
        when(controlledFileMapper.selectBatchIds(Set.of(906L))).thenReturn(List.of(
                DccControlledFileDO.builder().id(906L).fileNumber("DCC-HIS-ARCHIVE").build()));
        when(adminUserService.getUserList(Set.of(113L))).thenReturn(List.of(
                AdminUserDO.builder().id(113L).username("aoteman").nickname("芋道1").build()));

        PageResult<DccElectronicSignatureRespVO> result = service.getSignaturePage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals("LEGACY_ARCHIVE", result.getList().get(0).getTaskActionResult());
        assertEquals("HISTORICAL_UNBOUND", result.getList().get(0).getEvidenceStatus());
    }

    @Test
    void getSignaturePage_validRowWithUnknownActionStillFailsFast() {
        DccElectronicSignaturePageReqVO reqVO = new DccElectronicSignaturePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setSignerUserId(113L);
        DccControlledFileSignatureDO invalidNewEvidence = DccControlledFileSignatureDO.builder()
                .id(2003L)
                .controlledFileId(902L)
                .revisionId(902L)
                .versionNo("A.1")
                .taskId("bpm-task-review")
                .actorId(113L)
                .actionType("ARCHIVE")
                .meaningCode("MATRIX_REVIEW_ARCHIVE")
                .evidenceHash("6f2c91ab03d4aabb")
                .evidenceStatus("VALID")
                .signedAt(LocalDateTime.of(2026, 5, 26, 10, 0, 0))
                .build();
        when(signatureMapper.selectPage(any(DccElectronicSignaturePageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(invalidNewEvidence), 1L));
        when(controlledFileMapper.selectBatchIds(Set.of(902L))).thenReturn(List.of(
                DccControlledFileDO.builder()
                        .id(902L)
                        .title("新审核文件")
                        .fileNumber("CODEX-E2E-RETURN-2440108")
                        .status("APPROVING")
                        .build()));
        when(adminUserService.getUserList(Set.of(113L))).thenReturn(List.of(
                AdminUserDO.builder()
                        .id(113L)
                        .username("aoteman")
                        .nickname("芋道1")
                        .build()));

        assertServiceException(() -> service.getSignaturePage(reqVO), CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
    }

    @Test
    void getSignaturePage_rejectsUnpagedAndMalformedRequestsBeforeQuery() {
        DccElectronicSignaturePageReqVO request = new DccElectronicSignaturePageReqVO();
        request.setPageSize(PageParam.PAGE_SIZE_NONE);
        org.junit.jupiter.api.Assertions.assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.getSignaturePage(request));
        request.setPageSize(10);
        request.setListFilters("[{not-json]");
        org.junit.jupiter.api.Assertions.assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.getSignaturePage(request));
        verify(signatureMapper, never()).selectPage(any(DccElectronicSignaturePageReqVO.class));
        verify(signatureMapper, never()).selectFilterCandidates(any(), any(), any(), anyInt());
    }

    @Test
    void signatureFilterKeyset_preservesTiedAndNullSignedAtWithoutDuplicates() throws Exception {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                DccControlledFileSignatureDO.class);
        DccControlledFileSignatureMapper mapper = org.mockito.Mockito.mock(DccControlledFileSignatureMapper.class,
                withSettings().defaultAnswer(CALLS_REAL_METHODS));
        try (java.sql.Connection connection = java.sql.DriverManager.getConnection("jdbc:h2:mem:signature_filter_keyset;MODE=MySQL", "sa", "")) {
            connection.createStatement().execute("CREATE TABLE dcc_controlled_file_signature (id BIGINT PRIMARY KEY,signed_at TIMESTAMP,version_no VARCHAR(20),deleted BOOLEAN DEFAULT FALSE)");
            connection.createStatement().execute("INSERT INTO dcc_controlled_file_signature(id,signed_at,version_no) VALUES (6,'2026-10-02 10:00:00','A.1'),(5,'2026-10-01 10:00:00','A.1'),(4,'2026-10-01 10:00:00','A.1'),(3,NULL,'A.1'),(2,NULL,'A.1'),(1,NULL,'B.1')");
            doAnswer(invocation -> {
                AbstractWrapper<?, ?, ?> wrapper = invocation.getArgument(0);
                String segment = wrapper.getSqlSegment();
                java.util.regex.Matcher references = java.util.regex.Pattern.compile("#\\{ew\\.paramNameValuePairs\\.([^}]+)}").matcher(segment);
                List<Object> bindings = new java.util.ArrayList<>();
                while (references.find()) bindings.add(wrapper.getParamNameValuePairs().get(references.group(1)));
                // MySQL's CHAR cast is unbounded; H2 otherwise defaults CHAR to one character.
                String sql = "SELECT id,signed_at FROM dcc_controlled_file_signature WHERE deleted=FALSE AND "
                        + references.replaceAll("?").replace(" AS CHAR)", " AS VARCHAR)");
                try (java.sql.PreparedStatement statement = connection.prepareStatement(sql)) {
                    for (int i = 0; i < bindings.size(); i++) statement.setObject(i + 1, bindings.get(i));
                    try (java.sql.ResultSet result = statement.executeQuery()) {
                        List<DccControlledFileSignatureDO> rows = new java.util.ArrayList<>();
                        while (result.next()) rows.add(DccControlledFileSignatureDO.builder().id(result.getLong(1))
                                .signedAt(result.getTimestamp(2) == null ? null : result.getTimestamp(2).toLocalDateTime()).build());
                        return rows;
                    }
                }
            }).when(mapper).selectList(any(Wrapper.class));
            DccElectronicSignaturePageReqVO request = new DccElectronicSignaturePageReqVO();
            request.setListFilters("[{\"key\":\"versionNo\",\"operator\":\"eq\",\"value\":\"A.1\"}]");
            List<Long> ids = new java.util.ArrayList<>();
            LocalDateTime cursorAt = null;
            Long cursorId = null;
            while (true) {
                List<DccControlledFileSignatureDO> batch = mapper.selectFilterCandidates(request, cursorAt, cursorId, 2);
                if (batch.isEmpty()) break;
                batch.forEach(row -> ids.add(row.getId()));
                DccControlledFileSignatureDO tail = batch.get(batch.size() - 1);
                cursorAt = tail.getSignedAt(); cursorId = tail.getId();
                assertTrue(ids.size() <= 5, "cursor must advance");
            }
            assertEquals(List.of(6L, 5L, 4L, 3L, 2L), ids);
        }
    }

    @Test
    void getSignaturePage_dynamicEvidenceFiltersCountAllBatchesWithoutRetainingAllRows() {
        DccElectronicSignaturePageReqVO request=new DccElectronicSignaturePageReqVO();
        request.setPageNo(2);request.setPageSize(10);
        request.setListFilters("[{\"key\":\"versionNo\",\"operator\":\"eq\",\"value\":\"A.1\"},{\"key\":\"evidenceSummary\",\"operator\":\"contains\",\"value\":\"校验失败\"},{\"key\":\"controlledCopyHashStatus\",\"operator\":\"eq\",\"value\":\"INVALID\"}]");
        List<DccControlledFileSignatureDO> candidates=java.util.stream.IntStream.range(0,103).mapToObj(index ->
                DccControlledFileSignatureDO.builder().id(103L-index).controlledFileId(900L).actorId(99L)
                        .versionNo("A.1").actionType("APPROVE").evidenceStatus("VALID")
                        .controlledCopyHashStatus("NOT_APPLICABLE")
                        .signedAt(LocalDateTime.of(2026,10,1,10,0).minusSeconds(index)).build()).toList();
        when(signatureMapper.selectFilterCandidates(eq(request),any(),any(),eq(100)))
                .thenReturn(candidates.subList(0,100),candidates.subList(100,103));
        DccControlledFileDO file=DccControlledFileDO.builder().id(900L).publishedFileId(777L).build();
        when(controlledFileMapper.selectBatchIds(Set.of(900L))).thenReturn(List.of(file));
        when(adminUserService.getUserList(Set.of(99L))).thenReturn(List.of(AdminUserDO.builder().id(99L).nickname("签名人").build()));
        when(signatureBindingService.verifyPublishedCopyBinding(any(),eq(file))).thenAnswer(invocation -> {
            DccControlledFileSignatureDO row=invocation.getArgument(0);
            return row.getId()%2==1 ? DccControlledFileSignatureBindingVerification.invalid("LIVE_HASH_MISMATCH")
                    : DccControlledFileSignatureBindingVerification.notApplicable();
        });
        PageResult<DccElectronicSignatureRespVO> result=service.getSignaturePage(request);
        assertEquals(52L,result.getTotal());assertEquals(10,result.getList().size());
        assertEquals(83L,result.getList().get(0).getId());assertEquals(65L,result.getList().get(9).getId());
        assertTrue(result.getList().stream().allMatch(row -> "INVALID".equals(row.getEvidenceStatus())));
        assertTrue(request.getListFilters().contains("versionNo"));
        assertFalse(request.getListFilters().contains("evidenceSummary"));
        verify(signatureBindingService,times(103)).verifyPublishedCopyBinding(any(),eq(file));
        verify(signatureMapper,times(2)).selectFilterCandidates(eq(request),any(),any(),eq(100));
        verify(signatureMapper,never()).selectPage(any(DccElectronicSignaturePageReqVO.class));
    }

    @Test
    void getSignaturePage_dynamicVerificationFailurePropagatesWithoutDefaultSuccess() {
        DccElectronicSignaturePageReqVO request=new DccElectronicSignaturePageReqVO();
        request.setListFilters("[{\"key\":\"evidenceStatus\",\"operator\":\"eq\",\"value\":\"INVALID\"}]");
        DccControlledFileSignatureDO signature=DccControlledFileSignatureDO.builder().id(1L).controlledFileId(900L).actorId(99L)
                .actionType("APPROVE").evidenceStatus("VALID").build();
        when(signatureMapper.selectFilterCandidates(eq(request),any(),any(),eq(100))).thenReturn(List.of(signature));
        DccControlledFileDO file=DccControlledFileDO.builder().id(900L).publishedFileId(777L).build();
        when(controlledFileMapper.selectBatchIds(Set.of(900L))).thenReturn(List.of(file));
        when(adminUserService.getUserList(Set.of(99L))).thenReturn(List.of());
        when(signatureBindingService.verifyPublishedCopyBinding(signature,file)).thenThrow(new IllegalStateException("object storage unavailable"));
        IllegalStateException failure=org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,()->service.getSignaturePage(request));
        assertEquals("object storage unavailable",failure.getMessage());
    }

    @Test
    void getSignaturePage_normalizesFrontendFiltersBeforeMapperQuery() {
        DccElectronicSignaturePageReqVO approvedReqVO = new DccElectronicSignaturePageReqVO();
        approvedReqVO.setPageNo(1);
        approvedReqVO.setPageSize(10);
        approvedReqVO.setSignerUserId(113L);
        approvedReqVO.setTaskActionResult("APPROVED");

        approvedReqVO.setEvidenceHashShort("6f2c91ab03d4");
        DccElectronicSignaturePageReqVO rejectedReqVO = new DccElectronicSignaturePageReqVO();
        rejectedReqVO.setPageNo(1);
        rejectedReqVO.setPageSize(10);
        rejectedReqVO.setSignerUserId(114L);
        rejectedReqVO.setTaskActionResult("REJECTED");
        DccElectronicSignaturePageReqVO returnedReqVO = new DccElectronicSignaturePageReqVO();
        returnedReqVO.setPageNo(1);
        returnedReqVO.setPageSize(10);
        returnedReqVO.setSignerUserId(115L);
        returnedReqVO.setTaskActionResult("RETURNED");
        DccElectronicSignaturePageReqVO transferredReqVO = new DccElectronicSignaturePageReqVO();
        transferredReqVO.setPageNo(1);
        transferredReqVO.setPageSize(10);
        transferredReqVO.setSignerUserId(116L);
        transferredReqVO.setTaskActionResult("TRANSFERRED");
        DccElectronicSignaturePageReqVO signAddedReqVO = new DccElectronicSignaturePageReqVO();
        signAddedReqVO.setPageNo(1);
        signAddedReqVO.setPageSize(10);
        signAddedReqVO.setSignerUserId(117L);
        signAddedReqVO.setTaskActionResult("SIGN_ADDED");
        DccElectronicSignaturePageReqVO distributionAckReqVO = new DccElectronicSignaturePageReqVO();
        distributionAckReqVO.setPageNo(1);
        distributionAckReqVO.setPageSize(10);
        distributionAckReqVO.setSignerUserId(118L);
        distributionAckReqVO.setTaskActionResult("DISTRIBUTION_ACK");
        DccElectronicSignaturePageReqVO distributionSignReqVO = new DccElectronicSignaturePageReqVO();
        distributionSignReqVO.setPageNo(1);
        distributionSignReqVO.setPageSize(10);
        distributionSignReqVO.setSignerUserId(119L);
        distributionSignReqVO.setTaskActionResult("DISTRIBUTION_SIGN");
        when(signatureMapper.selectPage(any(DccElectronicSignaturePageReqVO.class)))
                .thenReturn(PageResult.empty());

        service.getSignaturePage(approvedReqVO);
        service.getSignaturePage(rejectedReqVO);
        service.getSignaturePage(returnedReqVO);
        service.getSignaturePage(transferredReqVO);
        service.getSignaturePage(signAddedReqVO);
        service.getSignaturePage(distributionAckReqVO);
        service.getSignaturePage(distributionSignReqVO);

        ArgumentCaptor<DccElectronicSignaturePageReqVO> reqCaptor =
                ArgumentCaptor.forClass(DccElectronicSignaturePageReqVO.class);
        verify(signatureMapper, times(7)).selectPage(reqCaptor.capture());
        assertEquals(113L, reqCaptor.getAllValues().get(0).getSignerUserId());
        assertEquals("APPROVE", reqCaptor.getAllValues().get(0).getPersistentActionType());

        assertEquals("6f2c91ab03d4", reqCaptor.getAllValues().get(0).getEvidenceHashShort());
        assertEquals(114L, reqCaptor.getAllValues().get(1).getSignerUserId());
        assertEquals("REJECT", reqCaptor.getAllValues().get(1).getPersistentActionType());
        assertEquals(115L, reqCaptor.getAllValues().get(2).getSignerUserId());
        assertEquals("RETURN", reqCaptor.getAllValues().get(2).getPersistentActionType());
        assertEquals(116L, reqCaptor.getAllValues().get(3).getSignerUserId());
        assertEquals("TRANSFER", reqCaptor.getAllValues().get(3).getPersistentActionType());
        assertEquals(117L, reqCaptor.getAllValues().get(4).getSignerUserId());
        assertEquals("ADD_SIGN", reqCaptor.getAllValues().get(4).getPersistentActionType());
        assertEquals(118L, reqCaptor.getAllValues().get(5).getSignerUserId());
        assertEquals("DISTRIBUTION_ACK", reqCaptor.getAllValues().get(5).getPersistentActionType());
        assertEquals(119L, reqCaptor.getAllValues().get(6).getSignerUserId());
        assertEquals("DISTRIBUTION_SIGN", reqCaptor.getAllValues().get(6).getPersistentActionType());
    }

    @Test
    void getSignaturePage_unsupportedTaskActionResultFailsFastBeforeMapperQuery() {
        DccElectronicSignaturePageReqVO reqVO = new DccElectronicSignaturePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setTaskActionResult("CANCELLED");

        assertServiceException(() -> service.getSignaturePage(reqVO), CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);

        verify(signatureMapper, never()).selectPage(any(DccElectronicSignaturePageReqVO.class));
    }

    @Test
    void getSignaturePage_normalizesPersistentActionsForDisplay() {
        DccElectronicSignaturePageReqVO reqVO = new DccElectronicSignaturePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        DccControlledFileSignatureDO returned = DccControlledFileSignatureDO.builder()
                .id(3001L)
                .controlledFileId(903L)
                .revisionId(903L)
                .versionNo("A.1")
                .taskId("task-return")
                .actorId(113L)
                .actionType("RETURN")
                .meaningCode("MATRIX_REVIEW_RETURN")
                .evidenceHash("6f2c91ab03d4aabb")
                .evidenceStatus("VALID")
                .signedAt(LocalDateTime.of(2026, 5, 26, 10, 10, 0))
                .build();
        DccControlledFileSignatureDO transferred = DccControlledFileSignatureDO.builder()
                .id(3002L)
                .controlledFileId(904L)
                .revisionId(904L)
                .versionNo("A.1")
                .taskId("task-transfer")
                .actorId(113L)
                .actionType("TRANSFER")
                .meaningCode("MATRIX_REVIEW_TRANSFER")
                .evidenceHash("7f2c91ab03d4aabb")
                .evidenceStatus("VALID")
                .signedAt(LocalDateTime.of(2026, 5, 26, 10, 20, 0))
                .build();
        DccControlledFileSignatureDO signAdded = DccControlledFileSignatureDO.builder()
                .id(3003L)
                .controlledFileId(905L)
                .revisionId(905L)
                .versionNo("A.1")
                .taskId("task-add-sign")
                .actorId(113L)
                .actionType("ADD_SIGN")
                .meaningCode("MATRIX_REVIEW_ADD_SIGN")
                .evidenceHash("8f2c91ab03d4aabb")
                .evidenceStatus("VALID")
                .signedAt(LocalDateTime.of(2026, 5, 26, 10, 30, 0))
                .build();
        when(signatureMapper.selectPage(any(DccElectronicSignaturePageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(returned, transferred, signAdded), 3L));
        when(controlledFileMapper.selectBatchIds(Set.of(903L, 904L, 905L))).thenReturn(List.of(
                DccControlledFileDO.builder().id(903L).fileNumber("DCC-RETURN").build(),
                DccControlledFileDO.builder().id(904L).fileNumber("DCC-TRANSFER").build(),
                DccControlledFileDO.builder().id(905L).fileNumber("DCC-ADD-SIGN").build()));
        when(adminUserService.getUserList(Set.of(113L))).thenReturn(List.of(
                AdminUserDO.builder().id(113L).username("aoteman").nickname("芋道1").build()));

        PageResult<DccElectronicSignatureRespVO> result = service.getSignaturePage(reqVO);

        assertEquals(3L, result.getTotal());
        assertEquals("RETURNED", result.getList().get(0).getTaskActionResult());
        assertEquals("TRANSFERRED", result.getList().get(1).getTaskActionResult());
        assertEquals("SIGN_ADDED", result.getList().get(2).getTaskActionResult());
    }

    @Test
    void signatureMapperSelectPage_usesFrontendFilterContractInSqlConditions() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""),
                DccControlledFileSignatureDO.class);
        DccControlledFileSignatureMapper mapper = org.mockito.Mockito.mock(DccControlledFileSignatureMapper.class,
                withSettings().defaultAnswer(CALLS_REAL_METHODS));
        @SuppressWarnings({"rawtypes", "unchecked"})
        ArgumentCaptor<Wrapper<DccControlledFileSignatureDO>> wrapperCaptor =
                ArgumentCaptor.forClass((Class) Wrapper.class);
        doReturn(PageResult.empty()).when(mapper)
                .selectPage(any(PageParam.class), wrapperCaptor.capture());
        DccElectronicSignaturePageReqVO reqVO = new DccElectronicSignaturePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setSignerUserId(113L);
        reqVO.setPersistentActionType("APPROVE");
        reqVO.setControlledCopyHashStatus("NOT_APPLICABLE");
        reqVO.setEvidenceHashShort("6f2c91ab03d4");

        mapper.selectPage(reqVO);

        Wrapper<DccControlledFileSignatureDO> wrapper = wrapperCaptor.getValue();
        String sqlSegment = wrapper.getSqlSegment();
        Map<String, Object> params = ((AbstractWrapper<?, ?, ?>) wrapper).getParamNameValuePairs();
        assertTrue(sqlSegment.contains("actor_id"));
        assertTrue(sqlSegment.contains("action_type"));
        assertTrue(sqlSegment.contains("controlled_copy_hash_status"));
        assertTrue(sqlSegment.contains("evidence_hash"));
        assertTrue(sqlSegment.contains("LIKE"));
        assertTrue(params.containsValue(113L));
        assertTrue(params.containsValue("APPROVE"));
        assertTrue(params.containsValue("NOT_APPLICABLE"));
        assertTrue(params.containsValue("6f2c91ab03d4%"));
    }

    @Test
    void verifySignatureEvidence_recomputesHashWithoutMutatingSignature() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        String canonicalPayload = canonicalPayload(file);
        DccControlledFileSignatureDO signature = completeSignature(hmacSha256Hex("secret", canonicalPayload));
        when(signatureMapper.selectById(1001L)).thenReturn(signature);
        expectInspection(signature, "VALID");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);

        TenantContextHolder.setTenantId(1L);
        DccSignatureVerifyRespVO result;
        try {
            result = service.verifySignatureEvidence(1001L);
        } finally {
            TenantContextHolder.clear();
        }

        assertEquals(1001L, result.getSignatureId());
        assertEquals(signature.getEvidenceHash(), result.getStoredEvidenceHash());
        assertEquals(signature.getEvidenceHash(), result.getRecomputedEvidenceHash());
        assertEquals(signature.getEvidenceHash().substring(0, 12), result.getEvidenceHashShort());
        assertEquals("VALID", result.getVerificationStatus());
        verify(signatureMapper, never()).updateById(any(DccControlledFileSignatureDO.class));
    }

    @Test
    void verifySignatureEvidence_allowsAbsentRolesAndStillChecksHash() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        String canonicalPayload = canonicalPayload(file).replace("\"signerRoleNames\":\"质量审核员\"", "\"signerRoleNames\":\"\"");
        DccControlledFileSignatureDO signature = completeSignature(hmacSha256Hex("secret", canonicalPayload));
        signature.setActorRoleNamesSnapshot(null);
        when(signatureMapper.selectById(1001L)).thenReturn(signature);
        expectInspection(signature, "VALID");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);

        TenantContextHolder.setTenantId(1L);
        DccSignatureVerifyRespVO result;
        try {
            result = service.verifySignatureEvidence(1001L);
        } finally {
            TenantContextHolder.clear();
        }

        assertEquals(1001L, result.getSignatureId());
        assertEquals(signature.getEvidenceHash(), result.getStoredEvidenceHash());
        assertEquals(signature.getEvidenceHash(), result.getRecomputedEvidenceHash());
        assertEquals(signature.getEvidenceHash().substring(0, 12), result.getEvidenceHashShort());
        assertEquals("VALID", result.getVerificationStatus());
        signature.setActorRoleNamesSnapshot("injected-role");
        TenantContextHolder.setTenantId(1L);
        try {
            assertEquals("INVALID", service.verifySignatureEvidence(1001L).getVerificationStatus());
        } finally {
            TenantContextHolder.clear();
        }
        verify(signatureMapper, never()).updateById(any(DccControlledFileSignatureDO.class));
    }

    @Test
    void verifySignatureEvidence_detectsSourceFileContentMismatch() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        DccControlledFileSignatureDO signature = completeSignature(
                hmacSha256Hex("secret", canonicalPayload(file)));
        signature.setSourceFileId(7001L);
        when(signatureMapper.selectById(1001L)).thenReturn(signature);
        expectInspection(signature, "VALID");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(fileService.getFile(7001L)).thenReturn(FileDO.builder()
                .id(7001L).configId(7L).path("dcc/source/900.docx").build());
        when(fileService.getFileContent(7L, "dcc/source/900.docx"))
                .thenReturn("changed-source".getBytes(StandardCharsets.UTF_8));

        TenantContextHolder.setTenantId(1L);
        DccSignatureVerifyRespVO result;
        try {
            result = service.verifySignatureEvidence(1001L);
        } finally {
            TenantContextHolder.clear();
        }

        assertEquals("INVALID", result.getVerificationStatus());
        assertEquals("SOURCE_FILE_HASH_MISMATCH", result.getVerificationReason());
    }

    @Test
    void rejectsCompletionTimeDifferentFromTheUnifiedRecord() {
        var signature = completeSignature("a".repeat(64));
        when(signatureMapper.selectById(1001L)).thenReturn(signature);
        expectInspection(signature, "VALID");
        when(controlledFileMapper.selectById(900L)).thenReturn(signedFile());
        signature.setBusinessOccurredAt(signature.getSignedAt().minusDays(1));
        var evidence = service.verifySignatureEvidence(1001L);
        assertEquals("INVALID", evidence.getVerificationStatus());
        assertEquals("UNIFIED_SIGNATURE_INVALID", evidence.getVerificationReason());
    }

    @Test
    void getSignatureEvidenceDetail_returnsCanonicalPayloadAndVerificationStatus() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        String canonicalPayload = canonicalPayload(file);
        var signature = completeSignature(hmacSha256Hex("secret", canonicalPayload));
        when(signatureMapper.selectById(1001L)).thenReturn(signature);
        expectInspection(signature, "VALID");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);

        TenantContextHolder.setTenantId(1L);
        DccSignatureEvidenceRespVO result;
        try {
            result = service.getSignatureEvidenceDetail(1001L);
        } finally {
            TenantContextHolder.clear();
        }

        assertEquals(1001L, result.getSignatureId());
        assertFalse(result.getControlledFileDeleted());
        assertNull(result.getSealedSignatureVerification());
        assertEquals(canonicalPayload, result.getCanonicalPayload());
        assertEquals("VALID", result.getVerificationStatus());
        assertEquals(List.of("payloadVersion", "hashAlgorithm", "keyVersion", "tenantId", "controlledFileId",
                "fileNumber", "revisionId", "versionNo", "sourceFileHash", "controlledCopyHashStatus",
                "controlledCopyHash", "processInstanceId", "taskId", "taskActionResult", "meaningCode",
                "signerUserId", "signerUsername", "signerNickname", "signerDeptId", "signerDeptName",
                "signerPostNames", "signerRoleNames", "signaturePurpose", "authorizationBasis",
                "authenticationMethod", "signedAt", "reasonText"),
                result.getCanonicalPayloadFieldOrder());
    }

    @Test
    void getSignatureEvidenceDetail_deletedFileKeepsSnapshotsAndRealSignatureDiagnostics() {
        var signature = completeSignature("a".repeat(64));
        signature.setSourceFileId(7001L);
        signature.setControlledCopyFileId(7002L);
        signature.setControlledCopyHash("b".repeat(64));
        when(signatureMapper.selectById(1001L)).thenReturn(signature);
        expectPdfRecord(signature, "审核员");

        for (String signatureStatus : List.of("VALID", "MISMATCH", "INCOMPLETE")) {
            expectInspection(signature, signatureStatus);
            var result = service.getSignatureEvidenceDetail(1001L);

            assertTrue(result.getControlledFileDeleted());
            assertFalse(result.getCanReadDetail());
            assertEquals(1001L, result.getSignatureId());
            assertEquals("DCC-SOP-001", result.getFileNumberSnapshot());
            assertEquals("审核员", result.getActorNicknameSnapshot());
            assertEquals(signature.getSourceFileHash(), result.getSourceFileHash());
            assertEquals(signature.getControlledCopyHash(), result.getControlledCopyHash());
            assertNull(result.getSourceObjectKey());
            assertNull(result.getControlledCopyObjectKey());
            assertEquals(signature.getEvidenceHash(), result.getEvidenceHash());
            assertEquals("SOURCE_FILE_DELETED", result.getVerificationStatus());
            assertEquals("SOURCE_FILE_DELETED", result.getVerificationReason());
            assertNull(result.getCanonicalPayload());
            assertNull(result.getCanonicalPayloadFieldOrder());
            assertEquals(signatureStatus, result.getSealedSignatureVerification().verificationStatus());
            assertEquals(1001L, result.getSealedSignatureVerification().signatureId());
            assertEquals("LOCAL_DIGEST_TIME_AND_CREATION_AUDIT",
                    result.getSealedSignatureVerification().verificationScope());
            String json = cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(result);
            assertFalse(json.contains("canonicalContentJson"));
            assertFalse(json.contains("sourceTable"));
        }
        org.mockito.Mockito.verifyNoInteractions(signatureBindingService, controlledFileQueryService, fileService);
    }

    @Test
    void getSignatureEvidenceDetail_requiresAnAccessibleDccSignatureBeforeReadingSealedEvidence() {
        assertServiceException(() -> service.getSignatureEvidenceDetail(1001L),
                CONTROLLED_FILE_SIGNATURE_EVIDENCE_MISSING);
        org.mockito.Mockito.verifyNoInteractions(controlledFileMapper, records, signatureQueryService);
    }

    @Test
    void verifySignatureEvidence_deletedFileStillCannotVerifyTheFileChain() {
        when(signatureMapper.selectById(1001L)).thenReturn(completeSignature("a".repeat(64)));
        assertServiceException(() -> service.verifySignatureEvidence(1001L),
                cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_NOT_EXISTS);
        org.mockito.Mockito.verifyNoInteractions(records, signatureQueryService, signatureBindingService);
    }

    @Test
    void getSignaturePage_marksMissingFileSeparatelyFromReadPermission() {
        var reqVO = new DccElectronicSignaturePageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        var signature = completeSignature("a".repeat(64));
        signature.setSourceFileId(7001L);
        signature.setControlledCopyFileId(7002L);
        signature.setControlledCopyHash("b".repeat(64));
        when(signatureMapper.selectPage(any(DccElectronicSignaturePageReqVO.class)))
                .thenReturn(new PageResult<>(List.of(signature), 1L));
        when(controlledFileMapper.selectBatchIds(Set.of(900L))).thenReturn(List.of());
        when(adminUserService.getUserList(Set.of(101L))).thenReturn(List.of());

        var result = service.getSignaturePage(reqVO).getList().get(0);

        assertTrue(result.getControlledFileDeleted());
        assertFalse(result.getCanReadDetail());
        assertEquals("DCC-SOP-001", result.getFileNumberSnapshot());
        assertEquals(signature.getSourceFileHash(), result.getSourceFileHash());
        assertEquals(signature.getControlledCopyHash(), result.getControlledCopyHash());
        assertNull(result.getSourceObjectKey());
        assertNull(result.getControlledCopyObjectKey());
        org.mockito.Mockito.verifyNoInteractions(controlledFileQueryService, signatureBindingService, fileService);
    }

    @Test
    void getSignatureEvidenceDetail_normalizesAdditionalActionsInCanonicalPayload() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        String canonicalPayload = canonicalPayload(file, 20L, "SIGN_ADDED", "MATRIX_REVIEW_ADD_SIGN");
        DccControlledFileSignatureDO signature = completeSignature("ADD_SIGN",
                hmacSha256Hex("secret", canonicalPayload));
        signature.setMeaningCode("MATRIX_REVIEW_ADD_SIGN");
        when(signatureMapper.selectById(1001L)).thenReturn(signature);
        expectInspection(signature, "VALID");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);

        TenantContextHolder.setTenantId(1L);
        DccSignatureEvidenceRespVO result;
        try {
            result = service.getSignatureEvidenceDetail(1001L);
        } finally {
            TenantContextHolder.clear();
        }

        assertEquals(canonicalPayload, result.getCanonicalPayload());
        assertTrue(result.getCanonicalPayload().contains("\"taskActionResult\":\"SIGN_ADDED\""));
        assertEquals("VALID", result.getVerificationStatus());
    }

    @Test
    void verifySignatureEvidence_allowsNullActorDeptSnapshotWhenHashMatches() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        String canonicalPayload = canonicalPayload(file, null);
        DccControlledFileSignatureDO signature = completeSignature(hmacSha256Hex("secret", canonicalPayload));
        signature.setActorDeptIdSnapshot(null);
        signature.setActorDeptNameSnapshot(null);
        when(signatureMapper.selectById(1001L)).thenReturn(signature);
        expectInspection(signature, "VALID");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);

        TenantContextHolder.setTenantId(1L);
        DccSignatureVerifyRespVO result;
        try {
            result = service.verifySignatureEvidence(1001L);
        } finally {
            TenantContextHolder.clear();
        }

        assertEquals(signature.getEvidenceHash(), result.getRecomputedEvidenceHash());
        assertEquals("VALID", result.getVerificationStatus());
        verify(signatureMapper, never()).updateById(any(DccControlledFileSignatureDO.class));
    }

    @Test
    void getSignatureEvidenceDetail_keepsCanonicalNullDeptSnapshotWhenHashMatches() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        String canonicalPayload = canonicalPayload(file, null);
        DccControlledFileSignatureDO signature = completeSignature(hmacSha256Hex("secret", canonicalPayload));
        signature.setActorDeptIdSnapshot(null);
        signature.setActorDeptNameSnapshot(null);
        when(signatureMapper.selectById(1001L)).thenReturn(signature);
        expectInspection(signature, "VALID");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);

        TenantContextHolder.setTenantId(1L);
        DccSignatureEvidenceRespVO result;
        try {
            result = service.getSignatureEvidenceDetail(1001L);
        } finally {
            TenantContextHolder.clear();
        }

        assertEquals(canonicalPayload, result.getCanonicalPayload());
        assertTrue(result.getCanonicalPayload().contains("\"signerDeptId\":null"));
        assertEquals("VALID", result.getVerificationStatus());
    }

    @Test
    void updateAuthorization_requiresReasonAndReturnsUpdatedAuthorizationRow() {
        when(adminUserService.getUser(101L)).thenReturn(AdminUserDO.builder()
                .id(101L).username("zhangsan").nickname("张三").deptId(20L).build());
        when(deptService.getDeptList(Set.of(20L))).thenReturn(List.of(dept(20L, "质量部")));
        when(authorizationMapper.selectByUserId(101L)).thenReturn(DccElectronicSignatureAuthorizationDO.builder()
                .id(1L)
                .userId(101L)
                .electronicSignatureEnabled(Boolean.TRUE)
                .authorizationState("ENABLED")
                .failureCount(0)
                .build());
        when(authorizationAuditMapper.selectList(any())).thenReturn(List.of(DccElectronicSignatureAuthorizationAuditDO.builder()
                .targetUserId(101L)
                .operatorId(1L)
                .afterState("ENABLED")
                .reason("完成岗位电子签名授权")
                .operatedAt(LocalDateTime.of(2026, 5, 26, 13, 0, 0))
                .build()));
        when(adminUserService.getUserList(Set.of(1L))).thenReturn(List.of(AdminUserDO.builder()
                .id(1L).nickname("系统管理员").build()));

        DccSignatureAuthorizationRespVO result = service.updateAuthorization(
                101L, Boolean.TRUE, 1L, "完成岗位电子签名授权");

        assertEquals(101L, result.getUserId());
        assertEquals("张三", result.getUserName());
        assertEquals("质量部", result.getDeptName());
        assertEquals("ENABLED", result.getAuthorizationState());
        assertEquals("完成岗位电子签名授权", result.getLatestAuditReason());
        assertEquals(1L, result.getLatestAuditOperatorId());
        assertEquals("系统管理员", result.getLatestAuditOperatorName());
        verify(authorizationService).updateAuthorization(101L, true, 1L, "完成岗位电子签名授权");
    }

    @Test
    void updateAuthorization_blankReasonFailsFast() {
        assertServiceException(() -> service.updateAuthorization(101L, Boolean.TRUE, 1L, " "),
                CONTROLLED_FILE_SIGNATURE_AUTH_REASON_REQUIRED);

        verify(authorizationService, never()).updateAuthorization(any(), any(Boolean.class), any(), any());
    }

    @Test
    void unlockAuthorization_requiresReasonClearsLockAndAudits() {
        TenantContextHolder.setTenantId(7L);
        when(authority.lockTenantApprovalAuthority(7L)).thenReturn(new ApprovalAuthorityRevisionDTO(7L, 3L));
        DccElectronicSignatureAuthorizationDO locked = DccElectronicSignatureAuthorizationDO.builder()
                .id(1L)
                .userId(101L)
                .electronicSignatureEnabled(Boolean.TRUE)
                .authorizationState("LOCKED")
                .lockedUntil(LocalDateTime.of(2026, 5, 26, 14, 0, 0))
                .failureCount(5)
                .build();
        DccElectronicSignatureAuthorizationDO unlocked = DccElectronicSignatureAuthorizationDO.builder()
                .id(1L)
                .userId(101L)
                .electronicSignatureEnabled(Boolean.TRUE)
                .authorizationState("ENABLED")
                .failureCount(0)
                .build();
        when(adminUserService.getUser(101L)).thenReturn(AdminUserDO.builder()
                .id(101L).username("zhangsan").nickname("张三").build());
        when(authorizationMapper.selectByUserIdForUpdate(101L)).thenReturn(locked);
        when(authorizationMapper.selectByUserId(101L)).thenReturn(unlocked);
        when(authorizationMapper.updateById(any(DccElectronicSignatureAuthorizationDO.class))).thenReturn(1);
        when(authorizationAuditMapper.selectList(any())).thenReturn(List.of(DccElectronicSignatureAuthorizationAuditDO.builder()
                .targetUserId(101L)
                .operatorId(1L)
                .afterState("ENABLED")
                .reason("签名人完成身份复核")
                .operatedAt(LocalDateTime.of(2026, 5, 26, 13, 30, 0))
                .build()));

        DccSignatureAuthorizationRespVO result = service.unlockAuthorization(101L, 1L, "签名人完成身份复核");

        assertEquals("ENABLED", result.getAuthorizationState());
        assertFalse(result.getLocked());
        verify(authorizationAuditService).recordAuthorizationChange(any(DccElectronicSignatureAuthorizationAuditDO.class));
    }

    @Test
    void unlockAuthorization_persistFailureFailsFast() {
        TenantContextHolder.setTenantId(7L);
        when(authority.lockTenantApprovalAuthority(7L)).thenReturn(new ApprovalAuthorityRevisionDTO(7L, 3L));
        when(adminUserService.getUser(101L)).thenReturn(AdminUserDO.builder().id(101L).build());
        when(authorizationMapper.selectByUserIdForUpdate(101L)).thenReturn(DccElectronicSignatureAuthorizationDO.builder()
                .id(1L)
                .userId(101L)
                .electronicSignatureEnabled(Boolean.TRUE)
                .authorizationState("LOCKED")
                .build());
        when(authorizationMapper.updateById(any(DccElectronicSignatureAuthorizationDO.class))).thenReturn(0);

        assertServiceException(() -> service.unlockAuthorization(101L, 1L, "签名人完成身份复核"),
                CONTROLLED_FILE_SIGNATURE_PERSIST_FAILED);
    }

    @Test
    void getAuthorizationAuditPage_enrichesOperatorName() {
        DccElectronicSignatureAuthorizationAuditPageReqVO reqVO = new DccElectronicSignatureAuthorizationAuditPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        when(authorizationAuditMapper.selectAuditPage(eq(101L), eq(reqVO))).thenReturn(new PageResult<>(List.of(
                DccElectronicSignatureAuthorizationAuditDO.builder()
                        .id(61001L)
                        .targetUserId(101L)
                        .operatorId(1L)
                        .beforeState("DISABLED")
                        .afterState("ENABLED")
                        .reason("完成电子签名授权复核")
                        .operatedAt(LocalDateTime.of(2026, 5, 26, 13, 0, 0))
                        .build()), 1L));
        when(adminUserService.getUserList(Set.of(1L))).thenReturn(List.of(AdminUserDO.builder()
                .id(1L).nickname("系统管理员").build()));

        PageResult<DccElectronicSignatureAuthorizationAuditRespVO> result =
                service.getAuthorizationAuditPage(101L, reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals("系统管理员", result.getList().get(0).getOperatorName());
        assertEquals("完成电子签名授权复核", result.getList().get(0).getReason());
    }

    @Test
    void getAuthorizationAuditPage_withoutOperator_preservesAuditEvidence() {
        DccElectronicSignatureAuthorizationAuditPageReqVO reqVO = new DccElectronicSignatureAuthorizationAuditPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        LocalDateTime operatedAt = LocalDateTime.of(2026, 5, 26, 13, 0, 0);
        when(authorizationAuditMapper.selectAuditPage(eq(101L), eq(reqVO))).thenReturn(new PageResult<>(List.of(
                DccElectronicSignatureAuthorizationAuditDO.builder()
                        .id(61001L)
                        .targetUserId(101L)
                        .beforeState("DISABLED")
                        .afterState("ENABLED")
                        .reason("历史授权初始化")
                        .operatedAt(operatedAt)
                        .build()), 1L));

        PageResult<DccElectronicSignatureAuthorizationAuditRespVO> result =
                service.getAuthorizationAuditPage(101L, reqVO);

        assertEquals(1L, result.getTotal());
        DccElectronicSignatureAuthorizationAuditRespVO audit = result.getList().get(0);
        assertEquals(61001L, audit.getId());
        assertEquals(101L, audit.getTargetUserId());
        assertNull(audit.getOperatorUserId());
        assertNull(audit.getOperatorName());
        assertEquals("DISABLED", audit.getBeforeState());
        assertEquals("ENABLED", audit.getAfterState());
        assertEquals("历史授权初始化", audit.getReason());
        assertEquals(operatedAt, audit.getOperatedAt());
        verify(adminUserService, never()).getUserList(any());
    }

    @Test
    void getAuthorizationPage_returnsFailClosedStateAndAuditFields() {
        DccElectronicSignatureAuthorizationPageReqVO reqVO = new DccElectronicSignatureAuthorizationPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        AdminUserDO user = AdminUserDO.builder()
                .id(101L).username("zhangsan").nickname("张三").deptId(20L).build();
        when(authorizationUserMapper.selectAuthorizationPage(any())).thenReturn(new PageResult<>(List.of(user), 1L));
        when(authorizationMapper.selectListByUserIds(Set.of(101L))).thenReturn(List.of(DccElectronicSignatureAuthorizationDO.builder()
                .userId(101L)
                .electronicSignatureEnabled(Boolean.FALSE)
                .authorizationState("DISABLED")
                .failureCount(0)
                .build()));
        when(deptService.getDeptList(Set.of(20L))).thenReturn(List.of(dept(20L, "质量部")));
        when(authorizationAuditMapper.selectList(any())).thenReturn(List.of(DccElectronicSignatureAuthorizationAuditDO.builder()
                .targetUserId(101L)
                .operatorId(1L)
                .reason("岗位调整")
                .operatedAt(LocalDateTime.of(2026, 5, 26, 12, 0, 0))
                .build()));

        PageResult<DccElectronicSignatureAuthorizationRespVO> result = service.getAuthorizationPage(reqVO);

        assertEquals(Boolean.FALSE, result.getList().get(0).getElectronicSignatureEnabled());
        assertEquals("DISABLED", result.getList().get(0).getAuthorizationState());
        assertEquals("质量部", result.getList().get(0).getDeptName());
        assertEquals("岗位调整", result.getList().get(0).getLatestAuditReason());
    }

    @Test
    void getAuthorizationPage_preservesLatestAuditWhenOperatorIdIsNull() {
        DccElectronicSignatureAuthorizationPageReqVO reqVO = new DccElectronicSignatureAuthorizationPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        reqVO.setUsername("aoteman");
        AdminUserDO user = AdminUserDO.builder()
                .id(101L).username("aoteman").nickname("奥特曼").build();
        LocalDateTime auditAt = LocalDateTime.of(2026, 5, 26, 16, 40, 0);
        when(authorizationUserMapper.selectAuthorizationPage(any())).thenReturn(new PageResult<>(List.of(user), 1L));
        when(authorizationMapper.selectListByUserIds(Set.of(101L))).thenReturn(List.of(DccElectronicSignatureAuthorizationDO.builder()
                .userId(101L)
                .electronicSignatureEnabled(Boolean.TRUE)
                .authorizationState("ENABLED")
                .failureCount(0)
                .build()));
        when(authorizationAuditMapper.selectList(any())).thenReturn(List.of(DccElectronicSignatureAuthorizationAuditDO.builder()
                .targetUserId(101L)
                .operatorId(null)
                .reason("历史授权审计导入")
                .operatedAt(auditAt)
                .build()));

        PageResult<DccElectronicSignatureAuthorizationRespVO> result = service.getAuthorizationPage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals("ENABLED", result.getList().get(0).getAuthorizationState());
        assertEquals("历史授权审计导入", result.getList().get(0).getLatestAuditReason());
        assertEquals(auditAt, result.getList().get(0).getLatestAuditAt());
        assertNull(result.getList().get(0).getLatestAuditOperatorId());
        assertNull(result.getList().get(0).getLatestAuditOperatorName());
        verify(adminUserService, never()).getUserList(any());
    }

    @Test
    void getAuthorizationPage_usesUsernameWhenNicknameIsUnreadableMojibake() {
        DccElectronicSignatureAuthorizationPageReqVO reqVO = new DccElectronicSignatureAuthorizationPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        AdminUserDO user = AdminUserDO.builder()
                .id(102L).username("aoteman").nickname("??1").build();
        when(authorizationUserMapper.selectAuthorizationPage(any())).thenReturn(new PageResult<>(List.of(user), 1L));
        when(authorizationMapper.selectListByUserIds(Set.of(102L))).thenReturn(List.of());
        when(authorizationAuditMapper.selectList(any())).thenReturn(List.of());

        PageResult<DccElectronicSignatureAuthorizationRespVO> result = service.getAuthorizationPage(reqVO);

        assertEquals(1L, result.getTotal());
        assertEquals("??1", result.getList().get(0).getNickname());
        assertEquals("aoteman", result.getList().get(0).getUserName());
        assertEquals("aoteman", result.getList().get(0).getUsername());
    }

    @Test
    void getAuthorizationPage_treatsExpiredLockAsEnabledAndNotLocked() {
        DccElectronicSignatureAuthorizationPageReqVO reqVO = new DccElectronicSignatureAuthorizationPageReqVO();
        reqVO.setPageNo(1);
        reqVO.setPageSize(10);
        AdminUserDO user = AdminUserDO.builder()
                .id(101L).username("zhangsan").nickname("张三").deptId(20L).build();
        when(authorizationUserMapper.selectAuthorizationPage(any())).thenReturn(new PageResult<>(List.of(user), 1L));
        when(authorizationMapper.selectListByUserIds(Set.of(101L))).thenReturn(List.of(DccElectronicSignatureAuthorizationDO.builder()
                .userId(101L)
                .electronicSignatureEnabled(Boolean.TRUE)
                .authorizationState("LOCKED")
                .lockedUntil(LocalDateTime.now().minusMinutes(1))
                .failureCount(5)
                .build()));
        when(deptService.getDeptList(Set.of(20L))).thenReturn(List.of(dept(20L, "质量部")));
        when(authorizationAuditMapper.selectList(any())).thenReturn(List.of());

        PageResult<DccElectronicSignatureAuthorizationRespVO> result = service.getAuthorizationPage(reqVO);

        assertTrue(result.getList().get(0).getElectronicSignatureEnabled());
        assertEquals("ENABLED", result.getList().get(0).getAuthorizationState());
        assertFalse(result.getList().get(0).getLocked());
        assertNull(result.getList().get(0).getLockedUntil());
    }

    @Test
    void getSignatureExportSummaryBlocksWhenEvidenceInvalid() {
        when(controlledFileMapper.selectById(900L)).thenReturn(DccControlledFileDO.builder()
                .id(900L)
                .versionNo("A.1")
                .build());
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(DccControlledFileSignatureDO.builder()
                .id(1001L)
                .controlledFileId(900L)
                .revisionId(900L)
                .versionNo("A.1")
                .actionType("APPROVE")
                .meaningCode("REVIEW_APPROVE")
                .controlledCopyHashStatus("NOT_APPLICABLE")
                .evidenceHash("badc91ab03d4")
                .evidenceStatus("INVALID")
                .signedAt(LocalDateTime.of(2026, 5, 26, 14, 32, 18))
                .build()));
        expectInspection(DccControlledFileSignatureDO.builder().id(1001L).controlledFileId(900L).build(), "MISMATCH");

        DccControlledFileSignatureExportSummaryRespVO result = service.getSignatureExportSummary(900L);

        assertFalse(result.getAllRequiredEvidenceValid());
        assertEquals("SIGNATURE_EVIDENCE_INVALID", result.getBlockedReason());
        assertEquals("INVALID", result.getSignatures().get(0).getEvidenceStatus());
    }

    @Test
    void getSignatureExportSummary_recomputesHmacAndReturnsStableFailureReason() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        DccControlledFileSignatureDO signature = completeSignature("tampered-hmac");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signature));
        expectInspection(signature, "VALID");

        TenantContextHolder.setTenantId(1L);
        DccControlledFileSignatureExportSummaryRespVO result;
        try {
            result = service.getSignatureExportSummary(900L);
        } finally {
            TenantContextHolder.clear();
        }

        assertFalse(result.getAllRequiredEvidenceValid());
        assertEquals("EVIDENCE_HMAC_MISMATCH", result.getSignatures().get(0).getVerificationReason());
    }

    @Test
    void getSignatureExportSummary_publishedCopyMismatchMatchesExportDecision() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        file.setPublishedFileId(800L);
        DccControlledFileSignatureDO signature = completeSignature(hmacSha256Hex("secret", canonicalPayload(file)));
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signature));
        expectInspection(signature, "VALID");
        when(signatureBindingService.verifyPublishedCopyBinding(signature, file)).thenReturn(
                DccControlledFileSignatureBindingVerification.invalid("CONTROLLED_COPY_HASH_MISMATCH",
                        DccControlledFileSignatureBindingDO.builder()
                                .signatureId(1001L).controlledFileId(900L).controlledCopyFileId(800L)
                                .controlledCopySha256("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa")
                                .bindingEventKey("process-900").boundAt(LocalDateTime.of(2026, 5, 26, 15, 0))
                                .build()));

        TenantContextHolder.setTenantId(1L);
        try {
            DccControlledFileSignatureExportSummaryRespVO result = service.getSignatureExportSummary(900L);
            assertFalse(result.getAllRequiredEvidenceValid());
            assertEquals("CONTROLLED_COPY_HASH_MISMATCH",
                    result.getSignatures().get(0).getVerificationReason());
            assertEquals("BOUND", result.getSignatures().get(0).getControlledCopyHashStatus());
            assertEquals(800L, result.getSignatures().get(0).getControlledCopyFileId());
            assertServiceException(() -> service.exportSignatureEvidence(900L),
                    CONTROLLED_FILE_SIGNATURE_EXPORT_BLOCKED);
        } finally {
            TenantContextHolder.clear();
        }
    }

    @Test
    void exportSignatureEvidenceReturnsSystemVerifiedPdfArtifactWithReadableEvidence() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        String canonicalPayload = canonicalPayload(file);
        DccControlledFileSignatureDO signature = completeSignature(hmacSha256Hex("secret", canonicalPayload));
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signature));
        expectInspection(signature, "VALID");
        expectPdfRecord(signature, signature.getActorNicknameSnapshot());

        TenantContextHolder.setTenantId(1L);
        DccSignatureEvidenceExportArtifact artifact;
        try {
            artifact = service.exportSignatureEvidence(900L);
        } finally {
            TenantContextHolder.clear();
        }

        assertTrue(artifact.fileName().startsWith("dcc-signature-evidence-DCC-SOP-001-A.1-"));
        assertTrue(artifact.fileName().endsWith(".pdf"));
        assertEquals("application/pdf", artifact.contentType());
        assertTrue(new String(artifact.bytes(), 0, 5, StandardCharsets.US_ASCII).startsWith("%PDF-"));

        String pdfText;
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(artifact.bytes()))) {
            pdfText = new PDFTextStripper().getText(document);
        }
        assertTrue(pdfText.contains("签名编号：UNIFIED-1001"));
        assertTrue(pdfText.contains("文件编号：DCC-SOP-001"));
        assertTrue(pdfText.contains("版本：A.1"));
        assertTrue(pdfText.contains("文控证据哈希：" + signature.getEvidenceHash()));
        assertTrue(pdfText.contains("文控校验状态：VALID"));
        assertFalse(pdfText.contains("DocuSign"));
        assertFalse(pdfText.contains("外部 CA"));
    }

    @Test
    void migratePublishedCopyBindings_bindsOnlyAfterOriginalEvidenceVerification() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        when(signatureEvidenceProperties.getKeyVersion()).thenReturn("kv1");
        DccControlledFileDO file = signedFile();
        file.setStatus("ACTIVE");
        file.setPublishedFileId(800L);
        DccControlledFileSignatureDO signature = completeSignature(
                hmacSha256Hex("secret", canonicalPayload(file)));
        DccControlledFileSignatureBindingDO binding = DccControlledFileSignatureBindingDO.builder()
                .signatureId(1001L)
                .controlledFileId(900L)
                .originalEvidenceHash(signature.getEvidenceHash())
                .controlledCopyFileId(800L)
                .controlledCopyObjectKey("dcc/controlled-copy/DCC-SOP-001-A.1.pdf")
                .controlledCopySha256("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
                .bindingEventKey("historical:900:REQ-1")
                .boundAt(LocalDateTime.of(2026, 8, 13, 16, 0))
                .build();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signature));
        expectInspection(signature, "VALID");
        when(signatureBindingService.verifyPublishedCopyBinding(signature, file))
                .thenReturn(DccControlledFileSignatureBindingVerification.bound(binding));

        TenantContextHolder.setTenantId(1L);
        DccControlledFileSignatureExportSummaryRespVO result;
        try {
            result = service.migratePublishedCopyBindings(900L, 9L, "REQ-1");
        } finally {
            TenantContextHolder.clear();
        }

        assertTrue(result.getAllRequiredEvidenceValid());
        assertEquals("dcc/controlled-copy/DCC-SOP-001-A.1.pdf",
                result.getSignatures().get(0).getControlledCopyObjectKey());
        verify(signatureBindingService).bindPublishedCopy(file, 800L, 9L, "historical:900:REQ-1");
    }

    @Test
    void migratePublishedCopyBindings_rejectsUnconfiguredHistoricalKeyWithoutBinding() throws Exception {
        when(signatureEvidenceProperties.getKeyVersion()).thenReturn("kv2");
        when(signatureEvidenceProperties.getVerificationKeys()).thenReturn(Map.of());
        DccControlledFileDO file = signedFile();
        file.setStatus("ACTIVE");
        file.setPublishedFileId(800L);
        DccControlledFileSignatureDO signature = completeSignature(
                hmacSha256Hex("secret", canonicalPayload(file)));
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signature));
        expectInspection(signature, "VALID");

        assertServiceException(() -> service.migratePublishedCopyBindings(900L, 9L, "REQ-2"),
                CONTROLLED_FILE_SIGNATURE_BINDING_MIGRATION_BLOCKED,
                "签名 1001 原始证据校验失败：EVIDENCE_KEY_VERSION_NOT_CONFIGURED");
        verify(signatureBindingService, never()).bindPublishedCopy(
                any(DccControlledFileDO.class), any(Long.class), any(Long.class), any(String.class));
    }

    @Test
    void migratePublishedCopyBindings_usesExplicitHistoricalVerificationKey() throws Exception {
        when(signatureEvidenceProperties.getKeyVersion()).thenReturn("kv2");
        when(signatureEvidenceProperties.getVerificationKeys()).thenReturn(Map.of("kv1", "historical-secret"));
        DccControlledFileDO file = signedFile();
        file.setStatus("ACTIVE");
        file.setPublishedFileId(800L);
        DccControlledFileSignatureDO signature = completeSignature(
                hmacSha256Hex("historical-secret", canonicalPayload(file)));
        DccControlledFileSignatureBindingDO binding = DccControlledFileSignatureBindingDO.builder()
                .signatureId(1001L).controlledFileId(900L).controlledCopyFileId(800L)
                .controlledCopyObjectKey("dcc/controlled-copy/DCC-SOP-001-A.1.pdf")
                .controlledCopySha256("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
                .bindingEventKey("historical:900:REQ-3").boundAt(LocalDateTime.of(2026, 8, 13, 16, 0)).build();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signature));
        expectInspection(signature, "VALID");
        when(signatureBindingService.verifyPublishedCopyBinding(signature, file))
                .thenReturn(DccControlledFileSignatureBindingVerification.bound(binding));

        TenantContextHolder.setTenantId(1L);
        try {
            assertTrue(service.migratePublishedCopyBindings(900L, 9L, "REQ-3").getAllRequiredEvidenceValid());
        } finally {
            TenantContextHolder.clear();
        }
        verify(signatureBindingService).bindPublishedCopy(file, 800L, 9L, "historical:900:REQ-3");
    }

    @Test
    void reissueNeverChangesSealedSignatureOrItsBinding() {
        when(controlledFileMapper.selectById(900L)).thenReturn(signedFile());
        assertServiceException(() -> service.reissuePublishedSignatureEvidence(900L, 9L,
                "REQ-REISSUE", "申请更正"), CONTROLLED_FILE_SIGNATURE_BINDING_MIGRATION_BLOCKED,
                "统一电子签名已封存，不能修改原签名证据。如需更正，请重新履行业务签署流程。");
        org.mockito.Mockito.verifyNoInteractions(signatureMapper, signatureBindingService, signatureReissueLogMapper);
    }

    @Test
    void mismatchedUnifiedSignatureBlocksExportBeforeCopyAndPdfProcessing() {
        var signature = completeSignature("untrusted");
        when(controlledFileMapper.selectById(900L)).thenReturn(signedFile());
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signature));
        expectInspection(signature, "MISMATCH");
        assertServiceException(() -> service.exportSignatureEvidence(900L), CONTROLLED_FILE_SIGNATURE_EXPORT_BLOCKED);
        org.mockito.Mockito.verifyNoInteractions(signatureBindingService, records);
    }

    @Test
    void exportSignatureEvidence_publishedCopyBindingValidExportsWithBoundProjection() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        file.setPublishedFileId(800L);
        DccControlledFileSignatureDO signature = completeSignature(hmacSha256Hex("secret", canonicalPayload(file)));
        DccControlledFileSignatureBindingDO binding = DccControlledFileSignatureBindingDO.builder()
                .signatureId(1001L)
                .controlledFileId(900L)
                .originalEvidenceHash(signature.getEvidenceHash())
                .controlledCopyFileId(800L)
                .controlledCopySha256("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
                .bindingEventKey("dcc-finalization:900")
                .boundAt(LocalDateTime.of(2026, 5, 26, 15, 0))
                .build();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signature));
        expectInspection(signature, "VALID");
        expectPdfRecord(signature, signature.getActorNicknameSnapshot());
        when(signatureBindingService.verifyPublishedCopyBinding(signature, file))
                .thenReturn(DccControlledFileSignatureBindingVerification.bound(binding));

        TenantContextHolder.setTenantId(1L);
        DccControlledFileSignatureExportSummaryRespVO summary;
        DccSignatureEvidenceExportArtifact artifact;
        try {
            summary = service.getSignatureExportSummary(900L);
            artifact = service.exportSignatureEvidence(900L);
        } finally {
            TenantContextHolder.clear();
        }

        assertTrue(summary.getAllRequiredEvidenceValid());
        assertEquals("BOUND", summary.getSignatures().get(0).getControlledCopyHashStatus());
        assertEquals(800L, summary.getSignatures().get(0).getControlledCopyFileId());
        assertEquals("application/pdf", artifact.contentType());
    }

    @Test
    void exportSignatureEvidence_handlesFourBoundSignaturesWithRuntimeLikeFields() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        file.setPublishedFileId(800L);
        List<DccControlledFileSignatureDO> signatures = List.of(
                runtimeLikeSignature(1001L, "auditor1", "赵海辰", "审批中心入库、文控"),
                runtimeLikeSignature(1002L, "auditor2", "赵杰", "审批中心入库、排产员、文控"),
                runtimeLikeSignature(1003L, "auditor3", "赵明玥", "审批中心入库、文控"),
                runtimeLikeSignature(1004L, "auditor4", "王露雯", "DCC Distribute E2E、审批中心入库、文控、文控、文控下载")
        );
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(signatures);
        for (DccControlledFileSignatureDO signature : signatures) {
            expectInspection(signature, "VALID");
            expectPdfRecord(signature, signature.getActorNicknameSnapshot());
            DccControlledFileSignatureBindingDO binding = DccControlledFileSignatureBindingDO.builder()
                    .signatureId(signature.getId())
                    .controlledFileId(900L)
                    .originalEvidenceHash(signature.getEvidenceHash())
                    .controlledCopyFileId(800L)
                    .controlledCopyObjectKey("dcc/original/20260802/作废文件/9198354916370/stamped-approval-sample.pdf")
                    .controlledCopySha256("cd91b32d9b00123456789abcdef0123456789abcdef0123456789abcdef01234")
                    .bindingEventKey("reissue:900:REQ-REISSUE-RUNTIME")
                    .boundAt(LocalDateTime.of(2026, 8, 14, 11, 8, 54))
                    .build();
            when(signatureBindingService.verifyPublishedCopyBinding(signature, file))
                    .thenReturn(DccControlledFileSignatureBindingVerification.bound(binding));
        }

        TenantContextHolder.setTenantId(1L);
        DccSignatureEvidenceExportArtifact artifact;
        try {
            artifact = service.exportSignatureEvidence(900L);
        } finally {
            TenantContextHolder.clear();
        }

        String pdfText;
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(artifact.bytes()))) {
            pdfText = new PDFTextStripper().getText(document);
        }
        assertEquals("application/pdf", artifact.contentType());
        for (long id = 1001; id <= 1004; id++) assertTrue(pdfText.contains("签名编号：UNIFIED-" + id));
        assertTrue(pdfText.contains("王露雯"));
        assertTrue(pdfText.contains("cd91b32d9b00"));
    }

    @Test
    void exportSignatureEvidence_rejectsUnreadableCapturedImage() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        file.setPublishedFileId(800L);
        DccControlledFileSignatureDO signature = completeImageSignature(file);
        byte[] corruptPng = new byte[] {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0};
        DccControlledFileSignatureBindingDO binding = DccControlledFileSignatureBindingDO.builder()
                .signatureId(signature.getId())
                .controlledFileId(file.getId())
                .originalEvidenceHash(signature.getEvidenceHash())
                .controlledCopyFileId(800L)
                .controlledCopyObjectKey("dcc/controlled-copy/DCC-SOP-001-A.1.pdf")
                .controlledCopySha256("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
                .bindingEventKey("reissue:900:REQ-HISTORICAL-IMAGE")
                .boundAt(LocalDateTime.of(2026, 8, 14, 13, 0))
                .build();
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signature));
        expectInspection(signature, "VALID");
        expectPdfRecord(signature, signature.getActorNicknameSnapshot());
        when(signatureBindingService.verifyPublishedCopyBinding(signature, file))
                .thenReturn(DccControlledFileSignatureBindingVerification.bound(binding));
        when(signatureImageService.verifySignatureSnapshot(signature))
                .thenReturn(DccElectronicSignatureImageSnapshot.builder()
                        .imageId(501L)
                        .versionNo(3)
                        .fileId(1501L)
                        .contentType("image/png")
                        .fileSize((long) corruptPng.length)
                        .sha256("image-sha256")
                        .imageStatus("ACTIVE")
                        .verifiedStatus("VALID")
                        .content(corruptPng)
                        .build());

        when(signatureImageService.verifySignatureSnapshot(any(DccElectronicSignatureImageSnapshot.class)))
                .thenReturn(DccElectronicSignatureImageSnapshot.builder().imageId(501L).fileId(1501L)
                        .sha256("image-sha256").content(corruptPng).verifiedStatus("VALID").build());
        TenantContextHolder.setTenantId(1L);
        var error = org.junit.jupiter.api.Assertions.assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.exportSignatureEvidence(900L));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.SIGNATURE_GOVERNANCE_RECORD_PDF_EXPORT_FAILED.getCode(), error.getCode());
    }

    @Test
    void exportSignatureEvidenceUsesAccountNameWhenNicknameSnapshotIsUnreadable() throws Exception {
        when(signatureEvidenceProperties.getHmacSecret()).thenReturn("secret");
        DccControlledFileDO file = signedFile();
        String canonicalPayload = canonicalPayload(file, 20L, "APPROVED", "REVIEW_APPROVE", "??1");
        DccControlledFileSignatureDO signature = completeSignature(hmacSha256Hex("secret", canonicalPayload));
        signature.setActorNicknameSnapshot("??1");
        when(controlledFileMapper.selectById(900L)).thenReturn(file);
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(signature));
        expectInspection(signature, "VALID");
        expectPdfRecord(signature, "auditor");

        TenantContextHolder.setTenantId(1L);
        DccSignatureEvidenceExportArtifact artifact;
        try {
            artifact = service.exportSignatureEvidence(900L);
        } finally {
            TenantContextHolder.clear();
        }

        String pdfText;
        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(artifact.bytes()))) {
            pdfText = new PDFTextStripper().getText(document);
        }
        assertTrue(pdfText.contains("签名人：auditor"));
        assertFalse(pdfText.contains("签名人：??1"));
        assertTrue(pdfText.contains("签名审计信息"));
        assertTrue(pdfText.contains("签名编号：UNIFIED-1001"));
    }

    @Test
    void exportSignatureEvidenceFailsFastWhenEvidenceMissingOrInvalid() {
        when(controlledFileMapper.selectById(900L)).thenReturn(signedFile());
        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of());

        assertServiceException(() -> service.exportSignatureEvidence(900L),
                CONTROLLED_FILE_SIGNATURE_EXPORT_BLOCKED);

        when(signatureMapper.selectListByControlledFileId(900L)).thenReturn(List.of(DccControlledFileSignatureDO.builder()
                .id(1001L)
                .controlledFileId(900L)
                .revisionId(900L)
                .versionNo("A.1")
                .evidenceStatus("INVALID")
                .build()));
        expectInspection(DccControlledFileSignatureDO.builder().id(1001L).controlledFileId(900L).build(), "MISMATCH");

        assertServiceException(() -> service.exportSignatureEvidence(900L),
                CONTROLLED_FILE_SIGNATURE_EXPORT_BLOCKED);
    }

    private DccControlledFileDO signedFile() {
        return DccControlledFileDO.builder()
                .id(900L)
                .fileNumber("DCC-SOP-001")
                .fileName("成品检验规程")
                .versionNo("A.1")
                .processInstanceId("bpm-pi-8001")
                .build();
    }

    private DeptDO dept(Long id, String name) {
        DeptDO dept = new DeptDO();
        dept.setId(id);
        dept.setName(name);
        return dept;
    }

    private DccControlledFileSignatureDO completeSignature(String evidenceHash) {
        return completeSignature("APPROVE", evidenceHash);
    }

    private DccControlledFileSignatureDO completeSignature(String actionType, String evidenceHash) {
        return DccControlledFileSignatureDO.builder()
                .id(1001L)
                .controlledFileId(900L)
                .fileNumberSnapshot("DCC-SOP-001")
                .revisionId(900L)
                .versionNo("A.1")
                .taskId("bpm-task-9001")
                .actorId(101L)
                .actorUsernameSnapshot("auditor")
                .actorNicknameSnapshot("审核员")
                .actorDeptIdSnapshot(20L)
                .actorDeptNameSnapshot("质量部")
                .actorPostNamesSnapshot("QA岗位")
                .actorRoleNamesSnapshot("质量审核员")
                .signaturePurpose("REVIEW_APPROVE")
                .authorizationBasis("DCC电子签名授权启用；系统角色/岗位快照已记录")
                .authenticationMethod("PASSWORD")
                .recordVersionSnapshot("A.1")
                .recordHashSnapshot("0e7b12ca44fe")
                .snapshotStatus("CAPTURED")
                .actionType(actionType)
                .meaningCode("REVIEW_APPROVE")
                .sourceFileHash("0e7b12ca44fe")
                .sourceFileHashStatus("BOUND")
                .controlledCopyHashStatus("NOT_APPLICABLE")
                .evidencePayloadVersion("v2")
                .evidenceKeyVersion("kv1")
                .evidenceHash(evidenceHash)
                .evidenceHashAlgorithm("HMAC_SHA256")
                .evidenceStatus("VALID")
                .comment("")
                .signedAt(LocalDateTime.of(2026, 5, 26, 14, 32, 18))
                .build();
    }

    private DccControlledFileSignatureDO runtimeLikeSignature(Long id, String username, String nickname,
                                                              String roleNames) throws Exception {
        DccControlledFileDO file = signedFile();
        String payload = canonicalPayloadWithKeyVersion(file, "kv1", 20L, "APPROVED", "REVIEW_APPROVE", nickname);
        DccControlledFileSignatureDO signature = completeSignature(hmacSha256Hex("secret", payload));
        signature.setId(id);
        signature.setActorUsernameSnapshot(username);
        signature.setActorNicknameSnapshot(nickname);
        signature.setActorRoleNamesSnapshot(roleNames);
        signature.setEvidenceHash(hmacSha256Hex("secret", canonicalPayloadWithKeyVersion(file, "kv1", 20L,
                "APPROVED", "REVIEW_APPROVE", nickname, username, roleNames)));
        signature.setClientIpSnapshot("127.0.0.1");
        signature.setUserAgentSnapshot("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) HeadlessChrome/151.0.0.0 Safari/537.36");
        return signature;
    }

    private DccControlledFileSignatureDO completeImageSignature(DccControlledFileDO file) throws Exception {
        DccControlledFileSignatureDO signature = completeSignature("");
        signature.setEvidencePayloadVersion(DccControlledFileSignatureEvidenceServiceImpl.PAYLOAD_VERSION_V3_IMAGE);
        signature.setSignatureImageId(501L);
        signature.setSignatureImageVersionNo(3);
        signature.setSignatureImageFileId(1501L);
        signature.setSignatureImageSha256("image-sha256");
        signature.setSignatureImageContentType("image/png");
        signature.setSignatureImageFileSize(12L);
        signature.setSignatureImageStatusSnapshot("ACTIVE");
        signature.setSignatureImageVerifiedStatus("VALID");
        signature.setEvidenceHash(hmacSha256Hex("secret", canonicalImagePayload(file)));
        return signature;
    }

    private String canonicalImagePayload(DccControlledFileDO file) {
        return "{\"payloadVersion\":\"v3-image\",\"hashAlgorithm\":\"HMAC_SHA256\",\"keyVersion\":\"kv1\","
                + "\"tenantId\":1,\"controlledFileId\":900,\"fileNumber\":\"" + file.getFileNumber() + "\","
                + "\"revisionId\":900,\"versionNo\":\"A.1\",\"sourceFileHash\":\"0e7b12ca44fe\","
                + "\"controlledCopyHashStatus\":\"NOT_APPLICABLE\",\"controlledCopyHash\":\"\","
                + "\"signatureImageId\":501,\"signatureImageVersionNo\":3,\"signatureImageFileId\":1501,"
                + "\"signatureImageSha256\":\"image-sha256\",\"signatureImageContentType\":\"image/png\","
                + "\"signatureImageFileSize\":12,\"signatureImageStatusSnapshot\":\"ACTIVE\","
                + "\"signatureImageVerifiedStatus\":\"VALID\",\"processInstanceId\":\"bpm-pi-8001\","
                + "\"taskId\":\"bpm-task-9001\",\"taskActionResult\":\"APPROVED\","
                + "\"meaningCode\":\"REVIEW_APPROVE\",\"signerUserId\":101,\"signerUsername\":\"auditor\","
                + "\"signerNickname\":\"审核员\",\"signerDeptId\":20,\"signerDeptName\":\"质量部\","
                + "\"signerPostNames\":\"QA岗位\",\"signerRoleNames\":\"质量审核员\","
                + "\"signaturePurpose\":\"REVIEW_APPROVE\","
                + "\"authorizationBasis\":\"DCC电子签名授权启用；系统角色/岗位快照已记录\","
                + "\"authenticationMethod\":\"PASSWORD\",\"signedAt\":\"2026-05-26T14:32:18+08:00\","
                + "\"reasonText\":\"\"}";
    }

    private String canonicalPayload(DccControlledFileDO file) {
        return canonicalPayload(file, 20L);
    }

    private String canonicalPayload(DccControlledFileDO file, Long signerDeptId) {
        return canonicalPayload(file, signerDeptId, "APPROVED", "REVIEW_APPROVE");
    }

    private String canonicalPayload(DccControlledFileDO file, Long signerDeptId,
                                    String taskActionResult, String meaningCode) {
        return canonicalPayload(file, signerDeptId, taskActionResult, meaningCode, "审核员");
    }

    private String canonicalPayload(DccControlledFileDO file, Long signerDeptId,
                                     String taskActionResult, String meaningCode, String signerNickname) {
        return canonicalPayloadWithKeyVersion(file, "kv1", signerDeptId, taskActionResult, meaningCode,
                signerNickname);
    }

    private String canonicalPayloadWithKeyVersion(DccControlledFileDO file, String keyVersion) {
        return canonicalPayloadWithKeyVersion(file, keyVersion, 20L, "APPROVED", "REVIEW_APPROVE", "审核员");
    }

    private String canonicalPayloadWithKeyVersion(DccControlledFileDO file, String keyVersion, Long signerDeptId,
                                                  String taskActionResult, String meaningCode, String signerNickname) {
        return canonicalPayloadWithKeyVersion(file, keyVersion, signerDeptId, taskActionResult, meaningCode,
                signerNickname, "auditor", "质量审核员");
    }

    private String canonicalPayloadWithKeyVersion(DccControlledFileDO file, String keyVersion, Long signerDeptId,
                                                  String taskActionResult, String meaningCode, String signerNickname,
                                                  String signerUsername, String signerRoleNames) {
        return "{\"payloadVersion\":\"v2\",\"hashAlgorithm\":\"HMAC_SHA256\",\"keyVersion\":\"" + keyVersion + "\","
                + "\"tenantId\":1,\"controlledFileId\":900,\"fileNumber\":\"" + file.getFileNumber() + "\","
                + "\"revisionId\":900,\"versionNo\":\"A.1\",\"sourceFileHash\":\"0e7b12ca44fe\","
                + "\"controlledCopyHashStatus\":\"NOT_APPLICABLE\",\"controlledCopyHash\":\"\","
                + "\"processInstanceId\":\"bpm-pi-8001\",\"taskId\":\"bpm-task-9001\","
                + "\"taskActionResult\":\"" + taskActionResult + "\",\"meaningCode\":\"" + meaningCode + "\","
                + "\"signerUserId\":101,\"signerUsername\":\"" + signerUsername + "\","
                + "\"signerNickname\":\"" + signerNickname + "\",\"signerDeptId\":" + signerDeptId
                + ",\"signerDeptName\":\"" + (signerDeptId == null ? "" : "质量部") + "\","
                + "\"signerPostNames\":\"QA岗位\",\"signerRoleNames\":\"" + signerRoleNames + "\","
                + "\"signaturePurpose\":\"REVIEW_APPROVE\","
                + "\"authorizationBasis\":\"DCC电子签名授权启用；系统角色/岗位快照已记录\","
                + "\"authenticationMethod\":\"PASSWORD\""
                + ",\"signedAt\":\"2026-05-26T14:32:18+08:00\","
                + "\"reasonText\":\"\"}";
    }

    private String hmacSha256Hex(String secret, String payload) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }
}
