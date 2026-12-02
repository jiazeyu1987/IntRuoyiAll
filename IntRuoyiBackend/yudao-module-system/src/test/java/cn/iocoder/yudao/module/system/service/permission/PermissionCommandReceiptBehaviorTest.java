package cn.iocoder.yudao.module.system.service.permission;

import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.dal.dataobject.logger.OperateLogDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.*;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.logger.OperateLogMapper;
import cn.iocoder.yudao.module.system.dal.mysql.permission.*;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditDevelopmentMode;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PermissionCommandReceiptBehaviorTest {
    private final PermissionCommandProtocol protocol = new PermissionCommandProtocol();
    private final PermissionCommandReceiptMapper receipts = mock(PermissionCommandReceiptMapper.class);
    private final OperateLogMapper logs = mock(OperateLogMapper.class);
    private static final String OP = "system.permission.user-role.assign";
    private final Map<String, Object> before = Map.of("userId", "12", "roleIds", List.of("10"));
    private final Map<String, Object> after = Map.of("userId", "12", "roleIds", List.of("20"));

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(91L);
        LoginUser actor = new LoginUser(); actor.setId(1001L); actor.setTenantId(91L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(actor, null));
        ReflectionTestUtils.setField(protocol, "receipts", receipts);
        ReflectionTestUtils.setField(protocol, "operateLogs", logs);
        var users = mock(AdminUserMapper.class);
        var user = new AdminUserDO(); user.setId(12L); user.setUsername("xujianhai"); user.setNickname("徐建海");
        when(users.selectById(12L)).thenReturn(user);
        ReflectionTestUtils.setField(protocol, "users", users);
        ReflectionTestUtils.setField(protocol, "roles", mock(RoleMapper.class));
        when(receipts.lockTenant(91L)).thenReturn(91L);
        when(receipts.insert(any())).thenReturn(1);
        when(logs.insert(any(OperateLogDO.class))).thenAnswer(call -> {
            ((OperateLogDO) call.getArgument(0)).setId(301L); return 1;
        });
    }
    @AfterEach void cleanup() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }

    @ParameterizedTest @ValueSource(booleans = {true, false})
    void writesOrdinaryLogWithoutConsultingAuditMode(boolean disabled) {
        try (var mode = mockStatic(GxpAuditDevelopmentMode.class)) {
            mode.when(GxpAuditDevelopmentMode::disabled).thenReturn(disabled);
            protocol.finish(protocol.begin(OP, 12L, "调整管理者代表", "request-1", after), before, after);
            mode.verifyNoInteractions();
        }
        var log = ArgumentCaptor.forClass(OperateLogDO.class);
        verify(logs).insert(log.capture());
        assertEquals("权限分配", log.getValue().getType());
        assertTrue(log.getValue().getAction().contains("xujianhai"));
        assertTrue(log.getValue().getAction().contains("解除 1 项"));
        assertTrue(log.getValue().getExtra().contains("\"addedIds\":[\"20\"]"));
        assertTrue(log.getValue().getExtra().contains("\"removedIds\":[\"10\"]"));
        var receipt = ArgumentCaptor.forClass(PermissionCommandReceiptDO.class);
        verify(receipts).insert(receipt.capture());
        assertEquals(301L, receipt.getValue().getOperateLogId());
    }

    @Test void retryUsesReceiptAndRejectsChangedInput() {
        var command = protocol.begin(OP, 12L, "reason", "retry-key", after);
        protocol.finish(command, before, after);
        when(receipts.selectForUpdate(eq(91L), eq(OP), any())).thenReturn(command.receipt());
        assertTrue(protocol.begin(OP, 12L, "reason", "retry-key", after).replayed());
        assertThrows(IllegalStateException.class, () -> protocol.begin(OP, 12L, "changed", "retry-key", after));
        command.receipt().setSourceKey("other-key".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertThrows(IllegalStateException.class, () -> protocol.begin(OP, 12L, "reason", "retry-key", after));
        verify(logs, times(1)).insert(any(OperateLogDO.class));
    }

    @Test void historicalReceiptDoesNotRequireOldAuditEventsOrFabricateLogs() {
        var command = protocol.begin(OP, 12L, "reason", "old-key", after);
        assertNull(command.receipt().getOperateLogId());
        when(receipts.selectForUpdate(eq(91L), eq(OP), any())).thenReturn(command.receipt());
        assertTrue(protocol.begin(OP, 12L, "reason", "old-key", after).replayed());
        verifyNoInteractions(logs);
    }

    @ParameterizedTest @ValueSource(strings = {"", " ", "\uD800"})
    void rejectsInvalidKeyBeforeDatabaseAccess(String key) {
        assertThrows(RuntimeException.class, () -> protocol.begin(OP, 12L, "reason", key, after));
        verifyNoInteractions(receipts, logs);
    }

    @Test void validatesUtf8Length() {
        assertEquals(1024, PermissionCommandProtocol.validateKey("😀".repeat(256)).length);
        assertThrows(IllegalStateException.class, () -> PermissionCommandProtocol.validateKey("a".repeat(1025)));
    }

    @Test void commonMenuCommandRecordsTenantIdentityAndReplaysWithoutAnotherLog() {
        var op = "system.permission.tenant-common-menu.assign";
        var previous = Map.<String,Object>of("tenantId","91","menuIds",List.of());
        var current = Map.<String,Object>of("tenantId","91","menuIds",List.of("1200","1221"));
        var command = protocol.begin(op,91L,"全员开放审批入口","common-key",current);
        protocol.finish(command, previous, current);
        var log = ArgumentCaptor.forClass(OperateLogDO.class);
        verify(logs).insert(log.capture());
        assertEquals("SYSTEM_TENANT:91", command.receipt().getSubjectId());
        assertEquals("租户通用权限分配",log.getValue().getSubType());
        assertTrue(log.getValue().getExtra().contains("1200"));
        when(receipts.selectForUpdate(eq(91L),eq(op),any())).thenReturn(command.receipt());
        assertTrue(protocol.begin(op,91L,"全员开放审批入口","common-key",current).replayed());
        verify(logs,times(1)).insert(any(OperateLogDO.class));
        assertThrows(IllegalStateException.class, () -> protocol.begin(op,91L,"other","common-key",
                Map.of("tenantId","92","menuIds",List.of())));
    }

    @Test void missingTenantOrFailedLogCannotReturnSuccess() {
        when(receipts.lockTenant(91L)).thenReturn(null);
        assertThrows(IllegalStateException.class, () -> protocol.begin(OP, 12L, "reason", "key", after));
        when(receipts.lockTenant(91L)).thenReturn(91L);
        when(logs.insert(any(OperateLogDO.class))).thenReturn(0);
        var command = protocol.begin(OP, 12L, "reason", "key", after);
        assertThrows(IllegalStateException.class, () -> protocol.finish(command, before, after));
        verify(receipts, never()).insert(any());
    }
}
