package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.dataobject.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.dal.mysql.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.*;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

class RegistrationCertificateFirstProductTest {
    @ParameterizedTest
    @ValueSource(booleans={false,true})
    void canAppendFirstProductAndKeepPreviouslySelectedProjects(boolean existingProject) {
        var certificates=mock(DccRegistrationCertificateMapper.class);
        var snapshots=mock(DccRegistrationCertificateSnapshotMapper.class);
        var entrusted=mock(DccRegistrationCertificateSnapshotEntrustedMapper.class);
        var audits=mock(DccRegistrationCertificateAuditMapper.class);
        var validator=mock(DccRegistrationCertificatePrerequisiteValidator.class);
        var bindings=mock(DccRegistrationCertificateProductBindingService.class);
        var service=new DccRegistrationCertificateProductMaintenanceService();
        var permissions=mock(cn.iocoder.yudao.module.system.api.permission.PermissionApi.class);
        when(permissions.hasAnyRoles(41L,"dcc_registration_certificate_approver")).thenReturn(true);
        when(permissions.hasAnyPermissions(org.mockito.ArgumentMatchers.eq(41L),org.mockito.ArgumentMatchers.any(String[].class))).thenReturn(true);
        ReflectionTestUtils.setField(service,"permissions",permissions);
        ReflectionTestUtils.setField(service,"certificates",certificates);
        ReflectionTestUtils.setField(service,"snapshots",snapshots);
        ReflectionTestUtils.setField(service,"entrusted",entrusted);
        ReflectionTestUtils.setField(service,"audits",audits);
        ReflectionTestUtils.setField(service,"validator",validator);
        ReflectionTestUtils.setField(service,"bindings",bindings);
        ReflectionTestUtils.setField(service,"clock",mock(DccRegistrationCertificateBusinessClock.class));
        var certificate=DccRegistrationCertificateDO.builder().id(1L).ownerCompanyId(21L).status("ACTIVE")
                .currentSnapshotId(2L).currentVersionId(3L).rowVersion(1).projectCodeId(existingProject?30L:null).build();
        certificate.setTenantId(11L);
        when(certificates.selectByIdForUpdate(1L)).thenReturn(certificate);
        var facts=new DccRegistrationCertificateFacts();facts.setCertificateType("CE");facts.setOwnProduct(true);
        facts.setProjectCodeIds(existingProject?List.of(30L):List.of());
        var original=DccRegistrationCertificateSnapshotDO.builder().id(2L).versionId(3L).revisionNo(1).factsJson(facts.toJson()).build();
        original.setTenantId(11L);when(snapshots.selectById(2L)).thenReturn(original);
        var project=DccProjectCodeDO.builder().id(31L).build();
        when(validator.validateProjectCode(11L,41L,31L,null)).thenReturn(project);
        var product=new DccRegistrationCertificateProjectProduct(31L,51L,"P51","Product",List.of());
        when(validator.resolveProjectProduct(project)).thenReturn(product);
        when(entrusted.selectListBySnapshotId(2L)).thenReturn(List.of());
        when(snapshots.insert(any(DccRegistrationCertificateSnapshotDO.class))).thenAnswer(inv->{inv.<DccRegistrationCertificateSnapshotDO>getArgument(0).setId(4L);return 1;});
        when(certificates.updateById(any(DccRegistrationCertificateDO.class))).thenReturn(1);
        when(audits.insert(any(DccRegistrationCertificateAuditDO.class))).thenReturn(1);
        service.addProducts(11L,41L,1L,1,List.of(31L));
        var snapshot=ArgumentCaptor.forClass(DccRegistrationCertificateSnapshotDO.class);
        verify(snapshots).insert(snapshot.capture());
        var saved=DccRegistrationCertificateFacts.parse(snapshot.getValue().getFactsJson());
        assertEquals(existingProject?List.of(30L,31L):List.of(31L),saved.getProjectCodeIds());
        assertEquals(List.of(product),saved.getProjectProducts());
        assertEquals(existingProject?30L:31L,certificate.getProjectCodeId());
        verify(bindings).confirm(11L,1L,List.of(product),41L);
    }
}
