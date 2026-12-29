package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.PostDO;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.RoleDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.dept.PostService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.permission.RoleService;
import cn.iocoder.yudao.module.system.service.user.AdminUserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesBatchRecordSignaturePersonnelSnapshotTest {
    private AdminUserService users;
    private DeptService departments;
    private PostService posts;
    private PermissionService permissions;
    private RoleService roles;
    private MesBatchRecordSignatureSubjectAdapter signing;
    private AdminUserDO user;

    @BeforeEach
    void setup() {
        TenantContextHolder.setTenantId(1L);
        users = mock(AdminUserService.class);
        departments = mock(DeptService.class);
        posts = mock(PostService.class);
        permissions = mock(PermissionService.class);
        roles = mock(RoleService.class);
        signing = new MesBatchRecordSignatureSubjectAdapter(users,
                new MesBatchRecordSignatureActorSnapshot(departments, posts, permissions, roles));
        user = new AdminUserDO();
        user.setId(7L);
        user.setUsername("signer-7");
        user.setNickname("签署人");
        user.setDeptId(8L);
        user.setPostIds(Set.of(9L));
        when(users.getUser(7L)).thenReturn(user);
        when(departments.getDept(8L)).thenReturn(new DeptDO().setName("签署时部门"));
        when(posts.getPostList(Set.of(9L))).thenReturn(List.of(new PostDO().setName("签署时岗位")));
        when(permissions.getUserRoleIdListByUserId(7L)).thenReturn(Set.of(10L));
        when(roles.getRoleList(Set.of(10L))).thenReturn(List.of(new RoleDO().setName("签署时角色")));
    }

    @AfterEach
    void cleanup() {
        TenantContextHolder.clear();
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUBMIT", "FORM_REVIEW", "FIELD_CHANGE", "REVIEW_APPROVE", "APPROVE", "REJECT", "ARCHIVE_SEAL", "RECORD_CHANGE_REQUEST"})
    void formalFormActionsCapturePersonnelWithoutChangingCanonicalBodyOrSubject(String action) {
        var command = command(900L, action);
        var frozen = signing.loadAndAuthorize(command);
        var read = new MesBatchRecordSignatureSubjectAdapter().loadAndAuthorize(command);
        assertEquals(read.canonicalContentJson(), frozen.canonicalContentJson());
        assertEquals(read.subjectId(), frozen.subjectId());
        assertEquals(read.subjectVersion(), frozen.subjectVersion());
        assertNull(read.afterContentJson());
        var personnel = JsonUtils.parseTree(frozen.afterContentJson()).path("personnelSnapshot");
        assertEquals("signer-7", personnel.path("actorUsernameSnapshot").asText());
        assertFalse(personnel.has("actorNicknameSnapshot"));
        assertFalse(personnel.has("authenticationMethod"));
        assertFalse(personnel.has("clientIpSnapshot"));
        assertFalse(personnel.has("userAgentSnapshot"));
        assertEquals(8L, personnel.path("actorDeptIdSnapshot").asLong());
        assertEquals("签署时部门", personnel.path("actorDeptNameSnapshot").asText());
        assertEquals("签署时岗位", personnel.path("actorPostNamesSnapshot").asText());
        assertEquals("签署时角色", personnel.path("actorRoleNamesSnapshot").asText());
        assertEquals("CAPTURED", personnel.path("snapshotStatus").asText());

        clearInvocations(users, departments, posts, permissions, roles);
        user.setUsername("changed-account");
        var bound = signing.bindServerSignedAt(command, frozen, LocalDateTime.of(2026, 12, 26, 10, 0));
        assertSame(frozen, bound);
        assertEquals(frozen.afterContentJson(), bound.afterContentJson());
        assertEquals("signer-7", JsonUtils.parseTree(bound.afterContentJson())
                .path("personnelSnapshot").path("actorUsernameSnapshot").asText());
        verifyNoInteractions(users, departments, posts, permissions, roles);
    }

    @Test
    void springSigningBeanUsesThePersonnelConstructor() {
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.registerBean(AdminUserService.class, () -> users);
            context.registerBean(MesBatchRecordSignatureActorSnapshot.class,
                    () -> new MesBatchRecordSignatureActorSnapshot(departments, posts, permissions, roles));
            context.registerBean(MesBatchRecordSignatureSubjectAdapter.class);
            context.refresh();
            var snapshot = context.getBean(MesBatchRecordSignatureSubjectAdapter.class)
                    .loadAndAuthorize(command(900L, "SUBMIT"));
            assertEquals("signer-7", JsonUtils.parseTree(snapshot.afterContentJson())
                    .path("personnelSnapshot").path("actorUsernameSnapshot").asText());
        }
    }

    @Test
    void absentOrganizationStaysAbsentAndDoesNotBlockSigning() {
        user.setDeptId(null);
        user.setPostIds(Set.of());
        when(permissions.getUserRoleIdListByUserId(7L)).thenReturn(Set.of());
        var snapshot = assertDoesNotThrow(() -> signing.loadAndAuthorize(command(900L, "SUBMIT")));
        var personnel = JsonUtils.parseTree(snapshot.afterContentJson()).path("personnelSnapshot");
        assertEquals("signer-7", personnel.path("actorUsernameSnapshot").asText());
        assertFalse(personnel.hasNonNull("actorDeptIdSnapshot"));
        assertFalse(personnel.hasNonNull("actorDeptNameSnapshot"));
        assertFalse(personnel.hasNonNull("actorPostNamesSnapshot"));
        assertFalse(personnel.hasNonNull("actorRoleNamesSnapshot"));
        assertEquals("CAPTURED_PARTIAL_ORG", personnel.path("snapshotStatus").asText());
        verifyNoInteractions(departments, posts, roles);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PRODUCTION_SUBMIT", "PQC_SUBMIT", "PQC_RELEASE", "MARKET_RELEASE"})
    void otherChainsRetainTheirExistingSubject(String action) {
        assertNull(signing.loadAndAuthorize(command(900L, action)).afterContentJson());
        verifyNoInteractions(users, departments, posts, permissions, roles);
    }

    @Test
    void zeroExecutionNeverBorrowsSystemPersonnelForProfileOrProcessEvidence() {
        assertNull(signing.loadAndAuthorize(command(0L, "FIELD_CHANGE")).afterContentJson());
        assertNull(signing.loadAndAuthorize(command(0L, "RECORD_CHANGE_REQUEST")).afterContentJson());
        verifyNoInteractions(users, departments, posts, permissions, roles);
    }

    private SignatureSubjectCommand command(Long executionId, String action) {
        String id = MesBatchRecordSignatureSubjectAdapter.encodeSubjectId(executionId, action,
                null, null, null, null, null, null, null, null, null, null, null, 3L, "head", "cells", null);
        return new SignatureSubjectCommand(7L, "MES", action, "MES_BATCH_RECORD", id,
                MesBatchRecordSignatureSubjectAdapter.subjectVersion(id), "签署意见");
    }
}
