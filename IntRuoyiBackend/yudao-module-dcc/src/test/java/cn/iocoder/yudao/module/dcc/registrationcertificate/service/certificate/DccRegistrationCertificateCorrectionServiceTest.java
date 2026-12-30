package cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accesspolicy.DccRegistrationCertificateAccessPolicyService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.association.DccRegistrationCertificateProjectCodeFileAssociationService;
import cn.iocoder.yudao.module.dcc.service.productcatalog.DccProductCatalogRegistrationSyncService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateCorrectionServiceTest {
    DccRegistrationCertificateCorrectionService service;
    PermissionApi permissions;
    DccRegistrationCertificateMapper certificates;
    DccRegistrationCertificateVersionMapper versions;
    DccRegistrationCertificateSnapshotMapper snapshots;
    DccRegistrationCertificateSnapshotEntrustedMapper entrusted;
    DccRegistrationCertificateAuditMapper audits;
    DccRegistrationCertificateAttributeService attributes;
    DccRegistrationCertificateCorrectionMaterials materials;
    DccRegistrationCertificateProjectCodeFileAssociationService associations;
    DccProductCatalogRegistrationSyncService catalog;
    JdbcTemplate jdbc;
    DccRegistrationCertificateDO certificate;
    DccRegistrationCertificateVersionDO version;
    DccRegistrationCertificateSnapshotDO snapshot;
    DccRegistrationCertificateBusinessClock clock;
    @BeforeEach void setup() {
        service=new DccRegistrationCertificateCorrectionService();
        permissions=inject("permissions",PermissionApi.class);certificates=inject("certificates",DccRegistrationCertificateMapper.class);
        versions=inject("versions",DccRegistrationCertificateVersionMapper.class);snapshots=inject("snapshots",DccRegistrationCertificateSnapshotMapper.class);
        entrusted=inject("entrusted",DccRegistrationCertificateSnapshotEntrustedMapper.class);audits=inject("audits",DccRegistrationCertificateAuditMapper.class);
        attributes=inject("attributes",DccRegistrationCertificateAttributeService.class);materials=inject("materials",DccRegistrationCertificateCorrectionMaterials.class);
        associations=inject("associations",DccRegistrationCertificateProjectCodeFileAssociationService.class);catalog=inject("catalog",DccProductCatalogRegistrationSyncService.class);
        jdbc=inject("jdbc",JdbcTemplate.class);clock=inject("clock",DccRegistrationCertificateBusinessClock.class);
        inject("access",DccRegistrationCertificateAccessPolicyService.class);
        when(permissions.hasAnyRoles(99L,"super_admin","tenant_admin")).thenReturn(true);
        when(clock.businessDate()).thenReturn(LocalDate.of(2026,12,24));when(clock.now()).thenReturn(LocalDateTime.of(2026,12,24,12,0));
        certificate=DccRegistrationCertificateDO.builder().id(1L).status("ACTIVE").ownerCompanyId(5L).rowVersion(3).currentVersionId(10L).currentSnapshotId(100L).pendingVersionId(20L).build();certificate.setTenantId(7L);
        version=DccRegistrationCertificateVersionDO.builder().id(10L).certificateId(1L).status("CURRENT").versionType("INITIAL_CERTIFICATE").build();version.setTenantId(7L);
        var facts=new DccRegistrationCertificateFacts();facts.setCertificateType("DOMESTIC");facts.setOwnProduct(false);facts.setProjectCodeIds(List.of(30L));facts.setProjectCode("P30");facts.setClassification("第二类");facts.setCertificateNo("CN-1");facts.setFirstObtainedDate(LocalDate.of(2025,1,1));facts.setApprovalDate(LocalDate.of(2025,1,1));facts.setEffectiveDate(LocalDate.of(2025,1,1));facts.setExpiryDate(LocalDate.of(2029,12,31));
        snapshot=DccRegistrationCertificateSnapshotDO.builder().id(100L).versionId(10L).revisionNo(2).productName("Before").entrustedProduction(false).selfProduction(true).entrustedEnterprisesJson("[]").factsJson(facts.toJson()).build();snapshot.setTenantId(7L);
        when(certificates.selectByIdForUpdate(1L)).thenReturn(certificate);when(versions.selectById(10L)).thenReturn(version);
        when(snapshots.selectById(100L)).thenReturn(snapshot);
        when(attributes.company(7L,5L)).thenReturn("Company");when(attributes.projectCodes(7L,List.of(30L))).thenReturn(List.of("P30"));
        when(attributes.resolve(eq(7L),eq(99L),eq(1L),any(),any(),eq(true))).thenReturn(new DccRegistrationCertificateAttributeService.Selection(5L,"Company",false,List.of(30L),"P30",null,List.of("P30")));
        org.mockito.Mockito.doCallRealMethod().when(attributes).withProductCompany(eq(7L),any(),any(),anyMap());
        when(attributes.normalizeFactsChanges(any(),anyMap(),eq(true))).thenAnswer(inv->inv.getArgument(1));
        when(materials.replace(eq(7L),eq(99L),anyLong(),any(),anyMap(),anyMap())).thenReturn(List.of());
        when(snapshots.insert(any(DccRegistrationCertificateSnapshotDO.class))).thenAnswer(inv->{inv.<DccRegistrationCertificateSnapshotDO>getArgument(0).setId(101L);return 1;});
        when(audits.insert(any(DccRegistrationCertificateAuditDO.class))).thenReturn(1);
        when(jdbc.update(anyString(),any(Object[].class))).thenReturn(1);
    }
    <T>T inject(String name,Class<T> type){T mock=mock(type);ReflectionTestUtils.setField(service,name,mock);return mock;}
    DccRegistrationCertificateAttributeService.Input input(Map<String,Object> facts){return new DccRegistrationCertificateAttributeService.Input(3,5L,false,List.of(30L),"P30","修正录入错误",null,facts,Map.of("productName","After"));}
    DccRegistrationCertificateCorrectionService.Result save(){return service.save(7L,99L,1L,version.getId(),snapshot.getId(),"key",input(Map.of()),Map.of());}
    void pending(){version.setId(20L);version.setStatus("PENDING_EFFECTIVE");snapshot.setVersionId(20L);when(versions.selectById(20L)).thenReturn(version);when(snapshots.selectListByVersionId(20L)).thenReturn(List.of(snapshot));}
    @Test void impactDistinguishesProductCompanyFromDataOwner() {
        checkCompanyCorrection(6L, "Previous");
    }
    @Test void historicalProductWithoutCompanyCanBeAssignedWithoutChangingDataOwner() {
        checkCompanyCorrection(null, null);
    }
    private void checkCompanyCorrection(Long previousId, String previousName) {
        var facts = DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());
        facts.setOwnProduct(true);
        facts.setProductCompanyId(previousId);
        facts.setProductCompanyName(previousName);
        snapshot.setFactsJson(facts.toJson());
        when(attributes.company(7L,7L)).thenReturn("Product");
        when(attributes.resolve(eq(7L),eq(99L),eq(1L),any(),any(),eq(true)))
                .thenReturn(new DccRegistrationCertificateAttributeService.Selection(5L,"Company",true,List.of(30L),"P30",null,List.of("P30")));
        var input = new DccRegistrationCertificateAttributeService.Input(3,5L,true,List.of(30L),"P30","修正归属",null,
                Map.of("productCompanyId",7L),Map.of());
        var result = service.save(7L,99L,1L,10L,100L,"key",input,Map.of());
        assertTrue(result.impact().contains("产品归属 Product，数据所属公司 Company"));
        var saved = ArgumentCaptor.forClass(DccRegistrationCertificateSnapshotDO.class);
        verify(snapshots).insert(saved.capture());
        var finalFacts = DccRegistrationCertificateFacts.parse(saved.getValue().getFactsJson());
        assertEquals(7L, finalFacts.getProductCompanyId());
        assertEquals("Product", finalFacts.getProductCompanyName());
        assertEquals(5L, certificate.getOwnerCompanyId());
    }
    @Test void adminCanClearExistingProject() {
        certificate.setProjectCodeId(30L);
        when(attributes.resolve(eq(7L),eq(99L),eq(1L),any(),any(),eq(true)))
                .thenReturn(new DccRegistrationCertificateAttributeService.Selection(5L,"Company",false,List.of(),"P30",null,List.of()));
        var input = new DccRegistrationCertificateAttributeService.Input(3,5L,false,List.of(),"P30","修正名称",null,Map.of(),Map.of("productName","After"));
        assertNotNull(service.save(7L,99L,1L,10L,100L,"key",input,Map.of()));
        verify(audits).insert(any(DccRegistrationCertificateAuditDO.class));
    }
    @Test void roleIsCheckedBeforeReadingOrWritingCertificate(){when(permissions.hasAnyRoles(99L,"super_admin","tenant_admin")).thenReturn(false);assertThrows(ServiceException.class,this::save);verifyNoInteractions(certificates,materials,audits);}
    @Test void reasonIsRequiredBeforeAnyMutation(){assertThrows(ServiceException.class,()->service.save(7L,99L,1L,10L,100L,"key",new DccRegistrationCertificateAttributeService.Input(3,5L,false,List.of(30L),"P30"," ",null),Map.of()));verifyNoInteractions(certificates,materials,audits);}
    @Test void versionMustBelongToSameCertificateAndTenant(){version.setCertificateId(2L);assertThrows(ServiceException.class,this::save);version.setCertificateId(1L);version.setTenantId(8L);assertThrows(ServiceException.class,this::save);verifyNoInteractions(materials);}
    @Test void revokedAndHistoricalVersionsAreNotEditable(){certificate.setStatus("VOIDED");assertThrows(ServiceException.class,this::save);certificate.setStatus("ACTIVE");version.setStatus("OLD");assertThrows(ServiceException.class,this::save);verifyNoInteractions(materials);}
    @Test void sourceRevisionAndSnapshotMustStillMatch(){certificate.setRowVersion(4);assertThrows(ServiceException.class,this::save);certificate.setRowVersion(3);
        assertThrows(ServiceException.class, () -> service.save(7L, 99L, 1L, 10L, 98L, "stale", input(Map.of()), Map.of()));verifyNoInteractions(materials);}
    @Test void expiredCertificateAndRevokedApprovalCannotBeEdited(){var facts=DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());facts.setExpiryDate(LocalDate.of(2026,12,23));snapshot.setFactsJson(facts.toJson());assertThrows(ServiceException.class,this::save);facts.setExpiryDate(LocalDate.of(2029,12,31));facts.setCertificateStatus("REVOKED");snapshot.setFactsJson(facts.toJson());assertThrows(ServiceException.class,this::save);verifyNoInteractions(materials);}
    @Test void currentSavePersistsNewSnapshotAndFullAuditWithoutMutatingSource(){var result=save();assertEquals(10L,result.versionId());assertEquals(101L,result.snapshotId());var saved=ArgumentCaptor.forClass(DccRegistrationCertificateSnapshotDO.class);verify(snapshots).insert(saved.capture());assertEquals(10L,saved.getValue().getVersionId());assertEquals(3,saved.getValue().getRevisionNo());assertEquals("After",saved.getValue().getProductName());assertEquals("Before",snapshot.getProductName());var audit=ArgumentCaptor.forClass(DccRegistrationCertificateAuditDO.class);verify(audits).insert(audit.capture());var detail=JsonUtils.parseObject(audit.getValue().getDetailJson(),Map.class);assertEquals("DIRECT",detail.get("mode"));assertNotNull(detail.get("snapshotBefore"));assertNotNull(detail.get("snapshotAfter"));assertNotNull(detail.get("input"));assertNotNull(detail.get("payloadHash"));verify(catalog).syncByRegistrationCertificateId(1L);}
    @Test void pendingSaveOwnsOnlyPendingVersionAndLeavesCurrentPointerUntouched(){pending();var result=save();assertEquals(20L,result.versionId());assertTrue(result.impact().contains("现行版本和附件未变"));verify(materials).replace(eq(7L),eq(99L),eq(20L),any(),anyMap(),anyMap());verify(jdbc).update(contains("pending_version_id=?"),any(Object[].class));verify(jdbc,never()).update(contains("current_snapshot_id=?"),any(Object[].class));verifyNoInteractions(catalog);assertEquals(100L,certificate.getCurrentSnapshotId());}
    @Test void replayIsIdenticalAndRejectsChangedPayloadWithoutDuplicateWrites(){save();var capture=ArgumentCaptor.forClass(DccRegistrationCertificateAuditDO.class);verify(audits).insert(capture.capture());when(audits.selectByTenantIdAndEventKey(7L,"DIRECT_CORRECTION:99:key")).thenReturn(capture.getValue());clearInvocations(snapshots,materials,audits);assertEquals(101L,save().snapshotId());verify(snapshots,never()).insert(any(DccRegistrationCertificateSnapshotDO.class));verifyNoInteractions(materials);assertThrows(ServiceException.class,()->service.save(7L,99L,1L,10L,100L,"key",input(Map.of("remark","different")),Map.of()));}
    @Test void initialApprovalChangePreservesExistingExpiry(){var initial=DccRegistrationCertificateFacts.parse(snapshot.getFactsJson());initial.setFirstObtainedDate(LocalDate.of(2024,1,1));initial.setEffectiveDate(LocalDate.of(2024,3,1));snapshot.setFactsJson(initial.toJson());var result=service.save(7L,99L,1L,10L,100L,"dates",input(Map.of("approvalDate","2024-02-29")),Map.of());assertEquals(LocalDate.of(2029,12,31),result.expiryDate());}
    @Test void initialEffectiveChangeRecomputesExpiry() {
        var result = service.save(7L,99L,1L,10L,100L,"dates",
                input(Map.of("effectiveDate","2026-06-19","expiryDate","2030-06-29")),Map.of());
        assertEquals(LocalDate.of(2031,6,18),result.expiryDate());
    }
    @Test void renewalUsesOriginalExpiryAndRejectsCrossCertificateBase(){pending();version.setVersionType("RENEWAL_CERTIFICATE");version.setBaseSnapshotId(90L);var base=DccRegistrationCertificateSnapshotDO.builder().id(90L).versionId(9L).factsJson("{\"certificateType\":\"DOMESTIC\",\"expiryDate\":\"2026-12-28\"}").build();base.setTenantId(7L);var previous=DccRegistrationCertificateVersionDO.builder().id(9L).certificateId(1L).build();previous.setTenantId(7L);when(snapshots.selectById(90L)).thenReturn(base);when(versions.selectById(9L)).thenReturn(previous);var result=service.save(7L,99L,1L,20L,100L,"renewal",input(Map.of("approvalDate","2026-04-10")),Map.of());assertEquals(LocalDate.of(2031,12,28),result.expiryDate());previous.setCertificateId(2L);assertThrows(ServiceException.class,()->service.save(7L,99L,1L,20L,100L,"other",input(Map.of("approvalDate","2026-04-10")),Map.of()));}
    @Test void cannotResubmitHistoricalApplicationThroughCorrection(){var old=input(Map.of());var changed=new DccRegistrationCertificateAttributeService.Input(3,5L,false,List.of(30L),"P30","reason",8L,old.factsChanges(),old.snapshotChanges());assertThrows(ServiceException.class,()->service.save(7L,99L,1L,10L,100L,"key",changed,Map.of()));verifyNoInteractions(materials,audits);}
    @Test void noChangeCannotCreateAnotherSnapshot(){var unchanged=new DccRegistrationCertificateAttributeService.Input(3,5L,false,List.of(30L),"P30","reason",null,Map.of(),Map.of());assertThrows(ServiceException.class,()->service.save(7L,99L,1L,10L,100L,"key",unchanged,Map.of()));verifyNoInteractions(materials);}
    @Test void currentCertificateCannotBeMovedToFutureEffectiveDateWithoutApproval(){assertThrows(ServiceException.class,()->service.save(7L,99L,1L,10L,100L,"future",input(Map.of("effectiveDate","2027-01-01")),Map.of()));verifyNoInteractions(materials);}

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"TRADITIONAL_510K", "SPECIAL_510K", "ABBREVIATED_510K"})
    void restoring510kLetterKeepsOriginalDatesAndClearsOnlyNewSnapshotFields(String type) {
        var original = revokedLetter(type);
        snapshot.setFactsJson(original.toJson());
        var changes = input(Map.of("approvalLetterStatus", "VALID", "customerHeld", false));
        var result = service.save(7L, 99L, 1L, 10L, 100L, "restore-letter", changes, Map.of());
        assertEquals(10L, result.versionId());
        var capture = ArgumentCaptor.forClass(DccRegistrationCertificateSnapshotDO.class);
        verify(snapshots).insert(capture.capture());
        var current = DccRegistrationCertificateFacts.parse(capture.getValue().getFactsJson());
        assertEquals("VALID", current.getApprovalLetterStatus());
        assertEquals(original.getApprovalDate(), current.getApprovalDate());
        assertNull(current.getApprovalLetterRevocationDate());
        assertFalse(current.getCustomerHeld());
        assertNull(current.getCustomerTradeName());
        assertNull(current.getCertificateHolder());
        assertEquals("Internal", current.getTradeName());
        assertNull(current.getCertificateStatus());
        assertEquals(original.toJson(), snapshot.getFactsJson());
        assertEquals(LocalDate.of(2026, 9, 17), original.getApprovalLetterRevocationDate());
        assertEquals("Customer", original.getCustomerTradeName());
        verify(audits).insert(any(DccRegistrationCertificateAuditDO.class));
    }

    @Test void revokedPmaStillCannotBeCorrectedDirectly() {
        snapshot.setFactsJson(revokedLetter("PMA").toJson());
        var error = assertThrows(ServiceException.class, this::save);
        assertTrue(error.getMessage().contains("已失效"));
        verifyNoInteractions(materials);
        verify(snapshots, never()).insert(any(DccRegistrationCertificateSnapshotDO.class));
    }

    private DccRegistrationCertificateFacts revokedLetter(String type) {
        var facts = new DccRegistrationCertificateFacts();
        facts.setCertificateType("FDA");
        facts.setSubmissionType(type);
        facts.setClassification("Class II");
        facts.setOwnProduct(false);
        facts.setProjectCodeIds(List.of(30L));
        facts.setProjectCode("P30");
        facts.setProductNameEn("Test device");
        facts.setProductCode("DYB");
        facts.setKpNumber("PMA".equals(type) ? "P123456" : "K123456");
        facts.setTradeName("Internal");
        facts.setCustomerHeld(true);
        facts.setCertificateHolder("Holder");
        if ("PMA".equals(type)) facts.setCustomerName("Customer");
        else facts.setCustomerTradeName("Customer");
        facts.setApprovalDate(LocalDate.of(2026, 4, 2));
        facts.setApprovalLetterStatus("REVOKED");
        if (facts.is510k()) facts.setApprovalLetterRevocationDate(LocalDate.of(2026, 9, 17));
        facts.setRegulationCode("21 CFR 870.1330");
        facts.setListingNumber("D12345");
        facts.setListingDate(LocalDate.of(2026, 5, 18));
        facts.setFactoryRegistrationStatus("ACTIVE");
        facts.validate();
        return facts;
    }
}
