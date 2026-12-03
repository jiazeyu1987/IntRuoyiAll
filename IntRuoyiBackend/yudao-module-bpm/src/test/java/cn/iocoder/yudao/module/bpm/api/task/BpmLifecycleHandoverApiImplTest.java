package cn.iocoder.yudao.module.bpm.api.task;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.api.task.dto.BpmLifecycleHandoverRecordReqDTO;
import cn.iocoder.yudao.module.bpm.dal.mysql.task.BpmSupervisorHandoverMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.validation.Validation;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class BpmLifecycleHandoverApiImplTest {
    private BpmLifecycleHandoverApiImpl api;
    private BpmSupervisorHandoverMapper mapper;
    private AdminUserApi users;
    private jakarta.validation.ValidatorFactory factory;
    @BeforeEach void setup() {
        api = new BpmLifecycleHandoverApiImpl();
        mapper = mock(BpmSupervisorHandoverMapper.class);
        users = mock(AdminUserApi.class);
        factory = Validation.buildDefaultValidatorFactory();
        ReflectionTestUtils.setField(api, "mapper", mapper);
        ReflectionTestUtils.setField(api, "users", users);
        ReflectionTestUtils.setField(api, "validator", factory.getValidator());
        TenantContextHolder.setTenantId(1L);
    }
    @AfterEach void cleanup() { TenantContextHolder.clear(); factory.close(); }
    private void accounts(int recipientStatus, String document) {
        when(users.lockSignatureIdentity(10L)).thenReturn(new AdminUserRespDTO().setId(10L).setNickname("原办理人").setStatus(1));
        when(users.lockSignatureIdentity(20L)).thenReturn(new AdminUserRespDTO().setId(20L).setNickname("接收人").setStatus(recipientStatus));
        var account = new BpmSupervisorHandoverMapper.LifecycleAccount();
        account.setNickname("原办理人"); account.setDocumentType("RESIGNATION"); account.setDocumentNo(document);
        when(mapper.lockAccount(1L, 10L)).thenReturn(account);
    }
    private BpmLifecycleHandoverRecordReqDTO request() {
        var r = new BpmLifecycleHandoverRecordReqDTO();
        r.setSourceType("EDHR_TASK"); r.setTaskId("42"); r.setTaskName("批记录复核");
        r.setPreviousUserId(10L); r.setRecipientId(20L); r.setDocumentType("RESIGNATION");
        r.setDocumentNo("LZ-1"); r.setReason("离职交接"); r.setActorId(30L); return r;
    }
    @Test void disabledPreviousAccountCanHandover() {
        accounts(0, "LZ-1");
        assertDoesNotThrow(() -> api.validateAndLock(10L, 20L, "RESIGNATION", "LZ-1"));
        var ordered = inOrder(users); ordered.verify(users).lockSignatureIdentity(10L); ordered.verify(users).lockSignatureIdentity(20L);
    }
    @Test void disabledRecipientRejected() {
        accounts(1, "LZ-1");
        assertThrows(ServiceException.class, () -> api.validateAndLock(10L, 20L, "RESIGNATION", "LZ-1"));
        verify(mapper, never()).lockAccount(anyLong(), anyLong());
    }
    @Test void supersededLifecycleDocumentRejected() {
        accounts(0, "LZ-2");
        assertThrows(ServiceException.class, () -> api.validateAndLock(10L, 20L, "RESIGNATION", "LZ-1"));
    }
    @Test void sourceMissingFromCurrentTenantRejected() {
        accounts(0, "LZ-1"); when(mapper.lockAccount(1L, 10L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> api.validateAndLock(10L, 20L, "RESIGNATION", "LZ-1"));
    }
    @Test void missingTenantRejectedBeforeAccountAccess() {
        TenantContextHolder.clear();
        assertThrows(RuntimeException.class, () -> api.validateAndLock(10L, 20L, "RESIGNATION", "LZ-1"));
        verifyNoInteractions(users, mapper);
    }
    @Test void forgedActorRejectedBeforeAccountAccess() {
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(31L);
            assertThrows(ServiceException.class, () -> api.record(request()));
            verifyNoInteractions(users, mapper);
        }
    }
    @Test void zeroInsertedRowsCannotReportSuccess() {
        accounts(0, "LZ-1");
        when(users.getUser(20L)).thenReturn(new AdminUserRespDTO().setId(20L).setNickname("接收人"));
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            assertThrows(ServiceException.class, () -> api.record(request()));
            verify(mapper).recordDomain(eq(1L), any(), eq("原办理人"), eq("接收人"));
        }
    }
    @Test void insertExceptionPropagates() {
        accounts(0, "LZ-1");
        when(users.getUser(20L)).thenReturn(new AdminUserRespDTO().setId(20L).setNickname("接收人"));
        var failure = new IllegalStateException("database insert failed");
        when(mapper.recordDomain(anyLong(), any(), anyString(), anyString())).thenThrow(failure);
        try (var login = mockStatic(SecurityFrameworkUtils.class)) {
            login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(30L);
            assertSame(failure, assertThrows(IllegalStateException.class, () -> api.record(request())));
        }
    }
}
