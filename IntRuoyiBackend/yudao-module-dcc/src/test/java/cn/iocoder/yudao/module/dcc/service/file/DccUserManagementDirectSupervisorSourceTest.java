package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class DccUserManagementDirectSupervisorSourceTest extends DccNativeSupervisorSourceTest {
    DccUserManagementDirectSupervisorSource producer;
    DeptApi departments;
    DeptRespDTO department;
    @BeforeEach void departmentSource(TestInfo info) {
        if(info.getTestMethod().orElseThrow().getDeclaringClass()!=DccUserManagementDirectSupervisorSourceTest.class)return;
        producer=new DccUserManagementDirectSupervisorSource();departments=mock(DeptApi.class);
        department=new DeptRespDTO().setId(51L).setStatus(0).setName("Group").setLeaderUserId(88L);
        when(departments.getDept(51L)).thenAnswer(c->department);
        when(users.getUser(99L)).thenReturn(new AdminUserRespDTO().setId(99L).setDeptId(51L).setTenantId(1L)
                .setStatus(0).setPostIds(Set.of(10L)).setUsername("initiator"));
        ReflectionTestUtils.setField(producer,"adminUserApi",users);ReflectionTestUtils.setField(producer,"deptApi",departments);
        when(providers.getIfAvailable()).thenReturn(producer);
    }
    DccDirectSupervisorSource.Context context(String type) {return new DccDirectSupervisorSource.Context(1L,99L,null,5L,type);}
    @ParameterizedTest @ValueSource(strings={"UPLOAD","REVISION","OBSOLETE"})
    void usesOnlyTheInitiatingGroupsConfiguredLeader(String type) {
        var source=producer.require(context(type));
        assertEquals(88L,source.supervisorUserId());assertEquals("SYSTEM_DEPARTMENT_LEADER",source.sourceSystem());
        assertEquals("SYSTEM_DEPARTMENT_LEADER:1:51",source.sourceIdentity());
        verify(users,never()).getDirectSupervisorRelation(any());verify(departments,never()).requireSupervisor(any(),any());
    }
    @ParameterizedTest @ValueSource(strings={"NEW","REVISION"})
    void leaderInitiatingStillCreatesTheMandatoryIndependentFirstStage(String action) {
        department.setLeaderUserId(99L);
        var source=resolver.resolvePublicNative(raw,99L,action,null,5L,"self-review","definition","a".repeat(64),List.of(51L));
        assertEquals(List.of("SUPERVISOR_REVIEW","MATRIX_REVIEW","MATRIX_APPROVAL","DOC_CONTROL_REVIEW"),
                source.route().nodes().stream().map(n->n.stageCode()).toList());
        assertEquals(List.of(99L),source.route().nodes().get(0).resolvedUserIds());
        resolver.requireNativeExpectation(source,source.sourceDigest(),source.sourceToken());
    }
    @ParameterizedTest @ValueSource(strings={"NO_DEPARTMENT","MISSING_DEPARTMENT","DISABLED_DEPARTMENT","NO_LEADER","MISSING_LEADER","DISABLED_LEADER","FOREIGN_LEADER"})
    void incompleteDepartmentFactsCannotGuessAParentLeaderOrPersonalSupervisor(String invalid) {
        switch(invalid) {
            case "NO_DEPARTMENT"->users.getUser(99L).setDeptId(null);
            case "MISSING_DEPARTMENT"->when(departments.getDept(51L)).thenReturn(null);
            case "DISABLED_DEPARTMENT"->department.setStatus(1);
            case "NO_LEADER"->department.setLeaderUserId(null);
            case "MISSING_LEADER"->when(users.getUser(88L)).thenReturn(null);
            case "DISABLED_LEADER"->when(users.getUser(88L)).thenReturn(new AdminUserRespDTO().setId(88L).setTenantId(1L).setStatus(1));
            case "FOREIGN_LEADER"->when(users.getUser(88L)).thenReturn(new AdminUserRespDTO().setId(88L).setTenantId(2L).setStatus(0));
        }
        assertThrows(DccUserManagementDirectSupervisorSource.RelationUnavailableException.class,()->producer.require(context("UPLOAD")));
        verify(users,never()).getDirectSupervisorRelation(any());verify(departments,never()).requireSupervisor(any(),any());
    }
    @Test void changedDepartmentLeaderInvalidatesThePreviewProof() {
        var first=resolver.resolvePublicNative(raw,99L,"NEW",null,5L,"changed-leader","definition","a".repeat(64),List.of(51L));
        department.setLeaderUserId(89L);
        var changed=resolver.resolvePublicNative(raw,99L,"NEW",null,5L,"changed-leader","definition","a".repeat(64),List.of(51L));
        assertNotEquals(first.sourceDigest(),changed.sourceDigest());
        assertThrows(IllegalArgumentException.class,()->resolver.requireNativeExpectation(changed,first.sourceDigest(),first.sourceToken()));
        assertEquals(first.proof().payload(),tokens.verifyRecordedNativeSupervisor(first.sourceDigest(),first.sourceToken()));
    }
    @Test void technicalDepartmentReadFailureIsPropagated() {
        var failure=new IllegalStateException("Directory unavailable");when(departments.getDept(51L)).thenThrow(failure);
        assertSame(failure,assertThrows(IllegalStateException.class,()->producer.require(context("UPLOAD"))));
    }
    @Test void foreignTenantContextNeverReadsTheDirectory() {
        assertThrows(IllegalArgumentException.class,()->producer.require(new DccDirectSupervisorSource.Context(2L,99L,null,5L,"UPLOAD")));
        verifyNoInteractions(departments);
    }
}
