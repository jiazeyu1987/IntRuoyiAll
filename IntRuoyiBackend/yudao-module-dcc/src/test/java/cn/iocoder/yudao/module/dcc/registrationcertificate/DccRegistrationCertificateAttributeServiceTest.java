package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.mdm.api.enterprise.MdmEnterpriseApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.dto.MdmEnterpriseRespDTO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.*;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateAttributeServiceTest extends BaseMockitoUnitTest {
    @InjectMocks private DccRegistrationCertificateAttributeService service;
    @Mock private DccRegistrationCertificateMapper certificates;
    @Mock private DccRegistrationCertificateSnapshotMapper snapshots;
    @Mock private DccRegistrationCertificateSnapshotEntrustedMapper entrusted;
    @Mock private DccRegistrationCertificateAccessRequestMapper requests;
    @Mock private DccRegistrationCertificateAuditMapper audits;
    @Mock private DccRegistrationCertificatePrerequisiteValidator validator;
    @Mock private DccRegistrationCertificateProductBindingService bindings;
    @Mock private DccRegistrationCertificateAccessPolicyService access;
    @Mock private DccRegistrationCertificateBusinessClock clock;
    @Mock private MdmEnterpriseApi enterprises;
    @Mock private JdbcTemplate jdbc;
    private DccRegistrationCertificateDO certificate;
    private DccRegistrationCertificateSnapshotDO original;
    private DccRegistrationCertificateAccessRequestDO saved;
    private final DccRegistrationCertificateProjectProduct product=new DccRegistrationCertificateProjectProduct(200L,20L,"P20","新关联产品",List.of());
    @BeforeEach void setup() {
        certificate=DccRegistrationCertificateDO.builder().id(1L).ownerCompanyId(5L).projectCodeId(100L).currentVersionId(11L).currentSnapshotId(111L).status("ACTIVE").rowVersion(3).build();certificate.setTenantId(1L);
        original=DccRegistrationCertificateSnapshotDO.builder().id(111L).versionId(11L).revisionNo(2).productName("原产品中文名称").factsJson("{\"certificateType\":\"DOMESTIC\",\"certificateNo\":\"CN-001\",\"ownProduct\":true,\"firstObtainedDate\":\"2020-01-01\",\"effectiveDate\":\"2020-02-01\",\"expiryDate\":\"2030-02-01\",\"projectCodeIds\":[100],\"classification\":\"II\",\"historicalValues\":{\"原项目\":\"OLD\"}}").build();original.setTenantId(1L);
        lenient().when(certificates.selectByIdForUpdate(1L)).thenReturn(certificate);
        lenient().when(snapshots.selectById(111L)).thenReturn(original);
        lenient().when(enterprises.getEnabledEnterprises(anyList(),anySet())).thenAnswer(inv->{Long id=inv.<List<Long>>getArgument(0).get(0);return List.of(MdmEnterpriseRespDTO.builder().id(id).tenantId(1L).name("公司"+id).type("OWNED_COMPANY").build());});
        lenient().when(requests.insert(any(DccRegistrationCertificateAccessRequestDO.class))).thenAnswer(inv->{saved=inv.getArgument(0);saved.setId(9L);return 1;});
    }
    private DccRegistrationCertificateAttributeService.Input external(){return new DccRegistrationCertificateAttributeService.Input(3,6L,false,List.of(),"EXTERNAL","纠正归属",null);}
    private void approved() {saved.setStatus("APPROVED");when(requests.selectById(9L)).thenReturn(saved);}
    private void writes() {
        when(snapshots.insert(any(DccRegistrationCertificateSnapshotDO.class))).thenAnswer(inv->{inv.<DccRegistrationCertificateSnapshotDO>getArgument(0).setId(112L);return 1;});
        when(audits.insert(any(DccRegistrationCertificateAuditDO.class))).thenReturn(1);
        when(jdbc.update(anyString(),any(Object[].class))).thenReturn(1);
    }
    @ParameterizedTest @ValueSource(strings={"DOMESTIC","CE","FDA"})
    void submissionDoesNotChangeFormalData(String type) {
        original.setFactsJson(original.getFactsJson().replace("DOMESTIC",type));
        assertEquals(9L,service.submit(1L,99L,1L,"key",external()));
        assertEquals("SUBMITTED",saved.getStatus());assertEquals(5L,certificate.getOwnerCompanyId());
        var detail=JsonUtils.parseObject(saved.getDetailJson(),DccRegistrationCertificateAttributeService.Submission.class);
        assertEquals(6L,detail.after().ownerCompanyId());assertEquals(false,detail.after().ownProduct());
        verifyNoInteractions(bindings,audits);verify(snapshots,never()).insert(any(DccRegistrationCertificateSnapshotDO.class));
    }
    @ParameterizedTest @ValueSource(strings={"DOMESTIC","CE"})
    void bothProductionModesTrueCanBeModifiedAndApproved(String type) {
        original.setFactsJson(original.getFactsJson().replace("DOMESTIC",type));
        original.setEntrustedProduction(false);
        original.setSelfProduction(true);
        var input = new DccRegistrationCertificateAttributeService.Input(3,6L,false,List.of(),"EXTERNAL","同时自行生产和委托生产",null,
                Map.of(), Map.of("entrustedProduction", true, "selfProduction", true,
                        "entrustedEnterprisesJson", "[{\"enterpriseId\":30,\"enterpriseName\":\"受托企业\"}]"));
        assertEquals(9L,service.submit(1L,99L,1L,"both-true",input));
        approved();writes();service.approve(1L,88L,9L);
        var capture=ArgumentCaptor.forClass(DccRegistrationCertificateSnapshotDO.class);
        verify(snapshots).insert(capture.capture());
        assertTrue(capture.getValue().getEntrustedProduction());
        assertTrue(capture.getValue().getSelfProduction());
        assertEquals("[{\"enterpriseId\":30,\"enterpriseName\":\"受托企业\"}]", capture.getValue().getEntrustedEnterprisesJson());
        assertFalse(original.getEntrustedProduction());
    }
    @ParameterizedTest @ValueSource(strings={"DOMESTIC","CE","FDA"})
    void bothProductionModesFalseCanBeModifiedAndApproved(String type) {
        original.setFactsJson(original.getFactsJson().replace("DOMESTIC",type));
        if ("FDA".equals(type)) original.setFactsJson("{\"certificateType\":\"FDA\",\"ownProduct\":true,\"classification\":\"II\",\"tradeName\":\"Test\",\"submissionType\":\"EXEMPT\",\"regulationCode\":\"21 CFR 870\",\"listingNumber\":\"D1\",\"listingDate\":\"2026-01-01\",\"factoryRegistrationStatus\":\"ACTIVE\",\"customerHeld\":false}");
        original.setEntrustedProduction(false);
        original.setSelfProduction(false);
        var input = new DccRegistrationCertificateAttributeService.Input(3,6L,false,List.of(),"EXTERNAL","双否生产关系修改",null,
                Map.of(), Map.of("entrustedProduction", false, "selfProduction", false));
        assertEquals(9L,service.submit(1L,99L,1L,"both-false",input));
        approved();writes();service.approve(1L,88L,9L);
        var capture=ArgumentCaptor.forClass(DccRegistrationCertificateSnapshotDO.class);
        verify(snapshots).insert(capture.capture());
        assertFalse(capture.getValue().getEntrustedProduction());
        assertFalse(capture.getValue().getSelfProduction());
    }
    @Test void ceCorrectionRetainsPairsAndOriginalSnapshot() {
        original.setFactsJson(original.getFactsJson().replace("DOMESTIC", "CE"));
        var records = List.of(Map.of("revision","Rev.01","certificateNo","CE-01","issueDate","2025-01-02"),
                              Map.of("revision","Rev.02","certificateNo","CE-02","issueDate","2026-03-04"));
        var input = new DccRegistrationCertificateAttributeService.Input(3,6L,false,List.of(),"EXTERNAL","核对证书和型号",null,
                Map.of("ceCertificates",records, "modelSpecifications",List.of(" A ","B")));
        assertEquals(9L, service.submit(1L,99L,1L,"ce-records",input));
        var review=JsonUtils.parseObject(saved.getDetailJson(),DccRegistrationCertificateAttributeService.Submission.class);
        assertEquals(records, review.input().factsChanges().get("ceCertificates"));
        assertEquals(List.of("A","B"), review.input().factsChanges().get("modelSpecifications"));
        approved();writes();service.approve(1L,88L,9L);
        var capture=ArgumentCaptor.forClass(DccRegistrationCertificateSnapshotDO.class);
        verify(snapshots).insert(capture.capture());
        var facts=JsonUtils.parseObject(capture.getValue().getFactsJson(),Map.class);
        assertEquals(records,facts.get("ceCertificates"));
        assertEquals("CE-02",facts.get("certificateNo"));
        assertEquals(List.of("A","B"),facts.get("modelSpecifications"));
        assertEquals("CN-001",DccRegistrationCertificateFacts.parse(original.getFactsJson()).getCertificateNo());
        assertEquals(111L,original.getId());
    }

    @Test void ceCorrectionRejectsDuplicateModelsAndRevisionsAndForeignFields() {
        var field = Map.<String,Object>of("ceCertificates",List.of(Map.of("revision","R1")));
        assertThrows(ServiceException.class,()->service.submit(1L,99L,1L,"no-domestic",
                new DccRegistrationCertificateAttributeService.Input(3,6L,false,List.of(),"EXTERNAL","测试",null,field)));
        original.setFactsJson(original.getFactsJson().replace("DOMESTIC","CE"));
        for (var invalid : List.<Map<String,Object>>of(
                Map.of("ceCertificates",List.of(Map.of("revision","R1"),Map.of("revision"," R1 "))),
                Map.of("ceCertificates",List.of(Map.of("revision"," "))),
                Map.of("modelSpecifications",List.of("A"," A ")),Map.of("modelSpecifications",List.of(" ")))) {
            assertThrows(ServiceException.class,()->service.submit(1L,99L,1L,"invalid",
                    new DccRegistrationCertificateAttributeService.Input(3,6L,false,List.of(),"EXTERNAL","测试",null,invalid)));
        }
        verify(requests,never()).insert(any(DccRegistrationCertificateAccessRequestDO.class));
    }

    @Test void approvalReplacesBindingsAndPreservesNameAndHistory() {
        String previous=original.getFactsJson();service.submit(1L,99L,1L,"key",external());approved();writes();
        service.approve(1L,88L,9L);
        var capture=ArgumentCaptor.forClass(DccRegistrationCertificateSnapshotDO.class);verify(snapshots).insert(capture.capture());
        var next=capture.getValue();assertEquals("原产品中文名称",next.getProductName());assertEquals(3,next.getRevisionNo());
        var facts=DccRegistrationCertificateFacts.parse(next.getFactsJson());assertFalse(facts.getOwnProduct());assertEquals("EXTERNAL",facts.getProjectCode());assertEquals(List.of(),facts.getProjectCodeIds());assertEquals("OLD",facts.getHistoricalValues().get("原项目"));
        assertEquals(previous,original.getFactsJson());
        verify(bindings).confirm(1L,1L,List.of(),88L);
        verify(jdbc).update(startsWith("UPDATE dcc_registration_certificate SET"),eq(6L),isNull(),isNull(),eq(112L),eq("88"),eq(1L),eq(1L),eq(3));
    }
    @Test void systemSelectionReplacesOldProjects() {
        var project=DccProjectCodeDO.builder().id(200L).productMasterId(30L).build();
        when(validator.validateProjectCode(1L,99L,200L,null)).thenReturn(project);when(validator.resolveProjectProductIfBound(project)).thenReturn(product);
        when(jdbc.queryForObject(anyString(),eq(Long.class),any(Object[].class))).thenReturn(0L);
        var input=new DccRegistrationCertificateAttributeService.Input(3,5L,true,List.of(200L),null,"更正项目",null);
        service.submit(1L,99L,1L,"key",input);approved();writes();service.approve(1L,88L,9L);
        verify(bindings).confirm(1L,1L,List.of(product),88L);
        verify(jdbc).update(startsWith("UPDATE dcc_registration_certificate SET"),eq(5L),eq(200L),eq(30L),eq(112L),eq("88"),eq(1L),eq(1L),eq(3));
    }
    @Test void systemSelectionWithoutProductBindingCanBeApproved() {
        var project=DccProjectCodeDO.builder().id(200L).build();
        when(validator.validateProjectCode(1L,99L,200L,null)).thenReturn(project);
        when(validator.resolveProjectProductIfBound(project)).thenReturn(null);
        when(jdbc.queryForObject(anyString(),eq(Long.class),any(Object[].class))).thenReturn(0L);
        var input=new DccRegistrationCertificateAttributeService.Input(3,5L,true,List.of(200L),null,"更正项目",null);
        service.submit(1L,99L,1L,"key",input);approved();writes();service.approve(1L,88L,9L);
        verify(bindings).confirm(1L,1L,List.of(),88L);
        verify(jdbc).update(startsWith("UPDATE dcc_registration_certificate SET"),eq(5L),eq(200L),isNull(),eq(112L),eq("88"),eq(1L),eq(1L),eq(3));
    }
    @Test void staleApprovalDoesNotOverwriteAnotherUpdate() {
        service.submit(1L,99L,1L,"key",external());approved();certificate.setRowVersion(4);
        assertThrows(ServiceException.class,()->service.approve(1L,88L,9L));verifyNoInteractions(bindings,audits);
    }
    @Test void unapprovedRequestCannotApply() {
        service.submit(1L,99L,1L,"key",external());when(requests.selectById(9L)).thenReturn(saved);
        assertThrows(ServiceException.class,()->service.approve(1L,88L,9L));verifyNoInteractions(bindings,audits);
    }
    @Test void sameKeySamePayloadReplaysWithoutNewRequest() {
        service.submit(1L,99L,1L,"key",external());when(requests.selectByTenantAndRequestKey(1L,"ATTRIBUTE:99:key")).thenReturn(saved);
        assertEquals(9L,service.submit(1L,99L,1L,"key",external()));verify(requests,times(1)).insert(any(DccRegistrationCertificateAccessRequestDO.class));
    }
    @Test void sameKeyDifferentPayloadFails() {
        service.submit(1L,99L,1L,"key",external());when(requests.selectByTenantAndRequestKey(1L,"ATTRIBUTE:99:key")).thenReturn(saved);
        var changed=new DccRegistrationCertificateAttributeService.Input(3,7L,false,List.of(),"OTHER","不同",null);
        assertThrows(ServiceException.class,()->service.submit(1L,99L,1L,"key",changed));
    }
    @Test void crossTenantFailsBeforeLookupOrWriting() {assertThrows(ServiceException.class,()->service.submit(2L,99L,1L,"key",external()));verifyNoInteractions(requests,bindings);}
    @Test void pendingBusinessBlocksSubmit() {when(certificates.countPendingUploads(1L,1L)).thenReturn(1);assertThrows(ServiceException.class,()->service.submit(1L,99L,1L,"key",external()));verify(requests,never()).insert(any(DccRegistrationCertificateAccessRequestDO.class));}
    @Test void pendingRenewalBlocksSubmit() {certificate.setPendingVersionId(12L);assertThrows(ServiceException.class,()->service.submit(1L,99L,1L,"key",external()));}
    @Test void missingExternalProjectFails() {var input=new DccRegistrationCertificateAttributeService.Input(3,6L,false,List.of()," ","更正",null);assertThrows(ServiceException.class,()->service.submit(1L,99L,1L,"key",input));}
    @Test void occupiedProjectFails() {
        var project=DccProjectCodeDO.builder().id(200L).build();when(validator.validateProjectCode(1L,99L,200L,null)).thenReturn(project);when(validator.resolveProjectProductIfBound(project)).thenReturn(product);
        when(jdbc.queryForObject(anyString(),eq(Long.class),any(Object[].class))).thenReturn(1L);
        var input=new DccRegistrationCertificateAttributeService.Input(3,5L,true,List.of(200L),null,"更正",null);
        assertThrows(ServiceException.class,()->service.submit(1L,99L,1L,"key",input));verifyNoInteractions(bindings);
    }
}
