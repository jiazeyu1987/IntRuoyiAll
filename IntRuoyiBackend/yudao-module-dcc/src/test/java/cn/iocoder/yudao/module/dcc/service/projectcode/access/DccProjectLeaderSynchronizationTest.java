package cn.iocoder.yudao.module.dcc.service.projectcode.access;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.DccProjectAttributesController;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.access.DccProjectAccessRuleSaveReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.module.dcc.dal.mysql.projectcode.*;
import cn.iocoder.yudao.module.dcc.service.projectcode.attributes.*;
import cn.iocoder.yudao.module.dcc.service.projectcode.folder.*;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import cn.iocoder.yudao.module.system.api.permission.*;
import cn.iocoder.yudao.module.system.api.dept.*;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.*;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@Import({DccProjectAccessServiceImpl.class, DccProjectAttributesController.class,
        DccProjectAttributesService.class, DccProjectLeaderService.class, DccProjectConfigurationAuditService.class})
class DccProjectLeaderSynchronizationTest extends BaseDbUnitTest {
    @Resource DccProjectAccessService access;
    @Resource DccProjectAttributesController controller;
    @Resource DccProjectCodeMapper projects;
    @Resource DccProjectLeaderService leaders;
    @Resource DccProjectAccessRuleMapper rules;
    @MockitoBean AdminUserApi users;
    @MockitoBean PermissionApi permissions;
    @MockitoBean DeptApi departments;
    @MockitoBean PostApi posts;
    @MockitoBean RoleApi roles;
    @MockitoBean GxpAuditService audit;
    @MockitoBean DccFolderTemplateService folders;
    @MockitoBean DccProjectFilePlacementService placement;
    Long id;
    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(new LoginUser().setId(7L), null, List.of()));
        when(users.getUser(7L)).thenReturn(new AdminUserRespDTO().setId(7L).setTenantId(1L).setStatus(0).setNickname("原负责人"));
        when(users.getUser(8L)).thenReturn(new AdminUserRespDTO().setId(8L).setTenantId(1L).setStatus(0).setNickname("新负责人"));
        when(permissions.hasAnyRoles(eq(7L), any(String[].class))).thenReturn(true);
        var project = DccProjectCodeDO.builder().projectCode("SYNC").projectName("负责人同步").status("ENABLE").build();
        project.setTenantId(1L); projects.insert(project); id=project.getId();
        access.replaceProjectAccessRules(id,List.of(grant(7L,"OWNER"),grant(8L,"EDIT"),grant(9L,"VIEW")));
    }
    @AfterEach void clear() { TenantContextHolder.clear(); SecurityContextHolder.clearContext(); }
    DccProjectAccessRuleSaveReqVO grant(Long user, String level) {
        var rule=new DccProjectAccessRuleSaveReqVO(); rule.setSubjectType("USER"); rule.setSubjectId(user);
        rule.setAccessLevel(level); rule.setActive(true); rule.setChangeReason("负责人同步验证"); return rule;
    }
    DccProjectAttributesController.Configuration input() {
        return new DccProjectAttributesController.Configuration(8L,
                new DccProjectAttributes(List.of("FDA"),null,"Y","N","N",null),"更换负责人",
                controller.configuration(id).getData().configurationToken());
    }
    @Test void bothEntrancesPersistTheSameLeader() {
        assertEquals(7L, projects.selectById(id).getProjectLeaderUserId());
        assertEquals("原负责人", projects.selectById(id).getProjectLeader());
        controller.configure(id,input());
        assertEquals(8L,projects.selectById(id).getProjectLeaderUserId());
        assertEquals("新负责人",projects.selectById(id).getProjectLeader());
        assertDoesNotThrow(() -> leaders.assertProjectLeader(8L,id));
        assertThrows(RuntimeException.class, () -> leaders.assertProjectLeader(7L,id));
        var saved=rules.selectListByProjectCodeId(id);
        assertEquals(2,saved.size());
        assertEquals(8L,saved.stream().filter(r -> "OWNER".equals(r.getAccessLevel())).findFirst().orElseThrow().getSubjectId());
        assertTrue(saved.stream().anyMatch(r -> r.getSubjectId().equals(9L) && "VIEW".equals(r.getAccessLevel())));
    }
    @Test void ordinaryOwnerCannotTransferOwnershipThroughMetadataEditing() {
        when(permissions.hasAnyRoles(eq(7L), any(String[].class))).thenReturn(false);
        assertThrows(RuntimeException.class, () -> controller.configure(id,input()));
        assertEquals(7L,projects.selectById(id).getProjectLeaderUserId());
        assertEquals(7L,rules.selectListByProjectCodeId(id).stream().filter(r -> "OWNER".equals(r.getAccessLevel())).findFirst().orElseThrow().getSubjectId());
    }
    @Test void auditFailureRollsBackLeaderAndOwnerTogether() {
        doThrow(new IllegalStateException("审计写入失败")).when(audit).append(any());
        assertThrows(RuntimeException.class, () -> controller.configure(id,input()));
        assertEquals(7L,projects.selectById(id).getProjectLeaderUserId());
        assertEquals(3,rules.selectListByProjectCodeId(id).size());
        assertEquals(7L,rules.selectListByProjectCodeId(id).stream().filter(r -> "OWNER".equals(r.getAccessLevel())).findFirst().orElseThrow().getSubjectId());
    }
}
