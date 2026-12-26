package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.domain.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DccRegistrationCertificateEntrustedNameServiceTest {
    @Test void manualAndLegacySnapshotsRemainValidWithoutInventingMdmId() {
        assertDoesNotThrow(()->DccRegistrationCertificateEntrustedNameService.validateJson(true,false,"[{\"enterpriseName\":\"手填企业\"}]"));
        assertDoesNotThrow(()->DccRegistrationCertificateEntrustedNameService.validateJson(true,false,"[{\"enterpriseId\":123,\"enterpriseName\":\"历史企业\"}]"));
        assertThrows(IllegalArgumentException.class,()->DccRegistrationCertificateEntrustedNameService.validateJson(false,true,"[{\"enterpriseName\":\"隐藏企业\"}]"));
        assertThrows(IllegalArgumentException.class,()->DccRegistrationCertificateEntrustedNameService.validateJson(true,false,"[]"));
    }
    @Test void normalizedDuplicateNamesAreRejected() {
        assertEquals("abc company",DccRegistrationCertificateEntrustedNameService.normalize(" ＡＢＣ   Company "));
        assertThrows(IllegalArgumentException.class,()->new DccRegistrationCertificateProductionRelation(true,false,List.of(
            new DccRegistrationCertificateEntrustedEnterprise(null,"ＡＢＣ"),new DccRegistrationCertificateEntrustedEnterprise(null,"abc"))));
    }
    @Test void candidatesAreSeparatedByTypeAndTenant() {
        var jdbc=mock(JdbcTemplate.class);var service=new DccRegistrationCertificateEntrustedNameService(jdbc);
        service.candidates(99L,"CE"," acme ");
        verify(jdbc).queryForList(anyString(),eq(99L),eq("CE"),eq("%acme%"));
        assertThrows(IllegalArgumentException.class,()->service.candidates(99L,"UNKNOWN",null));
        verifyNoMoreInteractions(jdbc);
    }
    @Test void approvalPublishesSnapshotNamesWithAtomicUniqueKeyUpsert() {
        var jdbc=mock(JdbcTemplate.class);var service=new DccRegistrationCertificateEntrustedNameService(jdbc);
        when(jdbc.queryForMap(anyString(),eq(99L),eq(42L))).thenReturn(Map.of("facts_json","{\"certificateType\":\"DOMESTIC\"}","entrusted_production",true,
            "entrusted_enterprises_json","[{\"enterpriseName\":\" Acme \"}]"));
        service.publishSnapshot(99L,42L);
        verify(jdbc).update(contains("ON DUPLICATE KEY UPDATE id=id"),eq(99L),eq("DOMESTIC"),eq("acme"),eq("Acme"),eq(42L));
    }
}
