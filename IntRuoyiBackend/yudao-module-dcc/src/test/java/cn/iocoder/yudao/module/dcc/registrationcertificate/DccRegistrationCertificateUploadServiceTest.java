package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateProjectProductService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateProjectProduct;
import cn.iocoder.yudao.module.dcc.enums.DccProjectCodeStatusConstants;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateAccessRequestFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateFileDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateSnapshotDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.DccRegistrationCertificateVersionDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateAccessRequestMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateFileMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateSnapshotMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.DccRegistrationCertificateVersionMapper;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.association.DccRegistrationCertificateProjectCodeFileAssociationService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateBusinessClock;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCommandMutex;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateCommandService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateDraftData;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificatePrerequisiteValidator;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.notification.event.DccRegistrationCertificateBusinessEventNotifier;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadSubmitResult;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.infra.service.file.FileService;
import cn.iocoder.yudao.module.mdm.api.companyscope.MdmCompanyScopeApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.MdmEnterpriseApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.dto.MdmEnterpriseRespDTO;
import cn.iocoder.yudao.module.mdm.api.product.MdmProductApi;
import cn.iocoder.yudao.module.mdm.enums.MdmEnterpriseTypeEnum;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DccRegistrationCertificateUploadServiceTest {

    private static final Long TENANT_ID = 11L;
    private static final Long ACTOR_ID = 22L;

    @Mock
    private DccRegistrationCertificateCommandMutex commandMutex;
    @Mock
    private DccRegistrationCertificateCommandService commandService;
    @Mock
    private DccRegistrationCertificateAccessRequestMapper requestMapper;
    @Mock
    private DccRegistrationCertificateAccessRequestFileMapper requestFileMapper;
    @Mock
    private DccRegistrationCertificateFileMapper fileMapper;
    @Mock
    private DccRegistrationCertificateSnapshotMapper snapshotMapper;
    @Mock
    private DccRegistrationCertificateVersionMapper versionMapper;
    @Mock
    private DccRegistrationCertificateProjectCodeFileAssociationService projectCodeFileAssociationService;
    @Mock
    private FileService fileService;
    @Mock
    private DccProjectCodeService projectCodeService;
    @Mock
    private MdmCompanyScopeApi companyScopeApi;
    @Mock
    private MdmEnterpriseApi enterpriseApi;
    @Mock
    private DccRegistrationCertificateBusinessClock businessClock;
    @Mock
    private DccRegistrationCertificateBusinessEventNotifier businessEventNotifier;

    private DccRegistrationCertificateUploadService uploadService;

    @Mock private cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateProductBindingService productBindings;

    @Mock
    private DccRegistrationCertificateProjectProductService projectProductService;
    @Mock
    private MdmProductApi productApi;

    @org.mockito.Mock
    private cn.iocoder.yudao.module.dcc.registrationcertificate.service.handling.DccRegistrationHandlingTaskService registrationHandlingTasks;


    @BeforeEach
    void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        lenient().when(businessClock.businessDate()).thenReturn(LocalDate.of(2026, 8, 29));
        uploadService = new DccRegistrationCertificateUploadService(
                commandMutex, commandService, requestMapper, requestFileMapper, fileMapper, snapshotMapper, versionMapper,
                projectCodeFileAssociationService, fileService, projectCodeService, enterpriseApi, businessClock,
                businessEventNotifier);
        org.springframework.test.util.ReflectionTestUtils.setField(uploadService, "registrationHandlingTasks", registrationHandlingTasks);
        org.springframework.test.util.ReflectionTestUtils.setField(uploadService,"entrustedNames",org.mockito.Mockito.mock(cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService.class));
        org.springframework.test.util.ReflectionTestUtils.setField(uploadService, "productBindings", productBindings);
        var validator = new DccRegistrationCertificatePrerequisiteValidator(
                companyScopeApi, enterpriseApi, productApi, projectCodeService, businessClock);
        org.springframework.test.util.ReflectionTestUtils.setField(validator, "projectProductService", projectProductService);
        org.springframework.test.util.ReflectionTestUtils.setField(uploadService, "prerequisiteValidator", validator);
        lenient().doAnswer(invocation -> {
            Supplier<?> action = invocation.getArgument(1);
            return action.get();
        }).when(commandMutex).execute(anyString(), any());
    }

    @AfterEach
    void clearTenant() {
        TenantContextHolder.clear();
    }

    @Test void rejectsManualCatalogSelectionBeforeCreatingDraft() {
        var base = uploadCommand(1001L, "产品", false, true, List.of());
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(base.factsJson());
        facts.setCatalogDetailIds(List.of(663L));
        var command = new DccRegistrationCertificateUploadCommand(base.projectCodeId(), base.companyId(), base.productName(),
                base.certificateNo(), base.firstObtainedDate(), base.effectiveDate(), base.expiryDate(), base.classification(),
                base.entrustedProduction(), base.selfProduction(), base.entrustedEnterpriseIds(), base.remark(), base.file(),
                facts.toJson(), List.of(), List.of(), null, List.of(), null);
        assertThrows(ServiceException.class, () -> uploadService.submitUploadForApproval(TENANT_ID, ACTOR_ID, "manual-catalog", "trace", command));
        org.mockito.Mockito.verifyNoInteractions(commandService, fileService, productBindings);
    }

    @Test void selectedProjectCandidatesReturnsExactLargeIdAndDeduplicates() {
        long id = 2121453181393523290L;
        var project = DccProjectCodeDO.builder().id(id).projectCode("REAL-733")
                .projectName("Exact selected project").status(DccProjectCodeStatusConstants.ENABLE).build();
        project.setTenantId(TENANT_ID);
        when(projectCodeService.getProjectCode(ACTOR_ID, id)).thenReturn(project);
        var result = uploadService.selectedProjectCandidates(TENANT_ID, ACTOR_ID, List.of(id,id));
        assertEquals(1, result.size());
        assertEquals(id, result.get(0).get("id"));
        assertEquals("REAL-733", result.get(0).get("projectCode"));
        assertEquals("Exact selected project", result.get(0).get("projectName"));
        assertEquals(false, result.get(0).containsKey("disabled"));
        verify(projectCodeService).getProjectCode(ACTOR_ID,id);
        org.mockito.Mockito.verifyNoInteractions(productBindings);
    }

    @Test void selectedProjectCandidatesAllowsProjectWithoutProduct() {
        mockProjectCodeWithoutProductBinding();
        var row=uploadService.selectedProjectCandidates(TENANT_ID,ACTOR_ID,List.of(1001L)).get(0);
        assertEquals(false,row.containsKey("disabled"));
    }

    @Test void selectedProjectCandidatesPropagatesRevokedPermission() {
        var denied=new IllegalStateException("project access denied");
        when(projectCodeService.getProjectCode(ACTOR_ID,1001L)).thenThrow(denied);
        assertEquals(denied,assertThrows(IllegalStateException.class,()->
                uploadService.selectedProjectCandidates(TENANT_ID,ACTOR_ID,List.of(1001L))));
    }

    @ParameterizedTest
    @ValueSource(strings={"FOREIGN_TENANT","DISABLED"})
    void selectedProjectCandidatesRejectsForeignOrDisabledProject(String scenario) {
        var project=DccProjectCodeDO.builder().id(1001L).projectCode("P-1")
                .status("DISABLED".equals(scenario)?"DISABLE":DccProjectCodeStatusConstants.ENABLE).build();
        project.setTenantId("FOREIGN_TENANT".equals(scenario)?TENANT_ID+1:TENANT_ID);
        when(projectCodeService.getProjectCode(ACTOR_ID,1001L)).thenReturn(project);
        assertThrows(ServiceException.class,()->uploadService.selectedProjectCandidates(TENANT_ID,ACTOR_ID,List.of(1001L)));
    }
    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"MDM,,DOMESTIC,false", "CATALOG,,DOMESTIC,false", "MDM,701,DOMESTIC,false", "MDM,,CE,false", "MULTI,,DOMESTIC,false", "MULTI,,CE,false", "STATED,,DOMESTIC,false", "MDM,,DOMESTIC,true", "MDM,,CE,true"})
    void submitUploadBindsProjectsWithoutResolvingProducts(String productSource, Long handlingTaskId, String certificateType, boolean selfProduction) {
        mockOwnedCompany();
        if ("MDM".equals(productSource)) mockProjectCode();
        else mockProjectCodeWithoutProductBinding();
        when(requestMapper.selectByTenantAndRequestKey(TENANT_ID, "UPLOAD-KEY-1")).thenReturn(null);
        ArgumentCaptor<DccRegistrationCertificateDraftData> draft =
                ArgumentCaptor.forClass(DccRegistrationCertificateDraftData.class);
        when(commandService.createDraft(eq(TENANT_ID), eq(ACTOR_ID), eq("UPLOAD-KEY-1"), eq("TRACE-1"),
                draft.capture())).thenReturn(9001L);
        DccRegistrationCertificateVersionDO draftVersion = DccRegistrationCertificateVersionDO.builder()
                .id(9101L)
                .certificateId(9001L)
                .status("DRAFT")
                .build();
        draftVersion.setTenantId(TENANT_ID);
        when(versionMapper.selectList(any())).thenReturn(List.of(draftVersion));
        when(fileService.createFileAndReturnId(any(byte[].class), eq("registration.pdf"),
                eq("dcc/registration-certificate/upload/9001"), eq("application/pdf"))).thenReturn(9201L);
        doAnswer(invocation -> {
            DccRegistrationCertificateFileDO file = invocation.getArgument(0);
            file.setId(9301L);
            return 1;
        }).when(fileMapper).insert(any(DccRegistrationCertificateFileDO.class));
        doAnswer(invocation -> {
            DccRegistrationCertificateAccessRequestDO request = invocation.getArgument(0);
            request.setId(9401L);
            return 1;
        }).when(requestMapper).insert(any(DccRegistrationCertificateAccessRequestDO.class));
        when(requestFileMapper.insert(any(DccRegistrationCertificateAccessRequestFileDO.class))).thenReturn(1);
        when(businessClock.now()).thenReturn(LocalDateTime.of(2026, 8, 29, 10, 0));
        when(registrationHandlingTasks.resolveUploadTaskId(null, handlingTaskId)).thenReturn(handlingTaskId);

        var command = uploadCommand(1001L, 501L, "一次性使用无菌导管", true, selfProduction, List.of(301L, 302L), handlingTaskId);
        if ("MULTI".equals(productSource)) {
            var secondary=DccProjectCodeDO.builder().id(1002L).projectCode("P-002").status(DccProjectCodeStatusConstants.ENABLE).build();secondary.setTenantId(TENANT_ID);
            when(projectCodeService.getProjectCode(ACTOR_ID,1002L)).thenReturn(secondary);
            var facts=cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(command.factsJson());
            var first=facts.getProjectProduct();
            var second=new DccRegistrationCertificateProjectProduct(1002L,664L,"P664","产品乙",List.of(new DccRegistrationCertificateProjectProduct.Binding("CONFIRMED",57L)));
            facts.setProjectProducts(List.of(first,second));facts.setProjectCodeIds(List.of(1001L,1002L));
            command=new DccRegistrationCertificateUploadCommand(command.projectCodeId(),command.companyId(),"一次性使用无菌导管、产品乙",command.certificateNo(),command.firstObtainedDate(),command.effectiveDate(),command.expiryDate(),command.classification(),command.entrustedProduction(),command.selfProduction(),command.entrustedEnterpriseIds(),command.remark(),command.file(),facts.toJson(),List.of(),List.of(),null,List.of(),handlingTaskId);
        }
        if ("CE".equals(certificateType)) {
            var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(command.factsJson());
            facts.setCertificateType("CE");facts.setClassification("Class IIa");facts.setCertificateNo(null);facts.setFirstObtainedDate(null);facts.setEffectiveDate(null);
            facts.setApprovalDate(LocalDate.of(2025, 1, 1));
            facts.setProductNameEn("Test device");facts.setNotifiedBodyCode("0123");
            var rev = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.CeCertificate();
            var input = new cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.vo.DccRegistrationCertificateUploadSubmitReqVO();
            if ("MULTI".equals(productSource)) {
                facts.setClassification("Class III");
                rev.setCertificateType("EU_QMS");
                rev.setCertificateNo("QMS-001");
                var td = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.CeCertificate();
                td.setCertificateType("EU_TD");
                td.setCertificateNo("TD-002");
                td.setIssueDate(LocalDate.of(2025, 1, 2));
                facts.setCeCertificates(List.of(rev, td));
                input.setCeProductListProofFiles(List.of(new MockMultipartFile("ceProductListProofFiles", "proof.pdf",
                        "application/pdf", RegistrationCertificateMaterialFixtures.pdf("proof"))));
                when(fileService.createFileAndReturnId(any(byte[].class), eq("proof.pdf"),
                        eq("dcc/registration-certificate/upload/9101"), eq("application/pdf"))).thenReturn(9202L);
            } else {
                rev.setRevision("R04");
                rev.setCertificateNo("SIMULATION-CE-R04");
                facts.setCeCertificates(List.of(rev));
            }
            input.setCompanyId(command.companyId());
            input.setProjectCodeId(command.projectCodeId());
            input.setProductName(command.productName());
            input.setExpiryDate(command.expiryDate());
            input.setClassification(facts.getClassification());
            input.setEntrustedProduction(command.entrustedProduction());
            input.setSelfProduction(command.selfProduction());
            input.setEntrustedEnterpriseIds(command.entrustedEnterpriseIds());
            input.setRemark(command.remark());
            input.setFile(command.file());
            input.setFactsJson(facts.toJson());
            input.setHandlingTaskId(handlingTaskId);
            command = input.toCommand();
        }
        if ("STATED".equals(productSource)) {
            command = new DccRegistrationCertificateUploadCommand(command.projectCodeId(),command.companyId(),"证载产品名称",command.certificateNo(),command.firstObtainedDate(),command.effectiveDate(),command.expiryDate(),command.classification(),command.entrustedProduction(),command.selfProduction(),command.entrustedEnterpriseIds(),command.remark(),command.file(),command.factsJson(),List.of(),List.of(),null,List.of(),handlingTaskId,
                List.of(new MockMultipartFile("additionalPrimaryFiles","second.pdf","application/pdf",RegistrationCertificateMaterialFixtures.pdf("second"))));
            when(fileService.createFileAndReturnId(any(byte[].class),eq("second.pdf"),eq("dcc/registration-certificate/upload/9101"),eq("application/pdf"))).thenReturn(9202L);
        }
        if ("DOMESTIC".equals(certificateType)) command = withDomesticRequiredMaterials(command);
        var frozen = DccRegistrationCertificateSnapshotDO.builder().id(9201L).versionId(draftVersion.getId())
                .productName(command.productName()).factsJson(command.factsJson())
                .entrustedEnterprisesJson("[{\"enterpriseId\":301,\"enterpriseName\":\"受托甲\"},{\"enterpriseId\":302,\"enterpriseName\":\"受托乙\"}]")
                .build();
        frozen.setTenantId(TENANT_ID);
        when(snapshotMapper.selectListByVersionId(draftVersion.getId())).thenReturn(List.of(frozen));
        DccRegistrationCertificateUploadSubmitResult result = uploadService.submitUploadForApproval(
                TENANT_ID, ACTOR_ID, "UPLOAD-KEY-1", "TRACE-1", command);

        assertEquals(9401L, result.requestId());
        assertEquals(9001L, result.certificateId());
        assertEquals(9301L, result.businessFileId());
        assertNull(draft.getValue().productMasterId());
        assertEquals(List.of(), cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                .parse(draft.getValue().factsJson()).getCatalogDetailIds());
        verify(projectProductService, never()).resolve(any());
        assertEquals(Boolean.TRUE, cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                .parse(draft.getValue().factsJson()).getOwnProduct());
        if ("CE".equals(certificateType)) {
            var saved = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts
                    .parse(draft.getValue().factsJson());
            if ("MULTI".equals(productSource)) {
                var rows = saved.getCeCertificates();
                assertEquals(2, rows.size());
                assertEquals("EU_QMS", rows.get(0).getCertificateType());
                assertEquals("QMS-001", rows.get(0).getCertificateNo());
                assertNull(rows.get(0).getIssueDate());
                assertEquals("EU_TD", rows.get(1).getCertificateType());
                assertEquals("TD-002", rows.get(1).getCertificateNo());
                assertEquals(LocalDate.of(2025, 1, 2), rows.get(1).getIssueDate());
                assertEquals(List.of("Rev.00", "Rev.00"), rows.stream().map(row -> row.getRevision()).toList());
                var links = ArgumentCaptor.forClass(DccRegistrationCertificateAccessRequestFileDO.class);
                verify(requestFileMapper, org.mockito.Mockito.times(2)).insert(links.capture());
                assertEquals("CE_PRODUCT_LIST_PROOF", links.getAllValues().get(1).getFileKind());
            } else {
                assertEquals("SIMULATION-CE-R04", draft.getValue().certificateNo());
                assertEquals("SIMULATION-CE-R04", saved.getCertificateNo());
            }
            assertNull(draft.getValue().firstObtainedDate());
            assertEquals(LocalDate.of(2025, 1, 1), draft.getValue().effectiveDate());
        }
        assertEquals(501L, draft.getValue().ownerCompanyId());
        assertEquals("STATED".equals(productSource)?"证载产品名称":"MULTI".equals(productSource)?"一次性使用无菌导管、产品乙":"一次性使用无菌导管", draft.getValue().productName());
        if ("STATED".equals(productSource)) {
            var links = ArgumentCaptor.forClass(DccRegistrationCertificateAccessRequestFileDO.class);
            verify(requestFileMapper, org.mockito.Mockito.times(4)).insert(links.capture());
            assertEquals("REGISTRATION_CERTIFICATE",links.getAllValues().get(1).getFileKind());
            assertEquals(Boolean.TRUE,cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(links.getAllValues().get(1).getDetailJson(),java.util.Map.class).get("additional"));
        }
        assertEquals("MULTI".equals(productSource)?2:1,cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(draft.getValue().factsJson()).getProjectCodeIds().size());
        assertEquals(1001L, draft.getValue().projectCodeId());
        assertEquals(Boolean.TRUE, draft.getValue().entrustedProduction());
        assertEquals(selfProduction, draft.getValue().selfProduction());
        assertEquals(List.of(301L, 302L), draft.getValue().entrustedEnterpriseIds());
        var request = ArgumentCaptor.forClass(DccRegistrationCertificateAccessRequestDO.class);
        verify(requestMapper).insert(request.capture());
        var savedSubmission = cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(
                request.getValue().getDetailJson(), java.util.Map.class);
        assertEquals(frozen.getEntrustedEnterprisesJson(),
                ((java.util.Map<?, ?>) savedSubmission.get("draft")).get("entrustedEnterprisesJson"));
        verify(registrationHandlingTasks).bindRequest(TENANT_ID, ACTOR_ID, 1001L, 9001L, 9401L, "UPLOAD", handlingTaskId);
        if (handlingTaskId == null) verify(registrationHandlingTasks, never()).authorizesProjectUpload(anyLong(), anyLong());
    }

    @Test
    void filingWithProjectWithoutFilesReplaysTheSameDraftAndApproval() {
        mockOwnedCompany();
        mockProjectCodeWithoutProductBinding();
        String json = """
                {"projectCodeIds":[1001],"certificateType":"DOMESTIC","classification":"第一类","ownProduct":false,
                 "certificateNo":"备案-001","approvalDate":"2026-08-20"}
                """;
        var command = new DccRegistrationCertificateUploadCommand(1001L, 501L, " 备案产品 ", "备案-001",
                null, null, null, "第一类", false, true, List.of(), null, null,
                json, List.of(), List.of(), null, List.of(), null);
        var draft = ArgumentCaptor.forClass(DccRegistrationCertificateDraftData.class);
        when(commandService.createDraft(eq(TENANT_ID), eq(ACTOR_ID), eq("filing"), eq("trace"), draft.capture())).thenReturn(9002L);
        var version = DccRegistrationCertificateVersionDO.builder().id(9102L).certificateId(9002L).status("DRAFT").build();
        version.setTenantId(TENANT_ID);
        when(versionMapper.selectList(any())).thenReturn(List.of(version));
        var snapshot = DccRegistrationCertificateSnapshotDO.builder().id(9202L).versionId(9102L)
                .productName("备案产品").factsJson(json).entrustedEnterprisesJson("[]").build();
        snapshot.setTenantId(TENANT_ID);
        when(snapshotMapper.selectListByVersionId(9102L)).thenReturn(List.of(snapshot));
        var request = ArgumentCaptor.forClass(DccRegistrationCertificateAccessRequestDO.class);
        doAnswer(invocation -> {
            DccRegistrationCertificateAccessRequestDO inserted = invocation.getArgument(0);
            inserted.setId(9402L);
            return 1;
        }).when(requestMapper).insert(request.capture());
        when(businessClock.now()).thenReturn(LocalDateTime.of(2026, 8, 29, 10, 0));
        var submitted = uploadService.submitUploadForApproval(TENANT_ID, ACTOR_ID, "filing", "trace", command);
        assertEquals(9402L, submitted.requestId());
        assertNull(submitted.businessFileId());
        assertEquals("备案产品", draft.getValue().productName());
        assertNull(draft.getValue().effectiveDate());
        assertNull(draft.getValue().expiryDate());
        assertEquals(LocalDate.of(2026, 8, 20), draft.getValue().approvalDate());
        when(requestMapper.selectByTenantAndRequestKey(TENANT_ID, "filing")).thenReturn(request.getValue());
        assertEquals("9402", uploadService.findUploadReceipt(TENANT_ID, ACTOR_ID, "filing"));
        assertNull(uploadService.findUploadReceipt(TENANT_ID, ACTOR_ID + 1, "filing"));
        assertNull(uploadService.findUploadReceipt(TENANT_ID + 1, ACTOR_ID, "filing"));
        assertEquals(submitted, uploadService.submitUploadForApproval(TENANT_ID, ACTOR_ID, "filing", "trace2", command));
        verify(commandService).createDraft(any(), any(), any(), any(), any());
        verify(requestMapper).insert(any(DccRegistrationCertificateAccessRequestDO.class));
        verify(requestFileMapper, never()).insert(any(DccRegistrationCertificateAccessRequestFileDO.class));
        org.mockito.Mockito.verifyNoInteractions(fileService, fileMapper);
    }

    @Test
    void missingDomesticApprovalDateDoesNotCreateDraftOrApproval() {
        mockOwnedCompany();
        var command = uploadCommand(true, false, List.of(301L, 302L));
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(command.factsJson());
        facts.setApprovalDate(null);
        var unsupported = new DccRegistrationCertificateUploadCommand(command.projectCodeId(), command.companyId(), command.productName(),
                command.certificateNo(), command.firstObtainedDate(), command.effectiveDate(), command.expiryDate(), command.classification(),
                command.entrustedProduction(), command.selfProduction(), command.entrustedEnterpriseIds(), command.remark(), command.file(),
                facts.toJson(), List.of(), List.of(), null, List.of(), null);
        var error = assertThrows(ServiceException.class, () -> uploadService.submitUploadForApproval(
                TENANT_ID, ACTOR_ID, "unsupported-approval-date", "unsupported-approval-trace", unsupported));
        assertEquals("国内首次获批日期必填", error.getMessage());
        verify(commandService, never()).createDraft(any(), any(), any(), any(), any());
        verify(requestMapper, never()).insert(any(DccRegistrationCertificateAccessRequestDO.class));
    }

    @Test
    void submitUploadRejectsInconsistentProjectSelection() {
        mockOwnedCompany();
        mockProjectCode();
        var error = assertThrows(ServiceException.class, () -> uploadService.submitUploadForApproval(
                TENANT_ID, ACTOR_ID, "missing-project", "trace", uploadCommand(null, "产品", false, true, List.of())));
        org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().contains("系统项目代码与所选项目不一致"));
        org.mockito.Mockito.verifyNoInteractions(commandService, fileService);
    }

    @Test
    void submitUploadForApprovalCreatesDraftWithManualProductNameWithoutProductMaster() {
        mockOwnedCompany();
        mockProjectCodeWithoutProductBinding();
        when(requestMapper.selectByTenantAndRequestKey(TENANT_ID, "UPLOAD-KEY-MANUAL-PRODUCT")).thenReturn(null);
        ArgumentCaptor<DccRegistrationCertificateDraftData> draft =
                ArgumentCaptor.forClass(DccRegistrationCertificateDraftData.class);
        when(commandService.createDraft(eq(TENANT_ID), eq(ACTOR_ID), eq("UPLOAD-KEY-MANUAL-PRODUCT"),
                eq("TRACE-MANUAL-PRODUCT"), draft.capture())).thenReturn(9004L);
        DccRegistrationCertificateVersionDO draftVersion = DccRegistrationCertificateVersionDO.builder()
                .id(9104L)
                .certificateId(9004L)
                .status("DRAFT")
                .build();
        draftVersion.setTenantId(TENANT_ID);
        when(versionMapper.selectList(any())).thenReturn(List.of(draftVersion));
        when(fileService.createFileAndReturnId(any(byte[].class), eq("registration.pdf"),
                eq("dcc/registration-certificate/upload/9004"), eq("application/pdf"))).thenReturn(9204L);
        doAnswer(invocation -> {
            DccRegistrationCertificateFileDO file = invocation.getArgument(0);
            file.setId(9304L);
            return 1;
        }).when(fileMapper).insert(any(DccRegistrationCertificateFileDO.class));
        doAnswer(invocation -> {
            DccRegistrationCertificateAccessRequestDO request = invocation.getArgument(0);
            request.setId(9404L);
            return 1;
        }).when(requestMapper).insert(any(DccRegistrationCertificateAccessRequestDO.class));
        when(requestFileMapper.insert(any(DccRegistrationCertificateAccessRequestFileDO.class))).thenReturn(1);
        when(businessClock.now()).thenReturn(LocalDateTime.of(2026, 8, 29, 10, 0));

        DccRegistrationCertificateUploadSubmitResult result = uploadService.submitUploadForApproval(
                TENANT_ID, ACTOR_ID, "UPLOAD-KEY-MANUAL-PRODUCT", "TRACE-MANUAL-PRODUCT",
                uploadCommand(1001L, 501L, "手填注册证产品", false, true, List.of(), null, false));

        assertEquals(9404L, result.requestId());
        assertEquals(9004L, result.certificateId());
        assertEquals(9304L, result.businessFileId());
        assertNull(draft.getValue().productMasterId());
        assertEquals("手填注册证产品", draft.getValue().productName());
        assertEquals("CUSTOMER-PRJ-01",cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(draft.getValue().factsJson()).getProjectCode());
        assertEquals(1001L, draft.getValue().projectCodeId());
        verify(projectCodeService, org.mockito.Mockito.atLeastOnce()).getProjectCode(ACTOR_ID, 1001L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"QMS", "GENERAL"})
    void submitUploadRejectsLibraryInsteadOfFormalProject(String scope) {
        mockOwnedCompany();
        mockProjectCodeWithoutProductBinding();
        projectCodeService.getProjectCode(ACTOR_ID, 1001L).setLibraryScope(scope);
        ServiceException error = assertThrows(ServiceException.class, () -> uploadService.submitUploadForApproval(
                TENANT_ID, ACTOR_ID, "UPLOAD-LIBRARY", "TRACE-LIBRARY",
                uploadCommand(false, true, List.of())));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_INVALID.getCode(), error.getCode());
        verify(commandService, never()).createDraft(any(), any(), any(), any(), any());
        org.mockito.Mockito.verifyNoInteractions(fileService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DISABLE", "FOREIGN_TENANT", "MISSING", "BLANK"})
    void submitUploadRejectsInvalidSystemProjectBeforeCreatingDraftOrFile(String failure) {
        mockOwnedCompany();
        var project=DccProjectCodeDO.builder().id(1001L).projectCode("BLANK".equals(failure) ? "  " : "P-001").status("DISABLE".equals(failure)?"DISABLE":"ENABLE").build();
        project.setTenantId("FOREIGN_TENANT".equals(failure)?999L:TENANT_ID);
        when(projectCodeService.getProjectCode(ACTOR_ID,1001L)).thenReturn("MISSING".equals(failure)?null:project);
        assertThrows(ServiceException.class, () -> uploadService.submitUploadForApproval(
                TENANT_ID,ACTOR_ID,"PROJECT-INVALID","TRACE-INVALID",uploadCommand(false,true,List.of())));
        verify(commandService,never()).createDraft(any(),any(),any(),any(),any());
        org.mockito.Mockito.verifyNoInteractions(fileService, productApi, projectProductService);
    }

    @Test
    void projectProductPreviewReturnsFormalCatalogNameAndRejectsWrongTenant() {
        mockProjectCodeWithoutProductBinding();
        var product = uploadService.getProjectProduct(TENANT_ID, ACTOR_ID, 1001L);
        assertEquals("0313170202", product.productCode());
        assertEquals("一次性使用无菌导管", product.productName());
        var denied = assertThrows(ServiceException.class, () -> uploadService.getProjectProduct(999L, ACTOR_ID, 1001L));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_PROJECT_CODE_TENANT_MISMATCH.getCode(), denied.getCode());
        org.mockito.Mockito.verifyNoInteractions(fileService, commandService);
    }

    @Test
    void listEntrustedEnterprisesIncludesOwnedAndEntrustedCandidates() {
        MdmEnterpriseRespDTO candidate = MdmEnterpriseRespDTO.builder()
                .id(301L)
                .tenantId(TENANT_ID)
                .enterpriseCode("TRUST-301")
                .name("受托企业：上海受托制造有限公司")
                .type(MdmEnterpriseTypeEnum.ENTRUSTED_PARTY.getType())
                .status("ENABLE")
                .revision(1)
                .build();
        MdmEnterpriseRespDTO ownedCandidate = MdmEnterpriseRespDTO.builder()
                .id(302L)
                .tenantId(TENANT_ID)
                .enterpriseCode("OWNED-302")
                .name("上海受托自有子公司")
                .type(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType())
                .status("ENABLE")
                .revision(1)
                .build();
        when(enterpriseApi.listEnabledEnterprises(Set.of(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType(),
                        MdmEnterpriseTypeEnum.ENTRUSTED_PARTY.getType()),
                "上海受托", 20)).thenReturn(List.of(candidate, ownedCandidate));

        List<MdmEnterpriseRespDTO> result = uploadService.listEntrustedEnterprises(TENANT_ID, " 上海受托 ");

        assertEquals(2, result.size());
        assertEquals(301L, result.get(0).getId());
        assertEquals("受托企业：上海受托制造有限公司", result.get(0).getName());
        assertEquals(302L, result.get(1).getId());
        assertEquals(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType(), result.get(1).getType());
    }

    @Test
    void listEntrustedEnterprisesRejectsCandidatesFromAnotherTenant() {
        MdmEnterpriseRespDTO candidate = MdmEnterpriseRespDTO.builder()
                .id(302L)
                .tenantId(TENANT_ID + 1)
                .name("其他租户自有公司")
                .type(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType())
                .status("ENABLE")
                .build();
        when(enterpriseApi.listEnabledEnterprises(Set.of(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType(),
                        MdmEnterpriseTypeEnum.ENTRUSTED_PARTY.getType()), "其他", 20))
                .thenReturn(List.of(candidate));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> uploadService.listEntrustedEnterprises(TENANT_ID, "其他"));

        assertEquals(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID.getCode(), exception.getCode());
    }

    @Test
    void listOwnerCompaniesReturnsAllEnabledTenantOwnedCandidatesWithoutUserScope() {
        MdmEnterpriseRespDTO candidate = MdmEnterpriseRespDTO.builder()
                .id(501L)
                .tenantId(TENANT_ID)
                .enterpriseCode("COMP-501")
                .name("上海七木医疗器械有限公司")
                .type(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType())
                .status("ENABLE")
                .revision(1)
                .build();
        MdmEnterpriseRespDTO otherCandidate = MdmEnterpriseRespDTO.builder()
                .id(502L)
                .tenantId(TENANT_ID)
                .enterpriseCode("COMP-502")
                .name("苏州七木医疗器械有限公司")
                .type(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType())
                .status("ENABLE")
                .revision(1)
                .build();
        when(enterpriseApi.listEnabledEnterprises(
                Set.of(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType()), "上海", 20))
                .thenReturn(List.of(candidate, otherCandidate));

        List<MdmEnterpriseRespDTO> result = uploadService.listOwnerCompanies(TENANT_ID, ACTOR_ID, "上海");

        assertEquals(2, result.size());
        assertEquals(501L, result.get(0).getId());
        assertEquals("上海七木医疗器械有限公司", result.get(0).getName());
        verify(companyScopeApi, never()).getEnabledCompanyIdsForUser(ACTOR_ID);
        assertEquals(502L, result.get(1).getId());
        verify(companyScopeApi, never()).validateUserCompanyAccess(any(), any());
    }

    @Test
    void submitUploadForApprovalRejectsUnavailableOwnerCompany() {
        org.mockito.Mockito.doThrow(new ServiceException(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED))
                .when(enterpriseApi).getEnabledEnterprises(List.of(999L),
                        Set.of(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType()));

        ServiceException exception = assertThrows(ServiceException.class, () -> uploadService.submitUploadForApproval(
                TENANT_ID, ACTOR_ID, "UPLOAD-KEY-UNAUTHORIZED-COMPANY", "TRACE-UNAUTHORIZED-COMPANY",
                uploadCommand(1001L, 999L, "一次性使用无菌导管", false, true, List.of())));

        assertEquals(REGISTRATION_CERTIFICATE_COMPANY_SCOPE_DENIED.getCode(), exception.getCode());
        verify(commandService, never()).createDraft(any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"false,", ",true"})
    void submitUploadForApprovalRejectsInvalidProductionChoicesBeforeDraftCreation(Boolean entrusted, Boolean self) {
        ServiceException exception = assertThrows(ServiceException.class, () -> uploadService.submitUploadForApproval(
                TENANT_ID, ACTOR_ID, "UPLOAD-KEY-2", "TRACE-2",
                uploadCommand(entrusted, self, List.of())));

        assertEquals(REGISTRATION_CERTIFICATE_PRODUCTION_RELATION_INVALID.getCode(), exception.getCode());
        verify(commandService, never()).createDraft(any(), any(), any(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void approveUploadRequestFormalizesAsApproverWithRequesterCompanyScope(boolean multiple) {
        DccRegistrationCertificateAccessRequestDO request = DccRegistrationCertificateAccessRequestDO.builder()
                .id(9401L)
                .ownerCompanyId(501L)
                .certificateId(9001L)
                .requesterUserId(ACTOR_ID)
                .requestType("UPLOAD_CERTIFICATE")
                .status("APPROVED")
                .detailJson("""
                        {
                          "operation": "UPLOAD_CERTIFICATE",
                          "payloadHash": "payload-1",
                          "draftRowVersion": 1,
                          "draftSnapshotRevision": 1,
                          "factsJson": "{}"
                        }
                        """)
                .build();
        request.setTenantId(TENANT_ID);
        when(requestMapper.selectById(9401L)).thenReturn(request);
        DccRegistrationCertificateAccessRequestFileDO requestFile =
                DccRegistrationCertificateAccessRequestFileDO.builder()
                        .id(9501L)
                        .requestId(9401L)
                        .businessFileId(9301L)
                        .fileKind("REGISTRATION_CERTIFICATE")
                        .status("REQUESTED")
                        .build();
        requestFile.setTenantId(TENANT_ID);
        var additionalRequestFile = DccRegistrationCertificateAccessRequestFileDO.builder().id(9502L).requestId(9401L).businessFileId(9302L).fileKind("REGISTRATION_CERTIFICATE").status("REQUESTED").detailJson("{\"additional\":true}").build();
        additionalRequestFile.setTenantId(TENANT_ID);
        when(requestFileMapper.selectByRequestId(TENANT_ID, 9401L)).thenReturn(multiple ? List.of(requestFile, additionalRequestFile) : List.of(requestFile));
        if (multiple) {
            var additionalFile = DccRegistrationCertificateFileDO.builder().id(9302L).ownerType("VERSION").ownerId(9101L).fileKind("REGISTRATION_CERTIFICATE").status("STAGED").build();
            additionalFile.setTenantId(TENANT_ID);
            when(fileMapper.selectById(9302L)).thenReturn(additionalFile);
            when(fileMapper.updateById(additionalFile)).thenReturn(1);
            when(requestFileMapper.updateById(additionalRequestFile)).thenReturn(1);
        }
        when(commandService.formalizeApprovedUpload(
                TENANT_ID, 88L, ACTOR_ID, "APPROVAL-KEY-1", "APPROVAL-KEY-1",
                9001L, 1, 1, 9301L)).thenReturn(9001L);
        when(requestFileMapper.updateById(requestFile)).thenReturn(1);
        DccRegistrationCertificateFileDO businessFile = DccRegistrationCertificateFileDO.builder()
                .id(9301L)
                .ownerType("VERSION")
                .ownerId(9101L)
                .fileKind("REGISTRATION_CERTIFICATE")
                .status("BOUND")
                .build();
        businessFile.setTenantId(TENANT_ID);
        when(fileMapper.selectById(9301L)).thenReturn(businessFile);
        DccRegistrationCertificateVersionDO version = DccRegistrationCertificateVersionDO.builder()
                .id(9101L)
                .certificateId(9001L)
                .certificateNo("REG-CERT-UPLOAD-1")
                .status("CURRENT")
                .effectiveDate(LocalDate.of(2025, 1, 2))
                .expiryDate(LocalDate.of(2026, 1, 1))
                .build();
        version.setTenantId(TENANT_ID);
        when(versionMapper.selectById(9101L)).thenReturn(version);
        DccRegistrationCertificateSnapshotDO snapshot = DccRegistrationCertificateSnapshotDO.builder()
                .id(9901L)
                .versionId(9101L)
                .productName("一次性使用无菌导管")
                .build();
        snapshot.setTenantId(TENANT_ID);
        snapshot.setFactsJson(DccRegistrationCertificateTestFacts.domestic(version,LocalDate.of(2025,1,1)));
        when(snapshotMapper.selectListByVersionId(9101L)).thenReturn(List.of(snapshot));
        uploadService.approveUploadRequest(TENANT_ID, 88L, 9401L, "APPROVAL-KEY-1");

        verify(commandService).formalizeApprovedUpload(
                TENANT_ID, 88L, ACTOR_ID, "APPROVAL-KEY-1", "APPROVAL-KEY-1",
                9001L, 1, 1, 9301L);
        verify(projectCodeFileAssociationService).bindVersionRegistrationFile(TENANT_ID, 9101L, 9301L, 88L);
        assertEquals("APPROVED", requestFile.getStatus());
        if (multiple) {
            assertEquals("APPROVED",additionalRequestFile.getStatus());
            assertEquals("BOUND",fileMapper.selectById(9302L).getStatus());
        }
        verify(businessEventNotifier).notifyNewCertificateFormalized(
                TENANT_ID, 501L, 9001L, 9101L, 88L, "APPROVAL-KEY-1",
                "一次性使用无菌导管", "REG-CERT-UPLOAD-1",
                LocalDate.of(2025, 1, 2), LocalDate.of(2026, 1, 1), "DOMESTIC", true);
    }

    @Test
    void domesticUploadWithExplicitNoProjectWorksForShanghaiCompany() {
        mockOwnedCompany("上海瑛泰医疗器械股份有限公司");
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(uploadFacts(false));
        facts.setProjectCodeIds(List.of());
        facts.setNoProjectCode(true);
        facts.setProjectCode(null);
        submitWithoutFiles(null, facts.toJson());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectMissingOrConflictingProjectChoice(boolean conflict) {
        when(registrationHandlingTasks.resolveUploadTaskId(null, null)).thenReturn(null);
        mockOwnedCompany();
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(uploadFacts(false));
        facts.setProjectCodeIds(conflict ? List.of(1001L) : List.of());
        facts.setNoProjectCode(conflict ? true : null);
        facts.setProjectCode(null);
        var base = uploadCommand(1001L, "产品", false, true, List.of());
        var command = new DccRegistrationCertificateUploadCommand(null, 501L, "产品", base.certificateNo(),
                base.firstObtainedDate(), base.effectiveDate(), base.expiryDate(), base.classification(),
                false, true, List.of(), null, null, facts.toJson(), List.of(), List.of(), null, List.of(), null);
        var error = assertThrows(ServiceException.class, () ->
                uploadService.submitUploadForApproval(TENANT_ID, ACTOR_ID, "invalid-project", "trace", command));
        org.junit.jupiter.api.Assertions.assertTrue(error.getMessage().contains(conflict ? "不能同时选择" : "请选择系统项目代码"), error.getMessage());
    }

    @Test
    void otherCompanyCanSubmitWithoutAnyFiles() {
        mockOwnedCompany();
        mockProjectCode();
        submitWithoutFiles(1001L, uploadFacts(true));
    }

    @Test
    void freezesProductCompanyIndependentlyOfDataOwner() {
        mockOwnedCompany();
        mockProjectCode();
        var company = MdmEnterpriseRespDTO.builder().id(502L).tenantId(TENANT_ID).name("产品公司")
                .type(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType()).status("ENABLE").build();
        when(enterpriseApi.getEnabledEnterprises(List.of(502L), Set.of(company.getType()))).thenReturn(List.of(company));
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(uploadFacts(true));
        facts.setProductCompanyId(502L);
        facts.setProductCompanyName("未核实的名称");
        submitWithoutFiles(1001L, facts.toJson());
        var draft = ArgumentCaptor.forClass(DccRegistrationCertificateDraftData.class);
        verify(commandService).createDraft(eq(TENANT_ID), eq(ACTOR_ID), eq("optional"), eq("trace"), draft.capture());
        assertEquals(501L, draft.getValue().ownerCompanyId());
        var stored = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(draft.getValue().factsJson());
        assertEquals(502L, stored.getProductCompanyId());
        assertEquals("产品公司", stored.getProductCompanyName());
    }

    private void submitWithoutFiles(Long projectId, String factsJson) {
        when(registrationHandlingTasks.resolveUploadTaskId(null, null)).thenReturn(null);
        var base = uploadCommand(1001L, "产品", false, true, List.of());
        var command = new DccRegistrationCertificateUploadCommand(projectId, 501L, "产品", base.certificateNo(),
                base.firstObtainedDate(), base.effectiveDate(), base.expiryDate(), base.classification(),
                false, true, List.of(), null, null, factsJson, List.of(), List.of(), null, List.of(), null);
        when(commandService.createDraft(eq(TENANT_ID), eq(ACTOR_ID), eq("optional"), eq("trace"), any())).thenReturn(9002L);
        var version = DccRegistrationCertificateVersionDO.builder().id(9102L).certificateId(9002L).status("DRAFT").build();
        version.setTenantId(TENANT_ID);
        when(versionMapper.selectList(any())).thenReturn(List.of(version));
        when(requestMapper.insert(any(DccRegistrationCertificateAccessRequestDO.class))).thenReturn(1);
        when(businessClock.now()).thenReturn(LocalDateTime.of(2026, 8, 29, 10, 0));
        var result = uploadService.submitUploadForApproval(TENANT_ID, ACTOR_ID, "optional", "trace", command);
        assertNull(result.businessFileId());
        org.mockito.Mockito.verifyNoInteractions(fileService, requestFileMapper);
    }

    @Test
    void approveOtherCompanyWithOnlyInstructionsBindsThemToPendingVersion() {
        String facts = uploadFacts(false);
        var request = DccRegistrationCertificateAccessRequestDO.builder()
                .id(9401L).ownerCompanyId(501L).certificateId(9001L).requesterUserId(ACTOR_ID)
                .requestType("UPLOAD_CERTIFICATE").status("APPROVED")
                .detailJson(JsonUtils.toJsonString(java.util.Map.of("operation", "UPLOAD_CERTIFICATE", "payloadHash", "hash",
                        "draftRowVersion", 1, "draftSnapshotRevision", 1,
                        "ownerCompanyName", "其他公司", "factsJson", facts))).build();
        request.setTenantId(TENANT_ID);
        when(requestMapper.selectById(9401L)).thenReturn(request);
        var link = DccRegistrationCertificateAccessRequestFileDO.builder()
                .id(9502L).requestId(9401L).businessFileId(9302L)
                .fileKind("DOMESTIC_INSTRUCTIONS").status("REQUESTED").build();
        link.setTenantId(TENANT_ID);
        when(requestFileMapper.selectByRequestId(TENANT_ID, 9401L)).thenReturn(List.of(link));
        var file = DccRegistrationCertificateFileDO.builder().id(9302L).ownerType("VERSION")
                .ownerId(9101L).fileKind("DOMESTIC_INSTRUCTIONS").status("STAGED").build();
        file.setTenantId(TENANT_ID);
        when(fileMapper.selectById(9302L)).thenReturn(file);
        when(fileMapper.updateById(file)).thenReturn(1);
        when(requestFileMapper.updateById(link)).thenReturn(1);
        var version = DccRegistrationCertificateVersionDO.builder().id(9101L).certificateId(9001L)
                .status("PENDING_EFFECTIVE").effectiveDate(LocalDate.of(2027, 1, 1)).build();
        version.setTenantId(TENANT_ID);
        when(versionMapper.selectList(any())).thenReturn(List.of(version));
        var snapshot = DccRegistrationCertificateSnapshotDO.builder().id(9901L).versionId(9101L)
                .productName("产品").factsJson(facts).build();
        snapshot.setTenantId(TENANT_ID);
        when(snapshotMapper.selectListByVersionId(9101L)).thenReturn(List.of(snapshot));

        uploadService.approveUploadRequest(TENANT_ID, 88L, 9401L, "approval");

        verify(commandService).formalizeApprovedUpload(TENANT_ID, 88L, ACTOR_ID, "approval", "approval",
                9001L, 1, 1, null);
        assertEquals("APPROVED", link.getStatus());
        assertEquals("BOUND", file.getStatus());
        verify(projectCodeFileAssociationService).bindAdditionalVersionMaterials(TENANT_ID, 9101L, 88L);
        verify(projectCodeFileAssociationService, never()).bindVersionRegistrationFile(any(), any(), any(), any());
    }

    private void mockOwnedCompany() {
        mockOwnedCompany("上海七木医疗器械有限公司");
    }

    private void mockOwnedCompany(String name) {
        lenient().when(companyScopeApi.getEnabledCompanyIdsForUser(ACTOR_ID)).thenReturn(Set.of(501L));
        MdmEnterpriseRespDTO owner = MdmEnterpriseRespDTO.builder()
                .id(501L)
                .tenantId(TENANT_ID)
                .enterpriseCode("COMP-501")
                .name(name)
                .type(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType())
                .status("ENABLE")
                .revision(1)
                .build();
        lenient().when(enterpriseApi.getEnabledEnterprises(Set.of(501L),
                Set.of(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType()))).thenReturn(List.of(owner));
        lenient().when(enterpriseApi.getEnabledEnterprises(List.of(501L),
                Set.of(MdmEnterpriseTypeEnum.OWNED_COMPANY.getType()))).thenReturn(List.of(owner));
    }

    private void mockProjectCode() {
        lenient().when(projectProductService.resolve(any())).thenReturn(new DccRegistrationCertificateProjectProduct(
                1001L, 663L, "0313170202", "一次性使用无菌导管",
                List.of(new DccRegistrationCertificateProjectProduct.Binding("CONFIRMED", 56L))));
        DccProjectCodeDO projectCode = DccProjectCodeDO.builder()
                .id(1001L)
                .productMasterId(2001L)
                .projectCode("DCC-PROJ-001")
                .status(DccProjectCodeStatusConstants.ENABLE)
                .build();
        projectCode.setTenantId(TENANT_ID);
        when(projectCodeService.getProjectCode(ACTOR_ID, 1001L)).thenReturn(projectCode);
    }

    private void mockProjectCodeWithoutProductBinding() {
        lenient().when(projectProductService.resolve(any())).thenReturn(new DccRegistrationCertificateProjectProduct(
                1001L, 663L, "0313170202", "一次性使用无菌导管",
                List.of(new DccRegistrationCertificateProjectProduct.Binding("CONFIRMED", 56L))));
        DccProjectCodeDO projectCode = DccProjectCodeDO.builder()
                .id(1001L)
                .projectCode("DCC-PROJ-001")
                .projectName("Catalog project")
                .status(DccProjectCodeStatusConstants.ENABLE)
                .build();
        projectCode.setTenantId(TENANT_ID);
        when(projectCodeService.getProjectCode(ACTOR_ID, 1001L)).thenReturn(projectCode);
    }

    private void mockRejectedUpload(String sourceFacts, byte[] bytes) throws Exception {
        var source = DccRegistrationCertificateAccessRequestDO.builder().id(9401L).certificateId(9001L)
                .requesterUserId(ACTOR_ID).requestType("UPLOAD_CERTIFICATE").status("REJECTED").build();
        source.setTenantId(TENANT_ID);
        source.setDetailJson(JsonUtils.toJsonString(java.util.Map.of(
                "operation", "UPLOAD_CERTIFICATE", "draftRowVersion", 1, "draftSnapshotRevision", 1,
                "payloadHash", "rejected", "factsJson", sourceFacts)));
        when(requestMapper.selectById(9401L)).thenReturn(source);
        var jdbc = org.mockito.Mockito.mock(org.springframework.jdbc.core.JdbcTemplate.class);
        org.springframework.test.util.ReflectionTestUtils.setField(uploadService, "jdbcTemplate", jdbc);
        when(jdbc.queryForObject(anyString(), org.mockito.ArgumentMatchers.eq(Integer.class),
                org.mockito.ArgumentMatchers.eq(TENANT_ID), org.mockito.ArgumentMatchers.eq(9001L),
                org.mockito.ArgumentMatchers.eq(9401L))).thenReturn(0);
        when(requestFileMapper.selectByRequestId(TENANT_ID, 9401L)).thenReturn(List.of(
                DccRegistrationCertificateAccessRequestFileDO.builder().businessFileId(3L)
                        .fileKind("REGISTRATION_CERTIFICATE").status("REJECTED").build()));
        var file = DccRegistrationCertificateFileDO.builder().id(3L).infraFileId(4L).status("STAGED")
                .fileKind("REGISTRATION_CERTIFICATE").originalName("old.pdf").fileSize((long) bytes.length)
                .sha256(java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes))).build();
        file.setTenantId(TENANT_ID);
        when(fileMapper.selectById(3L)).thenReturn(file);
        var infra = new cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO();
        infra.setConfigId(5L);
        infra.setPath("old.pdf");
        when(fileService.getFile(4L)).thenReturn(infra);
        when(fileService.getFileContent(5L, "old.pdf")).thenReturn(bytes);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DOMESTIC", "PMA", "CE"})
    void resubmissionCanRetainOnlySameCertificateMaterials(String original) throws Exception {
        mockOwnedCompany();
        var pdf = new MockMultipartFile("file", "data.pdf", "application/pdf", RegistrationCertificateMaterialFixtures.pdf("data"));
        boolean fda = "PMA".equals(original);
        var base = fda ? fda510kCommand(List.of(pdf), List.of(pdf), List.of())
                : uploadCommand(1001L, "产品", false, true, List.of());
        mockProjectCode();
        var target = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(base.factsJson());
        if (!fda) {
            target.setCertificateType("CE");
            target.setProductNameEn("Test device");target.setNotifiedBodyCode("0123");
            var certificate = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.CeCertificate();
            certificate.setCertificateNo("CE-RETAINED-1");target.setCeCertificates(List.of(certificate));
            target.setClassification("Class IIa");
            target.setApprovalDate(base.effectiveDate());
            target.setCertificateNo(null);
        }
        var before = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(target.toJson());
        if (fda) {
            before.setSubmissionType("PMA");
            before.setKpNumber("P123456");
        }
        mockRejectedUpload("DOMESTIC".equals(original) ? uploadFacts(false) : before.toJson(),
                RegistrationCertificateMaterialFixtures.pdf("old"));
        var command = new DccRegistrationCertificateUploadCommand(base.projectCodeId(), base.companyId(),
                base.productName(), base.certificateNo(), base.firstObtainedDate(), base.effectiveDate(),
                base.expiryDate(), target.getClassification(), base.entrustedProduction(), base.selfProduction(),
                base.entrustedEnterpriseIds(), base.remark(), null, target.toJson(), List.of(), List.of(),
                9401L, List.of(3L), null, List.of(), base.fdaSummaryFiles(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), base.fdaIndicationsFiles());
        if (!"CE".equals(original)) {
            var failure = assertThrows(ServiceException.class, () -> uploadService.submitUploadForApproval(
                    TENANT_ID, ACTOR_ID, "WRONG-MATERIAL", "TRACE-WRONG", command));
            assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.REGISTRATION_CERTIFICATE_FILE_CONFLICT.getCode(),
                    failure.getCode());
            org.mockito.Mockito.verifyNoInteractions(commandService);
            verify(requestMapper, never()).insert(any(DccRegistrationCertificateAccessRequestDO.class));
            return;
        }
        when(versionMapper.selectList(any())).thenReturn(List.of(DccRegistrationCertificateVersionDO.builder()
                .id(9101L).certificateId(9001L).status("DRAFT").build()));
        doAnswer(call -> {
            DccRegistrationCertificateAccessRequestDO request = call.getArgument(0);
            request.setId(9501L);
            return 1;
        }).when(requestMapper).insert(any(DccRegistrationCertificateAccessRequestDO.class));
        when(requestFileMapper.insert(any(DccRegistrationCertificateAccessRequestFileDO.class))).thenReturn(1);
        var result = uploadService.submitUploadForApproval(TENANT_ID, ACTOR_ID, "SAME-CE", "TRACE-SAME", command);
        assertEquals(3L, result.businessFileId());
        var link = ArgumentCaptor.forClass(DccRegistrationCertificateAccessRequestFileDO.class);
        verify(requestFileMapper).insert(link.capture());
        assertEquals(9501L, link.getValue().getRequestId());
        assertEquals(3L, link.getValue().getBusinessFileId());
        assertEquals("REGISTRATION_CERTIFICATE", link.getValue().getFileKind());
        verify(fileMapper, never()).insert(any(DccRegistrationCertificateFileDO.class));
    }

    @Test
    void rejectsInvalidRetainedMaterialBeforeResubmission() throws Exception {
        mockRejectedUpload(uploadFacts(true), "not a PDF".getBytes(StandardCharsets.UTF_8));
        var base = uploadCommand(1001L, "产品", false, true, List.of());
        var command = new DccRegistrationCertificateUploadCommand(base.projectCodeId(), base.companyId(),
                base.productName(), base.certificateNo(), base.firstObtainedDate(), base.effectiveDate(),
                base.expiryDate(), base.classification(), base.entrustedProduction(), base.selfProduction(),
                base.entrustedEnterpriseIds(), base.remark(), null, base.factsJson(), List.of(), List.of(),
                9401L, List.of(3L), null);

        var failure = assertThrows(ServiceException.class, () -> uploadService.submitUploadForApproval(
                TENANT_ID, ACTOR_ID, "RETAINED-MATERIAL", "TRACE-RETAINED", command));
        org.junit.jupiter.api.Assertions.assertTrue(failure.getMessage().contains("old.pdf"));
        org.mockito.Mockito.verifyNoInteractions(commandService);
        verify(requestMapper, never()).insert(any(DccRegistrationCertificateAccessRequestDO.class));
    }
    @ParameterizedTest
    @ValueSource(strings = {"PRIMARY", "ADDITIONAL", "ATTACHMENT", "DESCRIPTION"})
    void rejectsInvalidMaterialBeforeDraftStorageAndApproval(String slot) {
        if (!"PRIMARY".equals(slot)) {
            mockOwnedCompany();
            mockProjectCode();
        }
        var base = uploadCommand(1001L, "一次性使用无菌导管", false, true, List.of());
        var invalid = new MockMultipartFile("file", "invalid.pdf", "application/pdf",
                "not a PDF".getBytes(StandardCharsets.UTF_8));
        var command = new DccRegistrationCertificateUploadCommand(base.projectCodeId(), base.companyId(),
                base.productName(), base.certificateNo(), base.firstObtainedDate(), base.effectiveDate(),
                base.expiryDate(), base.classification(), base.entrustedProduction(), base.selfProduction(),
                base.entrustedEnterpriseIds(), base.remark(), "PRIMARY".equals(slot) ? invalid : base.file(),
                base.factsJson(), "ATTACHMENT".equals(slot) ? List.of(invalid) : List.of(),
                "DESCRIPTION".equals(slot) ? List.of(invalid) : List.of(), null, List.of(), null,
                "ADDITIONAL".equals(slot) ? List.of(invalid) : List.of(), List.of(), List.of(), List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(new MockMultipartFile("domesticTechnicalFiles", "technical.pdf", "application/pdf", RegistrationCertificateMaterialFixtures.pdf("technical"))),
                List.of(new MockMultipartFile("domesticInstructionFiles", "instructions.pdf", "application/pdf", RegistrationCertificateMaterialFixtures.pdf("instructions"))),
                List.of(), List.of());

        ServiceException exception = assertThrows(ServiceException.class, () -> uploadService.submitUploadForApproval(
                TENANT_ID, ACTOR_ID, "INVALID-MATERIAL", "TRACE-INVALID", command));

        assertEquals(400, exception.getCode());
        org.junit.jupiter.api.Assertions.assertTrue(exception.getMessage().contains("实际格式与扩展名不符"));
        org.mockito.Mockito.verifyNoInteractions(commandService, fileService);
        verify(requestMapper, never()).insert(any(DccRegistrationCertificateAccessRequestDO.class));
        verify(fileMapper, never()).insert(any(DccRegistrationCertificateFileDO.class));
    }

    @Test
    void fda510kCreationRequiresSummaryAndIndicationsAndRejectsLegacyLabeling() {
        mockOwnedCompany();
        mockProjectCode();
        var pdf = new MockMultipartFile("material", "valid.pdf", "application/pdf",
                RegistrationCertificateMaterialFixtures.pdf("valid"));
        var missingSummary = assertThrows(ServiceException.class,
                () -> uploadService.submitUploadForApproval(TENANT_ID, ACTOR_ID, "510k-missing-summary", "trace-summary",
                        fda510kCommand(List.of(), List.of(pdf), List.of())));
        org.junit.jupiter.api.Assertions.assertTrue(missingSummary.getMessage().contains("510(k) Summary"));
        var missingIndications = assertThrows(ServiceException.class,
                () -> uploadService.submitUploadForApproval(TENANT_ID, ACTOR_ID, "510k-missing-indications", "trace-indications",
                        fda510kCommand(List.of(pdf), List.of(), List.of())));
        org.junit.jupiter.api.Assertions.assertTrue(missingIndications.getMessage().contains("Indications for Use"));
        var legacyLabeling = assertThrows(ServiceException.class,
                () -> uploadService.submitUploadForApproval(TENANT_ID, ACTOR_ID, "510k-labeling", "trace-labeling",
                        fda510kCommand(List.of(pdf), List.of(pdf), List.of(pdf))));
        org.junit.jupiter.api.Assertions.assertTrue(legacyLabeling.getMessage().contains("Labeling"));
        org.mockito.Mockito.verifyNoInteractions(commandService, fileService);
    }

    private DccRegistrationCertificateUploadCommand fda510kCommand(
            List<org.springframework.web.multipart.MultipartFile> summaries,
            List<org.springframework.web.multipart.MultipartFile> indications,
            List<org.springframework.web.multipart.MultipartFile> labeling) {
        var base = uploadCommand(1001L, "FDA产品", false, true, List.of());
        var facts = cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts.parse(base.factsJson());
        facts.setCertificateType("FDA");
        facts.setProductNameEn("FDA test device");facts.setProductCode("ABC");facts.setApprovalDate(LocalDate.of(2025,1,1));
        facts.setClassification("Class II");
        facts.setCertificateNo(null);
        facts.setFirstObtainedDate(null);
        facts.setEffectiveDate(null);
        facts.setExpiryDate(null);
        facts.setSubmissionType("TRADITIONAL_510K");
        facts.setTradeName("FDA产品");
        facts.setKpNumber("K260001");
        facts.setRegulationCode("21 CFR 870.0000");
        facts.setListingNumber("12345678");
        facts.setListingDate(LocalDate.of(2025, 1, 2));
        facts.setCustomerHeld(false);
        facts.setApprovalLetterStatus("VALID");
        facts.setFactoryRegistrationStatus("ACTIVE");
        return new DccRegistrationCertificateUploadCommand(base.projectCodeId(), base.companyId(), base.productName(),
                base.certificateNo(), base.firstObtainedDate(), base.effectiveDate(), base.expiryDate(), facts.getClassification(),
                base.entrustedProduction(), base.selfProduction(), base.entrustedEnterpriseIds(), base.remark(), base.file(), facts.toJson(),
                List.of(), List.of(), null, List.of(), null, List.of(), summaries, labeling, List.of(),
                List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), indications);
    }

    private DccRegistrationCertificateUploadCommand uploadCommand(
            Boolean entrustedProduction, Boolean selfProduction, List<Long> entrustedEnterpriseIds) {
        return uploadCommand(1001L, "一次性使用无菌导管",
                entrustedProduction, selfProduction, entrustedEnterpriseIds);
    }

    private DccRegistrationCertificateUploadCommand withDomesticRequiredMaterials(DccRegistrationCertificateUploadCommand command) {
        return new DccRegistrationCertificateUploadCommand(command.projectCodeId(), command.companyId(), command.productName(),
                command.certificateNo(), command.firstObtainedDate(), command.effectiveDate(), command.expiryDate(), command.classification(),
                command.entrustedProduction(), command.selfProduction(), command.entrustedEnterpriseIds(), command.remark(), command.file(),
                command.factsJson(), command.attachments(), command.productDescriptionFiles(), command.sourceRequestId(), command.retainedFileIds(),
                command.handlingTaskId(), command.additionalPrimaryFiles(), command.fdaSummaryFiles(),
                command.fdaLabelingFiles(), command.fdaOtherFiles(), command.ceProductProofFiles(), command.ceDocFiles(), command.ceIfuFiles(),
                command.ceOtherFiles(), command.domesticModelFiles(),
                List.of(new MockMultipartFile("domesticTechnicalFiles", "technical.pdf", "application/pdf", RegistrationCertificateMaterialFixtures.pdf("technical"))),
                List.of(new MockMultipartFile("domesticInstructionFiles", "instructions.pdf", "application/pdf", RegistrationCertificateMaterialFixtures.pdf("instructions"))),
                command.domesticOtherFiles(), command.fdaIndicationsFiles());
    }

    private DccRegistrationCertificateUploadCommand uploadCommand(
            Long projectCodeId, String productName,
            Boolean entrustedProduction, Boolean selfProduction, List<Long> entrustedEnterpriseIds) {
        return uploadCommand(projectCodeId, 501L, productName,
                entrustedProduction, selfProduction, entrustedEnterpriseIds);
    }

    private DccRegistrationCertificateUploadCommand uploadCommand(
            Long projectCodeId, Long companyId, String productName,
            Boolean entrustedProduction, Boolean selfProduction, List<Long> entrustedEnterpriseIds) {
        return uploadCommand(projectCodeId, companyId, productName, entrustedProduction, selfProduction, entrustedEnterpriseIds, null);
    }

    private DccRegistrationCertificateUploadCommand uploadCommand(
            Long projectCodeId, Long companyId, String productName,
            Boolean entrustedProduction, Boolean selfProduction, List<Long> entrustedEnterpriseIds, Long handlingTaskId) {
        return uploadCommand(projectCodeId, companyId, productName, entrustedProduction, selfProduction,
                entrustedEnterpriseIds, handlingTaskId, projectCodeId != null);
    }

    private DccRegistrationCertificateUploadCommand uploadCommand(
            Long projectCodeId, Long companyId, String productName, Boolean entrustedProduction,
            Boolean selfProduction, List<Long> entrustedEnterpriseIds, Long handlingTaskId, boolean ownProduct) {
        return new DccRegistrationCertificateUploadCommand(
                projectCodeId,
                companyId,
                productName,
                "REG-CERT-UPLOAD-1",
                LocalDate.of(2025, 1, 1),
                LocalDate.of(2025, 1, 2),
                LocalDate.of(2029, 12, 31),
                "第二类",
                entrustedProduction,
                selfProduction,
                entrustedEnterpriseIds,
                "上传注册证审批",
                new MockMultipartFile("file", "registration.pdf", "application/pdf",
                        RegistrationCertificateMaterialFixtures.pdf("registration")),
                uploadFacts(ownProduct),List.of(),List.of(),null,List.of(),handlingTaskId,List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),List.of(),
                List.of(), List.of(new MockMultipartFile("domesticTechnicalFiles","technical.pdf","application/pdf",RegistrationCertificateMaterialFixtures.pdf("technical"))),
                List.of(new MockMultipartFile("domesticInstructionFiles","instructions.pdf","application/pdf",RegistrationCertificateMaterialFixtures.pdf("instructions"))), List.of(), List.of());
    }

    private String uploadFacts(boolean ownProduct) {
        var facts=new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts();
        facts.setCertificateType("DOMESTIC");facts.setOwnProduct(ownProduct);
        if (ownProduct) facts.setProductCompanyId(501L);
        facts.setCertificateNo("REG-CERT-UPLOAD-1");facts.setClassification("第二类");
        facts.setApprovalDate(LocalDate.of(2025,1,1));facts.setFirstObtainedDate(LocalDate.of(2025,1,1));facts.setEffectiveDate(LocalDate.of(2025,1,2));

        facts.setProjectCodeIds(List.of(1001L));
        if(ownProduct) {
            var product=new DccRegistrationCertificateProjectProduct(1001L,663L,"0313170202","一次性使用无菌导管",List.of(new DccRegistrationCertificateProjectProduct.Binding("CONFIRMED",56L)));
            facts.setProjectProduct(product);facts.setProjectProducts(List.of(product));
        }
        if(!ownProduct)facts.setProjectCode("CUSTOMER-PRJ-01");facts.setExpiryDate(LocalDate.of(2029,12,31));facts.setRemark("上传注册证审批");
        return facts.toJson();
    }
}
