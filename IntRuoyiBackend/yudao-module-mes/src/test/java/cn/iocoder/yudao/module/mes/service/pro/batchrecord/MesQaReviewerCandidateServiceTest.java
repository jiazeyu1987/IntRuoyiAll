package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesQaReviewerCandidateServiceTest {
    private final AdminUserMapper users = mock(AdminUserMapper.class);
    private final PermissionApi permissions = mock(PermissionApi.class);
    private final MesQaReviewerCandidateService service = new MesQaReviewerCandidateService();
    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(71L);
        ReflectionTestUtils.setField(service, "users", users);
        ReflectionTestUtils.setField(service, "permissions", permissions);
    }
    @AfterEach void cleanup() { TenantContextHolder.clear(); }
    @Test void filtersTenantAndStatusThenRequestsBatchDisposalPermission() {
        when(users.selectListByStatus(0)).thenReturn(List.of(user(1L, 71L, 0), user(2L, 72L, 0),
                user(3L, 71L, 1), user(4L, 71L, 0)));
        when(permissions.getUserIdsWithAllPermissions(List.of(1L, 4L),
                "mes:pro-edhr-nonconformance-review:dispose")).thenReturn(Set.of(1L));
        var result = service.list();
        assertEquals(List.of(1L), result.stream().map(row -> row.getId()).toList());
        assertEquals("user1", result.get(0).getUsername());
        assertEquals(99L, result.get(0).getDeptId());
        verify(permissions).getUserIdsWithAllPermissions(List.of(1L, 4L),
                "mes:pro-edhr-nonconformance-review:dispose");
        verifyNoMoreInteractions(permissions);
    }
    @Test void permissionFailurePropagates() {
        when(users.selectListByStatus(0)).thenReturn(List.of(user(1L, 71L, 0)));
        when(permissions.getUserIdsWithAllPermissions(List.of(1L),
                "mes:pro-edhr-nonconformance-review:dispose")).thenThrow(new IllegalStateException("unavailable"));
        assertThrows(IllegalStateException.class, service::list);
    }
    private AdminUserDO user(Long id, Long tenant, int status) {
        var user = new AdminUserDO().setId(id).setStatus(status).setUsername("user" + id).setDeptId(99L);
        user.setTenantId(tenant);
        return user;
    }
}
