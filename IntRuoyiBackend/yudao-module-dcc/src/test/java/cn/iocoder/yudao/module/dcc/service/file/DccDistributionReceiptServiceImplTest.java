package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.controller.admin.file.vo.*;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.*;
import org.junit.jupiter.api.*;
import org.mockito.*;
import java.time.LocalDateTime;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DccDistributionReceiptServiceImplTest extends BaseMockitoUnitTest {
    @Mock DccControlledFileMapper controlledFileMapper;
    @Mock DccControlledFileDistributionMapper distributionMapper;
    @Mock DccControlledFileDistributionRecipientMapper distributionRecipientMapper;
    @Mock DccSignatureVerificationService signatureVerificationService;
    @Mock DccControlledFileSignatureBindingService signatureBindingService;
    @Mock cn.iocoder.yudao.module.system.api.dept.DeptApi deptApi;
    @Mock cn.iocoder.yudao.module.system.api.user.AdminUserApi adminUserApi;
    @Mock DccControlledFileMessageJobMapper messageJobMapper;
    @InjectMocks DccDistributionReceiptServiceImpl service;
    DccControlledFileDistributionDO distribution;
    DccControlledFileDistributionRecipientDO recipient;
    DccControlledFileDistributionRecipientAckReqVO request;
    @BeforeEach void fixture() {
        TenantContextHolder.setTenantId(1L);
        var now=LocalDateTime.of(2026,10,11,9,0);
        var file=DccControlledFileDO.builder().id(42L).versionNo("B/1").status("ACTIVE")
                .controlledTime(now).activatedTime(now).distributedTime(now).build();file.setTenantId(1L);
        distribution=DccControlledFileDistributionDO.builder().id(51L).controlledFileId(42L)
                .distributionMedium("PUBLIC_FOLDER").status("SENT").build();
        recipient=DccControlledFileDistributionRecipientDO.builder().id(71L).distributionId(51L).userId(99L)
                .recipientRole("SIGNER").readAt(now).build();
        request=new DccControlledFileDistributionRecipientAckReqVO();request.setPassword("test-value");request.setComment("收到");
        lenient().when(controlledFileMapper.selectByIdAndTenantForUpdate(1L,42L)).thenReturn(file);
        lenient().when(distributionMapper.selectByIdAndTenantForUpdate(1L,51L)).thenReturn(distribution);
        lenient().when(distributionRecipientMapper.selectByIdAndTenantForUpdate(1L,71L)).thenReturn(recipient);
    }
    @AfterEach void clear(){TenantContextHolder.clear();}
    @Test void nonRecipientCannotSign() {
        recipient.setUserId(100L);
        assertThrows(RuntimeException.class,()->service.acknowledgeElectronicDistribution(99L,42L,51L,71L,request));
        verifyNoInteractions(signatureVerificationService);
    }
    @Test void paperReceiptCannotBecomeElectronicReceipt() {
        distribution.setDistributionMedium("PAPER");
        assertThrows(RuntimeException.class,()->service.acknowledgeElectronicDistribution(99L,42L,51L,71L,request));
        verifyNoInteractions(signatureVerificationService);
    }
    @Test void acknowledgedReplayDoesNotWriteNewSignatureOrChangeOriginalTimes() {
        var original=LocalDateTime.of(2026,10,11,9,0);recipient.setAcknowledgedAt(original);
        var error = assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.acknowledgeElectronicDistribution(99L,42L,51L,71L,request));
        assertEquals(cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_DISTRIBUTION_ALREADY_ACKNOWLEDGED.getCode(), error.getCode());
        verifyNoInteractions(signatureVerificationService);
        verify(distributionRecipientMapper,never()).updateById(any(DccControlledFileDistributionRecipientDO.class));
        assertEquals(original,recipient.getAcknowledgedAt());
    }
    @Test void recipientCannotCreateAdditionalAudience() {
        var add=new DccControlledFileDistributionRecipientSignReqVO();
        add.setUserIds(java.util.List.of(120L));add.setComment("转发");
        assertThrows(RuntimeException.class,()->service.createDistributionRecipientSign(99L,42L,51L,71L,add));
        verifyNoInteractions(signatureVerificationService);
        verify(distributionRecipientMapper,never()).insert(any(DccControlledFileDistributionRecipientDO.class));
    }
    @Test void leaderDirectoryUsesExactTaskDepartmentWithoutMenuDataScope() {
        distribution.setDepartmentId(61L);
        recipient.setRecipientRole("DEPARTMENT_LEADER"); recipient.setMessageJobId(81L);
        var file = DccControlledFileDO.builder().id(42L).versionNo("B/1").status("ACTIVE")
                .controlledTime(LocalDateTime.now()).activatedTime(LocalDateTime.now()).distributedTime(LocalDateTime.now()).build();
        file.setTenantId(1L);
        when(controlledFileMapper.selectById(42L)).thenReturn(file);
        when(distributionMapper.selectById(51L)).thenReturn(distribution);
        when(distributionRecipientMapper.selectById(71L)).thenReturn(recipient);
        var dept = new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO();
        dept.setId(61L); dept.setLeaderUserId(99L); dept.setStatus(0); dept.setName("研发部");
        when(deptApi.getDept(61L)).thenAnswer(call -> {
            assertFalse(cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder.get().enable());
            assertEquals(1L,TenantContextHolder.getRequiredTenantId()); return dept;
        });
        when(messageJobMapper.selectById(81L)).thenReturn(DccControlledFileMessageJobDO.builder()
                .businessId(51L).recipientUserId(99L).status("SENT").sentAt(LocalDateTime.now()).build());
        var team = new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO();
        team.setId(62L); team.setParentId(61L); team.setName("导丝组"); team.setStatus(0);
        var external = new cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO();
        external.setId(63L); external.setParentId(999L); external.setName("其他部门"); external.setStatus(0);
        when(deptApi.getChildDeptList(61L)).thenReturn(java.util.List.of(team));
        var user = new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();
        user.setId(120L); user.setDeptId(61L); user.setTenantId(1L); user.setStatus(0); user.setNickname("签收人");
        var teamUser = new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();
        teamUser.setId(121L); teamUser.setDeptId(62L); teamUser.setTenantId(1L); teamUser.setStatus(0); teamUser.setNickname("小组员工");
        var outsideUser = new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO();
        outsideUser.setId(122L); outsideUser.setDeptId(63L); outsideUser.setTenantId(1L); outsideUser.setStatus(0); outsideUser.setNickname("外部门员工");
        when(adminUserApi.getUserListByDeptIds(java.util.Set.of(61L, 62L))).thenAnswer(call -> {
            assertFalse(cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder.get().enable());
            return java.util.List.of(user, teamUser, outsideUser);
        });
        var candidates = service.getAssignableRecipients(99L,42L,51L,71L);
        assertEquals(java.util.Set.of(120L, 121L), candidates.stream().map(DccWorkflowDistributionRecipientRespVO::id).collect(java.util.stream.Collectors.toSet()));
        assertEquals("研发部", candidates.stream().filter(item -> item.id().equals(120L)).findFirst().orElseThrow().departmentName());
        assertEquals("导丝组", candidates.stream().filter(item -> item.id().equals(121L)).findFirst().orElseThrow().departmentName());
        assertNull(cn.iocoder.yudao.framework.datapermission.core.aop.DataPermissionContextHolder.get());
        dept.setLeaderUserId(100L);
        assertThrows(RuntimeException.class,()->service.getAssignableRecipients(99L,42L,51L,71L));
    }
}
