package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateFacts;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.*;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.mdm.api.companyscope.MdmCompanyScopeApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.MdmEnterpriseApi;
import cn.iocoder.yudao.module.mdm.api.enterprise.dto.MdmEnterpriseRespDTO;
import cn.iocoder.yudao.module.mdm.api.product.MdmProductApi;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RegistrationCertificateOptionalProjectTest {
    @ParameterizedTest
    @CsvSource({"DOMESTIC,false", "DOMESTIC,true", "CE,false", "CE,true", "FDA,false", "FDA,true"})
    void validatesExistingDraftWithOrWithoutProjectAndNoProductBinding(String type, boolean selected) {
        var projects=mock(DccProjectCodeService.class);
        var enterprises=mock(MdmEnterpriseApi.class);
        var products=mock(MdmProductApi.class);
        var clock=mock(DccRegistrationCertificateBusinessClock.class);
        var validator=new DccRegistrationCertificatePrerequisiteValidator(mock(MdmCompanyScopeApi.class),enterprises,products,projects,clock);
        when(enterprises.getEnabledEnterprises(List.of(21L),Set.of("OWNED_COMPANY"))).thenReturn(List.of(
                MdmEnterpriseRespDTO.builder().id(21L).tenantId(11L).name("Company").type("OWNED_COMPANY").status("ENABLE").build()));
        if(selected){
            var project=DccProjectCodeDO.builder().id(31L).projectCode("P-001").status("ENABLE").build();project.setTenantId(11L);
            when(projects.getProjectCode(41L,31L)).thenReturn(project);
        }
        var facts=new DccRegistrationCertificateFacts();
        facts.setCertificateType(type);facts.setOwnProduct(true);facts.setClassification("DOMESTIC".equals(type) ? "第二类" : "CE".equals(type) ? "Class IIa" : "Class II");
        facts.setProjectCodeIds(selected?List.of(31L):List.of());
        if("FDA".equals(type)){
            facts.setProductNameEn("Optional project device");facts.setProductCode("ABC");facts.setSubmissionType("EXEMPT");facts.setCustomerHeld(false);
            facts.setTradeName("无");facts.setRegulationCode("21 CFR 870");
            facts.setListingNumber("D123456");facts.setListingDate(LocalDate.of(2026,1,2));
            facts.setApprovalLetterStatus("VALID");facts.setFactoryRegistrationStatus("ACTIVE");
        }else{
            facts.setExpiryDate(LocalDate.of(2030,1,1));
            if ("CE".equals(type)) {
                facts.setApprovalDate(LocalDate.of(2026, 1, 2));
                facts.setProductNameEn("Stated product");
                facts.setNotifiedBodyCode("0123");
                var row = new DccRegistrationCertificateFacts.CeCertificate();
                row.setCertificateNo("CE-DRAFT-01");
                facts.setCeCertificates(List.of(row));
            }
            if("DOMESTIC".equals(type)){
                facts.setApprovalDate(LocalDate.of(2020,1,2));facts.setCertificateNo("CERT-1");facts.setFirstObtainedDate(LocalDate.of(2020,1,1));facts.setEffectiveDate(LocalDate.of(2020,1,2));
                when(clock.businessDate()).thenReturn(LocalDate.of(2026,12,7));
            }
        }
        facts.validateCreation();
        if ("CE".equals(type)) assertEquals(facts.getApprovalDate(), facts.getEffectiveDate());
        if ("FDA".equals(type)) assertNull(facts.getApprovalLetterStatus());
        assertEquals(selected ? List.of(31L) : List.of(), facts.boundProjectCodeIds());
        var draft=new DccRegistrationCertificateDraftData(21L,null,"Stated product",selected?31L:null,
                facts.getFirstObtainedDate(),facts.getCertificateNo(),facts.getApprovalDate(),facts.getEffectiveDate(),facts.getExpiryDate(),facts.getClassification(),
                null,null,null,null,null,null,null,false,!"FDA".equals(type),List.of(),null,facts.toJson());
        var resolved = validator.validate(11L,41L,draft);
        assertEquals("Stated product",resolved.productName());
        assertNull(resolved.projectProduct());
        verifyNoInteractions(products);
        if(!selected)verifyNoInteractions(projects);
        else verify(projects).getProjectCode(41L,31L);
    }
}
