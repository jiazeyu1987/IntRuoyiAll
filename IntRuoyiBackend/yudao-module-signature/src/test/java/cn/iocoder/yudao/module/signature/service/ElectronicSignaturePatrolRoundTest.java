package cn.iocoder.yudao.module.signature.service;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureSubjectAdapter;
import cn.iocoder.yudao.module.signature.api.dto.*;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import cn.iocoder.yudao.module.signature.api.SignatureImageProvider;
import cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ElectronicSignaturePatrolRoundTest {
    private static final String ACTION = "PQC_PATROL_ROUND_CORRECTION";

    @Test
    void patrolCorrectionAuthenticatesAndRecordsBothTimes() {
        var request = new MockHttpServletRequest();
        request.addHeader(SignatureBusinessTime.HEADER, "2025-12-23T18:20:00");
        var previous = RequestContextHolder.getRequestAttributes();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        TenantContextHolder.setTenantId(1L);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(101L);
            var users = mock(AdminUserApi.class);
            when(users.getUser(101L)).thenReturn(new AdminUserRespDTO().setId(101L).setNickname("巡检员"));
            var records = mock(ElectronicSignatureRecordMapper.class);
            doAnswer(call -> {
                call.getArgument(0, ElectronicSignatureRecordDO.class).setId(7L);
                return 1;
            }).when(records).insert(any(ElectronicSignatureRecordDO.class));
            var service = service(users, records);

            var result = service.sign(command(ACTION, "012345"));

            verify(users).reauthenticateForSignature(101L, "012345");
            var saved = ArgumentCaptor.forClass(ElectronicSignatureRecordDO.class);
            verify(records).insert(saved.capture());
            var row = saved.getValue();
            assertEquals("SESSION_PLUS_PIN", row.getAuthenticationMethod());
            assertEquals(101L, row.getActorId());
            assertEquals("V2", row.getEvidenceFormatVersion());
            assertEquals(64, row.getEvidenceHash().length());
            assertEquals(LocalDateTime.of(2025, 12, 23, 18, 20), row.getBusinessOccurredAt());
            assertEquals(result.signedAt(), row.getSignedAt());
            assertTrue(row.getSignedAt().isAfter(row.getBusinessOccurredAt()));
            assertFalse(row.getCanonicalContentJson().contains("012345"));
            request.removeHeader(SignatureBusinessTime.HEADER);
            request.addHeader(SignatureBusinessTime.HEADER, "2999-12-23T18:20:00");
            var future = service.sign(command(ACTION, "012345"));
            assertEquals(LocalDateTime.of(2999, 12, 23, 18, 20), future.businessOccurredAt());
            assertTrue(future.signedAt().isBefore(future.businessOccurredAt()));
            verify(records, times(2)).insert(any(ElectronicSignatureRecordDO.class));
        } finally {
            RequestContextHolder.setRequestAttributes(previous);
            TenantContextHolder.clear();
        }
    }

    @Test
    void loggedInOperatorCannotSignWithMissingOrRejectedCredentials() {
        var users = mock(AdminUserApi.class);
        var records = mock(ElectronicSignatureRecordMapper.class);
        var service = service(users, records);
        TenantContextHolder.setTenantId(1L);
        try (var security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(101L);
            assertThrows(ServiceException.class, () -> service.sign(command(ACTION, null)));
            assertThrows(ServiceException.class, () -> service.sign(command("FIELD_CHANGE", " ")));
            doThrow(new IllegalArgumentException("invalid PIN")).when(users).reauthenticateForSignature(101L, "999999");
            assertThrows(IllegalArgumentException.class, () -> service.sign(command(ACTION, "999999")));
            verify(users).reauthenticateForSignature(101L, "999999");
            verify(records, never()).insert(any(ElectronicSignatureRecordDO.class));
        } finally {
            TenantContextHolder.clear();
        }
    }

    private ElectronicSignatureCommand command(String action,String credential) {
        return new ElectronicSignatureCommand("MES",action,"MES_BATCH_RECORD","round-3-to-4","1",credential,
                "确认将第3轮移至第4轮","round-confirm",null,null);
    }
    private ElectronicSignatureServiceImpl service(AdminUserApi users,ElectronicSignatureRecordMapper records) {
        var service=new ElectronicSignatureServiceImpl(java.time.Clock.systemUTC());
        ReflectionTestUtils.setField(service,"adminUserApi",users);
        var provider = mock(SignatureAuthenticationApi.class);
        when(provider.identityDomain()).thenReturn("SYSTEM_USER");
        when(provider.credentialType(101L)).thenReturn("PIN");
        ReflectionTestUtils.setField(service, "authenticationProviders", List.of(provider));
        var signatureImages = mock(SignatureImageProvider.class);
        when(signatureImages.capture(anyLong())).thenReturn(cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseTree("{\"state\":\"CAPTURED\",\"snapshot\":{\"imageId\":\"1\",\"versionNo\":\"1\",\"fileId\":\"3\",\"fileUrl\":\"signed.png\",\"contentType\":\"image/png\",\"fileSize\":\"120\",\"imageStatus\":\"ACTIVE\",\"verifiedStatus\":\"VALID\",\"sha256\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"}}"));
        ReflectionTestUtils.setField(service, "signatureImages", signatureImages);
        ReflectionTestUtils.setField(service,"signatureRecordMapper",records);
        ReflectionTestUtils.setField(service,"gxpAuditService",mock(GxpAuditService.class));
        ReflectionTestUtils.setField(service,"subjectAdapters",List.of(new ElectronicSignatureSubjectAdapter(){
            public String moduleCode(){return "MES";}
            public Set<SignatureActionDefinition> supportedActions(){return Set.of(
                new SignatureActionDefinition("MES","PQC_PATROL_ROUND_CORRECTION","MES_BATCH_RECORD","CONFIRM","轮次更正确认","v1"),
                new SignatureActionDefinition("MES","FIELD_CHANGE","MES_BATCH_RECORD","CHANGE","字段更正","v1"));}
            public SignatureSubjectSnapshot loadAndAuthorize(SignatureSubjectCommand cmd){return new SignatureSubjectSnapshot(
                "MES_BATCH_RECORD",cmd.subjectId(),"1","{\"round\":4}",null,null,null,null,null,null,null);}
        }));
        return service;
    }
}
