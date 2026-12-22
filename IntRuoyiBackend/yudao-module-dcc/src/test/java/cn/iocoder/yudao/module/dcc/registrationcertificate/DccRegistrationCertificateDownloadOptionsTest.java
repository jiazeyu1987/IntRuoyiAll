package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accessrequest.DccRegistrationCertificateAccessRequestService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.accessrequest.DccRegistrationCertificateDownloadOptions;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DccRegistrationCertificateDownloadOptionsTest {
    @Test
    void onlyLatestOwnDecisionForAccessibleFiles() {
        var service = mock(DccRegistrationCertificateAccessRequestService.class);
        var ids = List.of(11L, 12L, 13L, 14L);
        when(service.downloadEligibility(1L, 7L, 3L, ids)).thenReturn(Map.of(11L, new DccRegistrationCertificateDownloadOptions.Option(11L,"a","AVAILABLE",null),
                12L, new DccRegistrationCertificateDownloadOptions.Option(12L,"b","AVAILABLE",null),
                13L, new DccRegistrationCertificateDownloadOptions.Option(13L,"c","AVAILABLE",null)));
        try (var ds = new SingleConnectionDataSource("jdbc:h2:mem:", true)) {
            var jdbc = new JdbcTemplate(ds);
            jdbc.execute("""
                    CREATE TABLE dcc_registration_certificate_access_request(
                      id INT,tenant_id INT,requester_user_id INT,certificate_id INT,request_type VARCHAR DEFAULT 'DOWNLOAD_FILE',
                      status VARCHAR,reject_reason VARCHAR,deleted INT DEFAULT 0,requested_at INT DEFAULT 1)
                    """);
            jdbc.execute("""
                    CREATE TABLE dcc_registration_certificate_access_request_file(
                      request_id INT,business_file_id INT,tenant_id INT DEFAULT 1,download_requested INT DEFAULT 1,deleted INT DEFAULT 0)
                    """);
            jdbc.update("""
                    INSERT INTO dcc_registration_certificate_access_request
                      (id,tenant_id,requester_user_id,certificate_id,status,reject_reason) VALUES
                      (1,1,7,3,'REJECTED','补充用途'),(2,1,7,3,'WITHDRAWN',NULL),
                      (3,1,8,3,'REJECTED','other user'),(4,2,7,3,'REJECTED','other tenant'),
                      (5,1,7,4,'REJECTED','other certificate')
                    """);
            jdbc.update("""
                    INSERT INTO dcc_registration_certificate_access_request_file(request_id,business_file_id)
                      VALUES (1,11),(1,12),(1,14),(2,12),(3,11),(4,11),(5,13)
                    """);
            var result = new DccRegistrationCertificateDownloadOptions(service, jdbc).list(1L,7L,3L,ids);
            assertEquals(3, result.size());
            var byId = result.stream().collect(java.util.stream.Collectors.toMap(
                    DccRegistrationCertificateDownloadOptions.Option::businessFileId, option -> option));
            assertEquals(new DccRegistrationCertificateDownloadOptions.Option(11L,"a","REJECTED","补充用途"), byId.get(11L));
            assertEquals(new DccRegistrationCertificateDownloadOptions.Option(12L,"b","WITHDRAWN",null), byId.get(12L));
            assertEquals(new DccRegistrationCertificateDownloadOptions.Option(13L,"c","AVAILABLE",null), byId.get(13L));
        }
    }
}
