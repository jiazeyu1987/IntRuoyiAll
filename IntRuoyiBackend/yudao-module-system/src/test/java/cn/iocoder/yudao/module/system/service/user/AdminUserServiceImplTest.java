package cn.iocoder.yudao.module.system.service.user;

import cn.hutool.core.util.RandomUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.ArrayUtils;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.infra.enums.config.PasswordMaxAgeConfig;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.profile.UserProfileUpdatePasswordReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.profile.UserProfileUpdateReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserDingTalkImportExcelVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserDingTalkImportRespVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserImportExcelVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserImportRespVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserLifecycleDeactivateReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserPageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserSaveReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.PostDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.UserPostDO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserPasswordHistoryDO;
import cn.iocoder.yudao.module.system.dal.mysql.dept.DeptMapper;
import cn.iocoder.yudao.module.system.dal.mysql.dept.UserPostMapper;
import cn.iocoder.yudao.module.system.dal.mysql.dept.PostMapper;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserPasswordHistoryMapper;
import cn.iocoder.yudao.module.system.enums.common.SexEnum;
import cn.iocoder.yudao.module.system.enums.user.UserLifecycleDocumentTypeEnum;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.dept.PostService;
import cn.iocoder.yudao.module.system.service.oauth2.OAuth2TokenService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.api.permission.dto.ApprovalAuthorityRevisionDTO;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static cn.hutool.core.util.RandomUtil.randomEle;
import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildBetweenTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.*;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.system.service.user.AdminUserServiceImpl.USER_INIT_PASSWORD_KEY;
import static java.util.Collections.singleton;
import static java.util.Collections.singletonList;
import static org.assertj.core.util.Lists.newArrayList;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@Import({AdminUserServiceImpl.class, org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration.class})
public class AdminUserServiceImplTest extends BaseDbUnitTest {
    @MockitoBean private cn.iocoder.yudao.module.system.service.dept.DeptSupervisorService supervisorService;

    private static final String TEST_INIT_PASSWORD = "Yudao@2026";

    @Resource
    private AdminUserServiceImpl userService;

    @Resource
    private AdminUserMapper userMapper;
    @Resource
    private AdminUserPasswordHistoryMapper passwordHistoryMapper;
    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private DeptMapper deptMapper;
    @Resource
    private UserPostMapper userPostMapper;
    @Resource
    private PostMapper postMapper;

    @MockitoBean
    private DeptService deptService;
    @MockitoBean
    private PostService postService;
    @MockitoBean
    private PermissionService permissionService;
    @MockitoBean
    private ApprovalAuthorityApi approvalAuthority;
    @MockitoBean
    private cn.iocoder.yudao.module.system.api.signature.UserSignatureAuthorizationApi signatureAuthorization;
    @MockitoBean
    private PasswordEncoder passwordEncoder;
    @MockitoBean
    private TenantService tenantService;
    @MockitoBean
    private FileApi fileApi;
    @MockitoBean
    private ConfigApi configApi;
    @MockitoBean
    private OAuth2TokenService oauth2TokenService;

    @BeforeEach
    public void before() {
        when(configApi.getConfigValueByKey(PasswordMaxAgeConfig.KEY)).thenReturn("90");
        // mock 初始化密码
        when(configApi.getConfigValueByKey(USER_INIT_PASSWORD_KEY)).thenReturn(TEST_INIT_PASSWORD);
        TenantContextHolder.setTenantId(1L);
        when(approvalAuthority.lockTenantApprovalAuthority(1L))
                .thenReturn(new ApprovalAuthorityRevisionDTO(1L, 1L));
    }

    @Test
    public void testImportLeaderWithoutHomeDepartment_usesTargetIdentityAndPreservesHierarchy() {
        mockImportedDepartmentWrites();
        when(passwordEncoder.encode(TEST_INIT_PASSWORD)).thenReturn("encoded-password");
        var row = UserImportExcelVO.builder().username("xujianhai").nickname("徐建海").status(0)
                .leaderDeptPaths("[\"瑛泰医疗 / 质量体系中心\",\"瑛泰医疗 / 质量体系中心 / QA\"]").build();
        var result = userService.importUserList(List.of(row), false);
        assertEquals(List.of("xujianhai"), result.getCreateUsernames());
        var user = userMapper.selectByUsername("xujianhai");
        assertNull(user.getDeptId());
        var departments = deptMapper.selectList();
        assertEquals(3, departments.size());
        var center = departments.stream().filter(d -> d.getName().equals("质量体系中心")).findFirst().orElseThrow();
        var qa = departments.stream().filter(d -> d.getName().equals("QA")).findFirst().orElseThrow();
        assertEquals(user.getId(), center.getLeaderUserId());
        assertEquals(user.getId(), qa.getLeaderUserId());
        assertEquals(center.getId(), qa.getParentId());
        verify(supervisorService).validateSupervisor(user.getId());
        verify(deptService, times(2)).updateDept(argThat(request -> request.isLeaderUserIdPresent()
                && user.getId().equals(request.getLeaderUserId())));
    }

    @Test
    public void testImportLeader_existingAccountRequiresUpdateAndRetainsPassword() {
        when(configApi.getConfigValueByKey(USER_INIT_PASSWORD_KEY)).thenReturn("Short@1");
        mockImportedDepartmentWrites();
        var existing = randomAdminUserDO(user -> {
            user.setUsername("xujianhai"); user.setCanonicalUsername("xujianhai"); user.setTenantId(1L);
            user.setDeptId(null); user.setPassword("original-password");
        });
        userMapper.insert(existing);
        var row = UserImportExcelVO.builder().username("xujianhai").nickname("徐建海").status(0)
                .leaderDeptPaths("[\"瑛泰医疗 / 质量体系中心\"]").build();
        var skipped = userService.importUserList(List.of(row), false);
        assertTrue(skipped.getFailureUsernames().containsKey("xujianhai"));
        verify(deptService, never()).createDept(any());
        verify(deptService, never()).updateDept(any());
        var updated = userService.importUserList(List.of(row), true);
        assertEquals(List.of("xujianhai"), updated.getUpdateUsernames());
        assertEquals("original-password", userMapper.selectById(existing.getId()).getPassword());
        assertEquals(existing.getId(), deptMapper.selectList().stream()
                .filter(d -> d.getName().equals("质量体系中心")).findFirst().orElseThrow().getLeaderUserId());
    }

    @Test
    public void testImportLeader_conflictingFileAndInvalidSupervisorDoNotLeavePartialWrites() {
        var first = UserImportExcelVO.builder().username("leader01").nickname("主管甲").status(0)
                .leaderDeptPaths("[\"公司 / 中心\"]").build();
        var second = UserImportExcelVO.builder().username("leader02").nickname("主管乙").status(0)
                .leaderDeptPaths("[\"公司 / 中心\"]").build();
        assertThrows(ServiceException.class, () -> userService.importUserList(List.of(first, second), false));
        assertTrue(userMapper.selectList().isEmpty());
        verify(deptService, never()).createDept(any());
        when(passwordEncoder.encode(TEST_INIT_PASSWORD)).thenReturn("encoded-password");
        doThrow(new IllegalStateException("invalid supervisor")).when(supervisorService).validateSupervisor(anyLong());
        assertThrows(IllegalStateException.class, () -> userService.importUserList(List.of(first), false));
        assertTrue(userMapper.selectList().isEmpty());
        assertTrue(deptMapper.selectList().isEmpty());
    }

    private void mockImportedDepartmentWrites() {
        when(deptService.createDept(any())).thenAnswer(invocation -> {
            var request = invocation.getArgument(0,
                    cn.iocoder.yudao.module.system.controller.admin.dept.vo.dept.DeptSaveReqVO.class);
            var dept = new DeptDO().setName(request.getName()).setParentId(request.getParentId())
                    .setSort(request.getSort()).setStatus(request.getStatus());
            deptMapper.insert(dept);
            return dept.getId();
        });
        doAnswer(invocation -> {
            var request = invocation.getArgument(0,
                    cn.iocoder.yudao.module.system.controller.admin.dept.vo.dept.DeptSaveReqVO.class);
            deptMapper.updateById(new DeptDO().setId(request.getId()).setLeaderUserId(request.getLeaderUserId()));
            return null;
        }).when(deptService).updateDept(any());
    }

    @Test
    public void testImportExportedUsers_restoresHierarchyAndNewUser() throws Exception {
        when(deptService.createDept(any())).thenAnswer(invocation -> {
            var request = invocation.getArgument(0,
                    cn.iocoder.yudao.module.system.controller.admin.dept.vo.dept.DeptSaveReqVO.class);
            DeptDO dept = new DeptDO().setName(request.getName()).setParentId(request.getParentId())
                    .setStatus(request.getStatus()).setSort(request.getSort());
            deptMapper.insert(dept);
            return dept.getId();
        });
        when(passwordEncoder.encode(TEST_INIT_PASSWORD)).thenReturn("encoded-password");
        var output = new ByteArrayOutputStream();
        cn.idev.excel.FastExcelFactory.write(output).sheet("数据").doWrite(List.of(
                List.of("用户名称", "用户昵称", "部门名称", "部门路径"),
                List.of("xujianhai", "徐建海", "质量体系中心", "瑛泰医疗 / 质量体系中心"),
                List.of("operator02", "操作员", "质量体系中心", "瑛泰医疗 / 质量体系中心")));
        var controller = new cn.iocoder.yudao.module.system.controller.admin.user.UserController();
        ReflectionTestUtils.setField(controller, "userService", userService);
        var result = controller.importExcel(new org.springframework.mock.web.MockMultipartFile(
                "file", output.toByteArray()), false, null).getData();
        assertEquals(List.of("xujianhai", "operator02"), result.getCreateUsernames());
        assertTrue(result.getFailureUsernames().isEmpty());
        var departments = deptMapper.selectList();
        assertEquals(2, departments.size());
        var root = departments.stream().filter(d -> d.getParentId().equals(0L)).findFirst().orElseThrow();
        var leaf = departments.stream().filter(d -> d.getParentId().equals(root.getId())).findFirst().orElseThrow();
        assertEquals("瑛泰医疗", root.getName());
        assertEquals("质量体系中心", leaf.getName());
        assertEquals(leaf.getId(), userMapper.selectByUsername("xujianhai").getDeptId());
        assertEquals(leaf.getId(), userMapper.selectByUsername("operator02").getDeptId());
        verify(deptService, times(2)).createDept(any());
    }

    @Test
    public void testImportExportedUsers_persistsTargetDepartmentAndHonorsUpdateSupport() throws Exception {
        var controller = new cn.iocoder.yudao.module.system.controller.admin.user.UserController();
        ReflectionTestUtils.setField(controller, "userService", userService);
        ReflectionTestUtils.setField(controller, "deptService", deptService);
        DeptDO targetDept = new DeptDO();
        targetDept.setId(80L);
        targetDept.setName("生产部");
        when(deptService.getDeptList(any(cn.iocoder.yudao.module.system.controller.admin.dept.vo.dept.DeptListReqVO.class)))
                .thenReturn(List.of(targetDept));
        when(passwordEncoder.encode(TEST_INIT_PASSWORD)).thenReturn("encoded-password");
        var output = new java.io.ByteArrayOutputStream();
        cn.idev.excel.FastExcelFactory.write(output).sheet("数据").doWrite(List.of(
                List.of("用户名称", "用户昵称", "部门名称"),
                List.of("departmentuser01", "操作员", "生产部")));
        var file = new org.springframework.mock.web.MockMultipartFile("file", output.toByteArray());

        var created = controller.importExcel(file, false, null).getData();
        assertEquals(List.of("departmentuser01"), created.getCreateUsernames());
        AdminUserDO stored = userMapper.selectByUsername("departmentuser01");
        assertEquals(80L, stored.getDeptId());
        assertEquals("操作员", stored.getNickname());
        // BaseDbUnitTest 未安装生产环境的租户插入拦截器，补齐本条测试记录的租户归属。
        stored.setTenantId(1L);
        userMapper.updateById(stored);

        targetDept.setId(81L);
        var rejected = controller.importExcel(file, false, null).getData();
        assertEquals(USER_USERNAME_EXISTS.getMsg(), rejected.getFailureUsernames().get("departmentuser01"));
        assertEquals(80L, userMapper.selectById(stored.getId()).getDeptId());

        var updated = controller.importExcel(file, true, null).getData();
        assertEquals(List.of("departmentuser01"), updated.getUpdateUsernames());
        assertEquals(81L, userMapper.selectById(stored.getId()).getDeptId());
        verify(deptService, atLeastOnce()).validateDeptList(argThat(ids -> ids.contains(81L)));
    }

    @Test
    public void testImportExportedUsers_createsMissingDepartmentOnceAndPersistsUsers() throws Exception {
        when(deptService.createDept(any())).thenAnswer(invocation -> {
            var request = invocation.getArgument(0,
                    cn.iocoder.yudao.module.system.controller.admin.dept.vo.dept.DeptSaveReqVO.class);
            DeptDO dept = new DeptDO().setName(request.getName()).setParentId(request.getParentId())
                    .setStatus(request.getStatus()).setSort(request.getSort());
            deptMapper.insert(dept);
            return dept.getId();
        });
        when(passwordEncoder.encode(TEST_INIT_PASSWORD)).thenReturn("encoded-password");
        var controller = new cn.iocoder.yudao.module.system.controller.admin.user.UserController();
        ReflectionTestUtils.setField(controller, "userService", userService);
        var result = controller.importExcel(exportedDepartmentFile(), false, null).getData();
        assertEquals(List.of("departmentuser01", "departmentuser02"), result.getCreateUsernames());
        assertTrue(result.getFailureUsernames().isEmpty());
        var departments = deptMapper.selectList();
        assertEquals(2, departments.size());
        var root = departments.stream().filter(d -> d.getParentId().equals(0L)).findFirst().orElseThrow();
        var dept = departments.stream().filter(d -> d.getParentId().equals(root.getId())).findFirst().orElseThrow();
        assertEquals("来料检IQC", dept.getName());
        assertEquals(root.getId(), dept.getParentId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), dept.getStatus());
        assertEquals(dept.getId(), userMapper.selectByUsername("departmentuser01").getDeptId());
        assertEquals(dept.getId(), userMapper.selectByUsername("departmentuser02").getDeptId());
        verify(deptService, times(2)).createDept(any());
    }

    @Test
    public void testImportExportedUsers_creationFailureRollsBackDepartmentsAndUsers() {
        when(deptService.createDept(any())).thenAnswer(invocation -> {
            DeptDO dept = new DeptDO().setName("来料检IQC").setParentId(0L).setSort(0).setStatus(0);
            deptMapper.insert(dept);
            return dept.getId();
        });
        when(passwordEncoder.encode(TEST_INIT_PASSWORD)).thenThrow(new IllegalStateException("encode failed"));
        var controller = new cn.iocoder.yudao.module.system.controller.admin.user.UserController();
        ReflectionTestUtils.setField(controller, "userService", userService);
        assertThrows(IllegalStateException.class, () -> controller.importExcel(exportedDepartmentFile(), false, null));
        assertTrue(deptMapper.selectList().isEmpty());
        assertTrue(userMapper.selectList().isEmpty());
    }

    @Test
    public void testImportExportedUsers_ambiguousDepartmentsRejectBeforeWrites() {
        when(deptService.getDeptList(any(cn.iocoder.yudao.module.system.controller.admin.dept.vo.dept.DeptListReqVO.class)))
                .thenReturn(List.of(new DeptDO().setId(80L).setName("来料检IQC"),
                        new DeptDO().setId(81L).setName("来料检IQC")));
        var controller = new cn.iocoder.yudao.module.system.controller.admin.user.UserController();
        ReflectionTestUtils.setField(controller, "userService", userService);
        var error = assertThrows(ServiceException.class,
                () -> controller.importExcel(flatDepartmentFile(), false, null));
        assertTrue(error.getMessage().contains("存在重名"));
        verify(deptService, never()).createDept(any());
        assertTrue(userMapper.selectList().isEmpty());
    }

    @Test
    public void testImportExportedUsers_skippedExistingAccountDoesNotCreateDepartment() throws Exception {
        AdminUserDO existing = randomAdminUserDO(user -> {
            user.setUsername("departmentuser01");
            user.setCanonicalUsername("departmentuser01");
            user.setTenantId(1L);
        });
        userMapper.insert(existing);
        var row = UserImportExcelVO.builder().username("departmentuser01").nickname("操作员")
                .deptName("新部门").deptPath("瑛泰医疗 / 新部门").build();
        var result = userService.importUserList(List.of(row), false);
        assertEquals(USER_USERNAME_EXISTS.getMsg(), result.getFailureUsernames().get("departmentuser01"));
        verify(deptService, never()).createDept(any());
        assertEquals(existing.getDeptId(), userMapper.selectById(existing.getId()).getDeptId());
    }

    @Test
    public void testImportExportedUsers_missingPathRejectsBeforeCreatingFlatDepartments() {
        var controller = new cn.iocoder.yudao.module.system.controller.admin.user.UserController();
        ReflectionTestUtils.setField(controller, "userService", userService);
        var error = assertThrows(ServiceException.class, () -> controller.importExcel(flatDepartmentFile(), false, null));
        assertTrue(error.getMessage().contains("缺少部门路径"));
        verify(deptService, never()).createDept(any());
        assertTrue(userMapper.selectList().isEmpty());
    }

    private org.springframework.mock.web.MockMultipartFile flatDepartmentFile() {
        var output = new ByteArrayOutputStream();
        cn.idev.excel.FastExcelFactory.write(output).sheet("数据").doWrite(List.of(
                List.of("用户名称", "用户昵称", "部门名称"),
                List.of("departmentuser01", "操作员甲", "来料检IQC")));
        return new org.springframework.mock.web.MockMultipartFile("file", output.toByteArray());
    }

    private org.springframework.mock.web.MockMultipartFile exportedDepartmentFile() {
        var output = new ByteArrayOutputStream();
        cn.idev.excel.FastExcelFactory.write(output).sheet("数据").doWrite(List.of(
                List.of("用户名称", "用户昵称", "部门名称", "用户编号", "部门路径"),
                List.of("departmentuser01", "操作员甲", "来料检IQC", "9908100250", "瑛泰医疗 / 来料检IQC"),
                List.of("departmentuser02", "操作员乙", "来料检IQC", "9908100251", "瑛泰医疗 / 来料检IQC")));
        return new org.springframework.mock.web.MockMultipartFile("file", output.toByteArray());
    }

    @Test
    public void testCreatUser_success() {
        // 准备参数
        UserSaveReqVO reqVO = randomPojo(UserSaveReqVO.class, o -> {
            o.setSex(RandomUtil.randomEle(SexEnum.values()).getSex());
            o.setMobile(randomString());
            o.setPostIds(asSet(1L, 2L));
            o.setPassword("Create@2026");
        }).setId(null); // 避免 id 被赋值
        // mock 账户额度充足
        TenantDO tenant = randomPojo(TenantDO.class, o -> o.setAccountCount(1));
        doNothing().when(tenantService).handleTenantInfo(argThat(handler -> {
            handler.handle(tenant);
            return true;
        }));
        // mock deptService 的方法
        DeptDO dept = randomPojo(DeptDO.class, o -> {
            o.setId(reqVO.getDeptId());
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        when(deptService.getDept(eq(dept.getId()))).thenReturn(dept);
        // mock postService 的方法
        List<PostDO> posts = CollectionUtils.convertList(reqVO.getPostIds(), postId ->
                randomPojo(PostDO.class, o -> {
                    o.setId(postId);
                    o.setStatus(CommonStatusEnum.ENABLE.getStatus());
                }));
        when(postService.getPostList(eq(reqVO.getPostIds()), isNull())).thenReturn(posts);
        // mock passwordEncoder 的方法
        when(passwordEncoder.encode(eq(reqVO.getPassword()))).thenReturn("yudaoyuanma");

        // 调用
        Long userId = userService.createUser(reqVO);
        // 断言
        AdminUserDO user = userMapper.selectById(userId);
        assertPojoEquals(reqVO, user, "password", "id");
        assertEquals("yudaoyuanma", user.getPassword());
        assertNotNull(user.getPasswordUpdateTime());
        assertEquals("RESET_REQUIRED", user.getPasswordCredentialStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), user.getStatus());
        verify(signatureAuthorization).authorizeProvisionedUser(userId, "新建用户自动授予电子签名授权");
        // 断言关联岗位
        List<UserPostDO> userPosts = userPostMapper.selectListByUserId(user.getId());
        assertEquals(1L, userPosts.get(0).getPostId());
        assertEquals(2L, userPosts.get(1).getPostId());
    }

    @Test
    public void testCreatUser_max() {
        // 准备参数
        UserSaveReqVO reqVO = randomPojo(UserSaveReqVO.class);
        // mock 账户额度不足
        TenantDO tenant = randomPojo(TenantDO.class, o -> o.setAccountCount(-1));
        doNothing().when(tenantService).handleTenantInfo(argThat(handler -> {
            handler.handle(tenant);
            return true;
        }));

        // 调用，并断言异常
        assertServiceException(() -> userService.createUser(reqVO), USER_COUNT_MAX, -1);
    }

    @Test
    public void testCreateUser_genericAccountForbidden() {
        UserSaveReqVO reqVO = randomPojo(UserSaveReqVO.class, o -> {
            o.setUsername("admin01");
            o.setMobile(randomString());
            o.setPostIds(null);
            o.setPassword("Create@2026");
        }).setId(null);
        TenantDO tenant = randomPojo(TenantDO.class, o -> o.setAccountCount(1));
        doNothing().when(tenantService).handleTenantInfo(argThat(handler -> {
            handler.handle(tenant);
            return true;
        }));

        assertServiceException(() -> userService.createUser(reqVO), USER_GENERIC_ACCOUNT_FORBIDDEN, "admin01");
        assertNull(userMapper.selectByUsername("admin01"));
    }

    @Test
    public void testCreateUser_weakPassword() {
        UserSaveReqVO reqVO = randomPojo(UserSaveReqVO.class, o -> {
            o.setPassword("yuanma");
            o.setMobile(randomString());
            o.setPostIds(null);
        }).setId(null);
        TenantDO tenant = randomPojo(TenantDO.class, o -> o.setAccountCount(1));
        doNothing().when(tenantService).handleTenantInfo(argThat(handler -> {
            handler.handle(tenant);
            return true;
        }));
        DeptDO dept = randomPojo(DeptDO.class, o -> {
            o.setId(reqVO.getDeptId());
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        when(deptService.getDept(eq(dept.getId()))).thenReturn(dept);

        assertServiceException(() -> userService.createUser(reqVO), USER_PASSWORD_STRENGTH_INVALID);
    }

    @Test
    public void testUpdateUser_success() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO(o -> o.setPostIds(asSet(1L, 2L)));
        userMapper.insert(dbUser);
        userPostMapper.insert(new UserPostDO().setUserId(dbUser.getId()).setPostId(1L));
        UserPostDO retainedBinding = new UserPostDO().setUserId(dbUser.getId()).setPostId(2L);
        userPostMapper.insert(retainedBinding);
        retainedBinding = userPostMapper.selectById(retainedBinding.getId());
        for (long id : new long[]{1L, 2L, 3L}) {
            postMapper.insert(new PostDO().setId(id).setCode("um04-" + id).setName("岗位" + id)
                    .setSort(0).setStatus(CommonStatusEnum.ENABLE.getStatus()));
        }
        // 准备参数
        UserSaveReqVO reqVO = randomPojo(UserSaveReqVO.class, o -> {
            o.setId(dbUser.getId());
            o.setSex(RandomUtil.randomEle(SexEnum.values()).getSex());
            o.setMobile(randomString());
            o.setPostIds(asSet(2L, 3L));
        });
        // mock deptService 的方法
        DeptDO dept = randomPojo(DeptDO.class, o -> {
            o.setId(reqVO.getDeptId());
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        when(deptService.getDept(eq(dept.getId()))).thenReturn(dept);
        // mock postService 的方法
        List<PostDO> posts = CollectionUtils.convertList(reqVO.getPostIds(), postId ->
                randomPojo(PostDO.class, o -> {
                    o.setId(postId);
                    o.setStatus(CommonStatusEnum.ENABLE.getStatus());
                }));
        when(postService.getPostList(eq(reqVO.getPostIds()), isNull())).thenReturn(posts);

        // 调用
        userService.updateUser(reqVO);
        // 断言
        AdminUserDO user = userMapper.selectById(reqVO.getId());
        assertPojoEquals(reqVO, user, "password");
        // 断言关联岗位
        List<UserPostDO> userPosts = userPostMapper.selectListByUserId(user.getId());
        assertEquals(2L, userPosts.get(0).getPostId());
        assertEquals(3L, userPosts.get(1).getPostId());
        assertEquals(retainedBinding.getId(), userPosts.get(0).getId());
        assertEquals(retainedBinding.getCreateTime(), userPosts.get(0).getCreateTime());
        assertEquals(dbUser.getPassword(), user.getPassword());
    }

    @Test
    public void testUpdateUser_genericAccountForbidden() {
        AdminUserDO dbUser = randomAdminUserDO(o -> { o.setUsername("operator01"); o.setPostIds(Set.of()); });
        userMapper.insert(dbUser);
        UserSaveReqVO reqVO = randomPojo(UserSaveReqVO.class, o -> {
            o.setId(dbUser.getId());
            o.setUsername("test");
            o.setMobile(randomString());
            o.setPostIds(Set.of());
        });

        assertServiceException(() -> userService.updateUser(reqVO), USER_GENERIC_ACCOUNT_FORBIDDEN, "test");
        assertEquals("operator01", userMapper.selectById(dbUser.getId()).getUsername());
    }

    @Test
    public void testUpdateUserLogin() {
        // mock 数据
        AdminUserDO user = randomAdminUserDO(o -> o.setLoginDate(null));
        userMapper.insert(user);
        // 准备参数
        Long id = user.getId();
        String loginIp = randomString();

        // 调用
        userService.updateUserLogin(id, loginIp);
        // 断言
        AdminUserDO dbUser = userMapper.selectById(id);
        assertEquals(loginIp, dbUser.getLoginIp());
        assertNotNull(dbUser.getLoginDate());
    }

    @Test
    public void testRemainingLoginLockMinutes() {
        LocalDateTime start = LocalDateTime.of(2026, 1, 1, 12, 0);
        AdminUserDO user = new AdminUserDO().setLoginLocked(1).setLoginLockedTime(start);
        assertEquals(30, AdminUserServiceImpl.remainingLoginLockMinutes(user, start));
        assertEquals(1, AdminUserServiceImpl.remainingLoginLockMinutes(user, start.plusMinutes(29).plusSeconds(59)));
        assertEquals(0, AdminUserServiceImpl.remainingLoginLockMinutes(user, start.plusMinutes(30)));
    }

    @Test
    public void testRecordUserLoginFailure_lockOnFifthFailure() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setLoginFailureCount(4);
            o.setLoginFailureWindowStartTime(LocalDateTime.now().minusMinutes(5));
            o.setLoginLocked(0);
            o.setLoginLockedTime(null);
        });
        userMapper.insert(user);

        userService.recordUserLoginFailure(user.getId());

        AdminUserDO dbUser = userMapper.selectById(user.getId());
        assertEquals(5, dbUser.getLoginFailureCount());
        assertEquals(1, dbUser.getLoginLocked());
        assertNotNull(dbUser.getLoginLockedTime());
    }

    @Test
    public void testRecordUserLoginFailure_resetsExpiredWindow() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setLoginFailureCount(4);
            o.setLoginFailureWindowStartTime(LocalDateTime.now().minusMinutes(16));
            o.setLoginLocked(0);
            o.setLoginLockedTime(null);
        });
        userMapper.insert(user);

        userService.recordUserLoginFailure(user.getId());

        AdminUserDO dbUser = userMapper.selectById(user.getId());
        assertEquals(1, dbUser.getLoginFailureCount());
        assertEquals(0, dbUser.getLoginLocked());
        assertNotNull(dbUser.getLoginFailureWindowStartTime());
        assertNull(dbUser.getLoginLockedTime());
    }

    @Test
    public void testResetUserLoginFailure() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setLoginFailureCount(4);
            o.setLoginFailureWindowStartTime(LocalDateTime.now().minusMinutes(10));
            o.setLoginLocked(1);
            o.setLoginLockedTime(LocalDateTime.now().minusMinutes(10));
        });
        userMapper.insert(user);

        userService.resetUserLoginFailure(user.getId());

        AdminUserDO dbUser = userMapper.selectById(user.getId());
        assertEquals(0, dbUser.getLoginFailureCount());
        assertNull(dbUser.getLoginFailureWindowStartTime());
        assertEquals(0, dbUser.getLoginLocked());
        assertNull(dbUser.getLoginLockedTime());
    }

    @Test
    public void testResetUserLoginFailure_adminUnlockRequiresReason() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setLoginFailureCount(5);
            o.setLoginFailureWindowStartTime(LocalDateTime.now().minusMinutes(10));
            o.setLoginLocked(1);
            o.setLoginLockedTime(LocalDateTime.now().minusMinutes(10));
        });
        userMapper.insert(user);

        assertServiceException(() -> userService.resetUserLoginFailure(user.getId(), " "),
                USER_UNLOCK_REASON_REQUIRED);

        AdminUserDO dbUser = userMapper.selectById(user.getId());
        assertEquals(5, dbUser.getLoginFailureCount());
        assertEquals(1, dbUser.getLoginLocked());
    }

    @Test
    public void testResetUserLoginFailure_adminUnlockWithReason() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setLoginFailureCount(5);
            o.setLoginFailureWindowStartTime(LocalDateTime.now().minusMinutes(10));
            o.setLoginLocked(1);
            o.setLoginLockedTime(LocalDateTime.now().minusMinutes(10));
        });
        userMapper.insert(user);

        userService.resetUserLoginFailure(user.getId(), "线下核验确认本人误输密码");

        AdminUserDO dbUser = userMapper.selectById(user.getId());
        assertEquals(0, dbUser.getLoginFailureCount());
        assertNull(dbUser.getLoginFailureWindowStartTime());
        assertEquals(0, dbUser.getLoginLocked());
        assertNull(dbUser.getLoginLockedTime());
    }

    @Test
    public void testReauthenticateForSignature_badCredentialCountsFailure() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setPassword("encode:old");
            o.setSignatureCredentialType("PASSWORD");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setLoginFailureCount(0);
            o.setLoginLocked(0);
            o.setPasswordCredentialStatus("ACTIVE");
            o.setPasswordUpdateTime(LocalDateTime.now());
        });
        userMapper.insert(user);
        when(passwordEncoder.matches(eq("bad"), eq("encode:old"))).thenReturn(false);

        assertServiceException(() -> userService.reauthenticateForSignature(user.getId(), "bad"),
                ESIGN_IDENTITY_BAD_CREDENTIALS);

        AdminUserDO dbUser = userMapper.selectById(user.getId());
        assertEquals(1, dbUser.getLoginFailureCount());
        assertNotNull(dbUser.getLoginFailureWindowStartTime());
    }

    @Test
    public void testReauthenticateForSignature_successResetsFailures() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setPassword("encode:old");
            o.setSignatureCredentialType("PASSWORD");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setLoginFailureCount(2);
            o.setLoginFailureWindowStartTime(LocalDateTime.now().minusMinutes(5));
            o.setLoginLocked(0);
            o.setPasswordCredentialStatus("ACTIVE");
            o.setPasswordUpdateTime(LocalDateTime.now());
        });
        userMapper.insert(user);
        when(passwordEncoder.matches(eq("old"), eq("encode:old"))).thenReturn(true);

        AdminUserDO reauthenticated = userService.reauthenticateForSignature(user.getId(), "old");

        assertEquals(user.getId(), reauthenticated.getId());
        AdminUserDO dbUser = userMapper.selectById(user.getId());
        assertEquals(0, dbUser.getLoginFailureCount());
        assertNull(dbUser.getLoginFailureWindowStartTime());
        assertEquals(0, dbUser.getLoginLocked());
        assertNull(dbUser.getLoginLockedTime());
    }

    @Test
    public void testReauthenticateForSignature_activeLockRejected() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setPassword("encode:old");
            o.setSignatureCredentialType("PASSWORD");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setLoginLocked(1);
            o.setLoginLockedTime(LocalDateTime.now().minusMinutes(10));
            o.setPasswordCredentialStatus("ACTIVE");
            o.setPasswordUpdateTime(LocalDateTime.now());
        });
        userMapper.insert(user);

        assertServiceException(() -> userService.reauthenticateForSignature(user.getId(), "old"),
                ESIGN_IDENTITY_LOCKED);
        verify(passwordEncoder, never()).matches(anyString(), anyString());
    }

    @Test
    public void testReauthenticateForSignature_expiredLockAllowsRetry() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setPassword("encode:old");
            o.setSignatureCredentialType("PASSWORD");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setLoginFailureCount(5);
            o.setLoginFailureWindowStartTime(LocalDateTime.now().minusMinutes(40));
            o.setLoginLocked(1);
            o.setLoginLockedTime(LocalDateTime.now().minusMinutes(31));
            o.setPasswordCredentialStatus("ACTIVE");
            o.setPasswordUpdateTime(LocalDateTime.now());
        });
        userMapper.insert(user);
        when(passwordEncoder.matches(eq("old"), eq("encode:old"))).thenReturn(true);

        userService.reauthenticateForSignature(user.getId(), "old");

        AdminUserDO dbUser = userMapper.selectById(user.getId());
        assertEquals(0, dbUser.getLoginFailureCount());
        assertEquals(0, dbUser.getLoginLocked());
        assertNull(dbUser.getLoginLockedTime());
    }

    @Test
    public void testReauthenticateForSignature_changeRequiredRejected() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setPassword("encode:old");
            o.setSignatureCredentialType("PASSWORD");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setLoginLocked(0);
            o.setPasswordCredentialStatus("RESET_REQUIRED");
            o.setPasswordUpdateTime(LocalDateTime.now());
        });
        userMapper.insert(user);
        when(passwordEncoder.matches(eq("old"), eq("encode:old"))).thenReturn(true);

        assertServiceException(() -> userService.reauthenticateForSignature(user.getId(), "old"),
                ESIGN_CREDENTIAL_CHANGE_REQUIRED);
    }

    @Test
    public void testReauthenticateForSignature_expiredPasswordRejected() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setPassword("encode:old");
            o.setSignatureCredentialType("PASSWORD");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setLoginLocked(0);
            o.setPasswordCredentialStatus("ACTIVE");
            o.setPasswordUpdateTime(LocalDateTime.now().minusDays(90));
        });
        userMapper.insert(user);
        when(passwordEncoder.matches(eq("old"), eq("encode:old"))).thenReturn(true);

        assertServiceException(() -> userService.reauthenticateForSignature(user.getId(), "old"),
                ESIGN_CREDENTIAL_EXPIRED);
        when(configApi.getConfigValueByKey(PasswordMaxAgeConfig.KEY)).thenReturn("180");
        assertEquals(user.getId(), userService.reauthenticateForSignature(user.getId(), "old").getId());
    }

    @Test
    public void testReauthenticateForSignature_pinDoesNotLockOrRequirePasswordChange() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setPassword("encode:old"); o.setSignatureCredentialType("PIN"); o.setSignaturePinHash("encode:pin");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus()); o.setLoginLocked(1); o.setLoginLockedTime(LocalDateTime.now());
            o.setLoginFailureCount(5); o.setPasswordCredentialStatus("INITIAL"); o.setPasswordUpdateTime(null);
        });
        userMapper.insert(user);
        when(passwordEncoder.matches("000001","encode:pin")).thenReturn(true);
        for(int attempt=0;attempt<7;attempt++) assertServiceException(()->userService.reauthenticateForSignature(user.getId(),"123456"),ESIGN_IDENTITY_BAD_CREDENTIALS);
        assertEquals(user.getId(),userService.reauthenticateForSignature(user.getId(),"000001").getId());
        assertEquals(5,userMapper.selectById(user.getId()).getLoginFailureCount());
        assertEquals(1,userMapper.selectById(user.getId()).getLoginLocked());
        verify(passwordEncoder,never()).matches(anyString(),eq("encode:old"));
    }

    @Test
    public void testUpdateUserProfile_success() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO();
        userMapper.insert(dbUser);
        // 准备参数
        Long userId = dbUser.getId();
        UserProfileUpdateReqVO reqVO = randomPojo(UserProfileUpdateReqVO.class, o -> {
            o.setMobile(randomString());
            o.setSex(RandomUtil.randomEle(SexEnum.values()).getSex());
            o.setAvatar(randomURL());
        });

        // 调用
        userService.updateUserProfile(userId, reqVO);
        // 断言
        AdminUserDO user = userMapper.selectById(userId);
        assertPojoEquals(reqVO, user);
    }

    @Test
    public void testUpdateUserPassword_success() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO(o -> o.setPassword("encode:tudou")
                .setPasswordCredentialStatus("RESET_REQUIRED"));
        userMapper.insert(dbUser);
        // 准备参数
        Long userId = dbUser.getId();
        UserProfileUpdatePasswordReqVO reqVO = randomPojo(UserProfileUpdatePasswordReqVO.class, o -> {
            o.setOldPassword("tudou");
            o.setNewPassword("Yuanma@2026");
        });
        // mock 方法
        when(passwordEncoder.encode(anyString())).then(
                (Answer<String>) invocationOnMock -> "encode:" + invocationOnMock.getArgument(0));
        when(passwordEncoder.matches(eq(reqVO.getOldPassword()), eq(dbUser.getPassword()))).thenReturn(true);

        // 调用
        userService.updateUserPassword(userId, reqVO);
        // 断言
        AdminUserDO user = userMapper.selectById(userId);
        assertEquals("encode:Yuanma@2026", user.getPassword());
        assertEquals("ACTIVE", user.getPasswordCredentialStatus());
        assertNotNull(user.getPasswordUpdateTime());
        List<AdminUserPasswordHistoryDO> historyList = passwordHistoryMapper.selectLatestListByUserId(userId, 5);
        assertEquals(1, historyList.size());
        assertEquals("encode:tudou", historyList.get(0).getPasswordHash());
    }

    @Test
    public void testUpdateUserPassword_initialCredentialBecomesActive() {
        AdminUserDO dbUser = randomAdminUserDO(o -> o.setPassword("encode:initial")
                .setPasswordCredentialStatus("INITIAL"));
        userMapper.insert(dbUser);
        UserProfileUpdatePasswordReqVO reqVO = randomPojo(UserProfileUpdatePasswordReqVO.class, o -> {
            o.setOldPassword("initial");
            o.setNewPassword("Initial@2026");
        });
        when(passwordEncoder.matches(eq("initial"), eq(dbUser.getPassword()))).thenReturn(true);
        when(passwordEncoder.encode(eq("Initial@2026"))).thenReturn("encode:Initial@2026");

        userService.updateUserPassword(dbUser.getId(), reqVO);

        AdminUserDO updatedUser = userMapper.selectById(dbUser.getId());
        assertEquals("ACTIVE", updatedUser.getPasswordCredentialStatus());
        assertEquals("encode:Initial@2026", updatedUser.getPassword());
        assertEquals("encode:initial", passwordHistoryMapper
                .selectLatestListByUserId(dbUser.getId(), 5).get(0).getPasswordHash());
    }

    @Test
    public void testUpdateUserPassword_allowsCurrentPasswordReuse() {
        AdminUserDO dbUser = randomAdminUserDO(o -> o.setPassword("encode:Current@2026"));
        userMapper.insert(dbUser);
        UserProfileUpdatePasswordReqVO reqVO = randomPojo(UserProfileUpdatePasswordReqVO.class, o -> {
            o.setOldPassword("Current@2026");
            o.setNewPassword("Current@2026");
        });
        when(passwordEncoder.matches(eq("Current@2026"), eq(dbUser.getPassword()))).thenReturn(true);

        when(passwordEncoder.encode("Current@2026")).thenReturn("encode:Current@2026");
        userService.updateUserPassword(dbUser.getId(), reqVO);
        assertEquals("encode:Current@2026", userMapper.selectById(dbUser.getId()).getPassword());
        assertEquals("ACTIVE", userMapper.selectById(dbUser.getId()).getPasswordCredentialStatus());
        assertEquals(1, passwordHistoryMapper.selectLatestListByUserId(dbUser.getId(), 5).size());
        verify(oauth2TokenService).removeAccessToken(dbUser.getId(), UserTypeEnum.ADMIN.getValue());
    }

    @Test
    public void testUpdateUserPassword_allowsRecentHistoryReuse() {
        AdminUserDO dbUser = randomAdminUserDO(o -> o.setPassword("encode:current"));
        userMapper.insert(dbUser);
        AdminUserPasswordHistoryDO history = AdminUserPasswordHistoryDO.builder()
                .userId(dbUser.getId())
                .passwordHash("encode:old1")
                .changedAt(LocalDateTime.now().minusDays(1))
                .sourceType("SELF_CHANGE")
                .build();
        history.setTenantId(dbUser.getTenantId());
        passwordHistoryMapper.insert(history);
        UserProfileUpdatePasswordReqVO reqVO = randomPojo(UserProfileUpdatePasswordReqVO.class, o -> {
            o.setOldPassword("current");
            o.setNewPassword("Old@2026");
        });
        when(passwordEncoder.matches(eq("current"), eq(dbUser.getPassword()))).thenReturn(true);
        when(passwordEncoder.matches(eq("Old@2026"), eq(dbUser.getPassword()))).thenReturn(false);
        when(passwordEncoder.matches(eq("Old@2026"), eq("encode:old1"))).thenReturn(true);

        when(passwordEncoder.encode("Old@2026")).thenReturn("encode:old1");
        userService.updateUserPassword(dbUser.getId(), reqVO);
        assertEquals("encode:old1", userMapper.selectById(dbUser.getId()).getPassword());
        assertEquals("ACTIVE", userMapper.selectById(dbUser.getId()).getPasswordCredentialStatus());
        List<AdminUserPasswordHistoryDO> records = passwordHistoryMapper.selectLatestListByUserId(dbUser.getId(), 5);
        assertEquals(2, records.size());
        assertEquals("encode:current", records.get(0).getPasswordHash());
        verify(oauth2TokenService).removeAccessToken(dbUser.getId(), UserTypeEnum.ADMIN.getValue());
    }

    @Test
    public void testUpdateUserPassword_wrongOldPasswordDoesNotMutate() {
        AdminUserDO user = randomAdminUserDO(o -> o.setPassword("encode:current"));
        userMapper.insert(user);
        UserProfileUpdatePasswordReqVO request = new UserProfileUpdatePasswordReqVO()
                .setOldPassword("wrong").setNewPassword("Current@2026");
        assertServiceException(() -> userService.updateUserPassword(user.getId(), request), USER_PASSWORD_FAILED);
        assertEquals("encode:current", userMapper.selectById(user.getId()).getPassword());
        assertTrue(passwordHistoryMapper.selectLatestListByUserId(user.getId(), 5).isEmpty());
        verify(oauth2TokenService, never()).removeAccessToken(anyLong(), anyInt());
    }

    @Test
    public void testUpdateUserPassword_weakPassword() {
        AdminUserDO dbUser = randomAdminUserDO(o -> o.setPassword("encode:tudou"));
        userMapper.insert(dbUser);
        UserProfileUpdatePasswordReqVO reqVO = randomPojo(UserProfileUpdatePasswordReqVO.class, o -> {
            o.setOldPassword("tudou");
            o.setNewPassword("12345678");
        });
        when(passwordEncoder.matches(eq(reqVO.getOldPassword()), eq(dbUser.getPassword()))).thenReturn(true);

        assertServiceException(() -> userService.updateUserPassword(dbUser.getId(), reqVO),
                USER_PASSWORD_STRENGTH_INVALID);
    }

    @Test
    public void yintaiAdministratorCanUseOnlyTheApprovedAccountAndPassword() {
        TenantContextHolder.setTenantId(165L);
        AdminUserDO user = randomAdminUserDO(o -> o.setUsername("yintaigroupadmin"));
        user.setId(YintaiAdminAccountPolicy.ADMIN_USER_ID);
        user.setTenantId(165L);
        userMapper.insert(user);
        when(tenantService.getTenant(165L)).thenReturn(TenantDO.builder().id(165L)
                .name("瑛泰集团").contactUserId(user.getId()).build());
        assertDoesNotThrow(() -> userService.validateGenericAccountUsername(user, "admin"));
        assertServiceException(() -> userService.validateGenericAccountUsername(user, "admin1"),
                USER_GENERIC_ACCOUNT_FORBIDDEN, "admin1");
        assertServiceException(() -> userService.validateGenericAccountUsername(null, "admin"),
                USER_GENERIC_ACCOUNT_FORBIDDEN, "admin");
        assertServiceException(() -> userService.updateUserPassword(user.getId(), "admin123"),
                USER_PASSWORD_STRENGTH_INVALID);
        user.setUsername("admin");
        userMapper.updateById(user);
        assertServiceException(() -> userService.updateUserPassword(user.getId(), "admin123"),
                USER_PASSWORD_STRENGTH_INVALID);
        assertDoesNotThrow(() -> userService.validatePasswordStrength("Int@2025"));
    }

    @Test
    public void yintaiExceptionDoesNotApplyToOtherUsersTenantsOrUnverifiedIdentity() {
        AdminUserDO user = randomAdminUserDO(o -> o.setUsername("admin"));
        userMapper.insert(user);
        assertServiceException(() -> userService.updateUserPassword(user.getId(), "admin123"),
                USER_PASSWORD_STRENGTH_INVALID);
        TenantContextHolder.setTenantId(165L);
        user.setTenantId(165L);
        userMapper.updateById(user);
        when(tenantService.getTenant(165L)).thenReturn(TenantDO.builder().id(165L)
                .name("瑛泰集团").contactUserId(user.getId() + 1).build());
        assertServiceException(() -> userService.validateGenericAccountUsername(user, "admin"),
                USER_GENERIC_ACCOUNT_FORBIDDEN, "admin");
        assertServiceException(() -> userService.updateUserPassword(user.getId(), "admin123"),
                USER_PASSWORD_STRENGTH_INVALID);
        when(tenantService.getTenant(165L)).thenReturn(TenantDO.builder().id(165L)
                .name("其他公司").contactUserId(user.getId()).build());
        assertServiceException(() -> userService.updateUserPassword(user.getId(), "admin123"),
                USER_PASSWORD_STRENGTH_INVALID);
        when(tenantService.getTenant(165L)).thenReturn(null);
        assertServiceException(() -> userService.updateUserPassword(user.getId(), "admin123"),
                USER_PASSWORD_STRENGTH_INVALID);
    }

    @Test
    public void testUpdateUserPassword02_success() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO();
        userMapper.insert(dbUser);
        // 准备参数
        Long userId = dbUser.getId();
        String password = "Yudao@2026";
        // mock 方法
        when(passwordEncoder.encode(anyString())).then(
                (Answer<String>) invocationOnMock -> "encode:" + invocationOnMock.getArgument(0));

        // 调用
        userService.updateUserPassword(userId, password);
        // 断言
        AdminUserDO user = userMapper.selectById(userId);
        assertEquals("encode:" + password, user.getPassword());
        assertNotNull(user.getPasswordUpdateTime());
        assertEquals("RESET_REQUIRED", user.getPasswordCredentialStatus());
        List<AdminUserPasswordHistoryDO> historyList = passwordHistoryMapper.selectLatestListByUserId(userId, 5);
        assertEquals(1, historyList.size());
        assertEquals(dbUser.getPassword(), historyList.get(0).getPasswordHash());
    }

    @Test
    public void testUpdateUserPassword02_allowsCurrentPasswordReuse() {
        AdminUserDO dbUser = randomAdminUserDO(o -> o.setPassword("encode:current"));
        userMapper.insert(dbUser);
        String password = "Current@2026";
        when(passwordEncoder.matches(eq(password), eq(dbUser.getPassword()))).thenReturn(true);
        when(passwordEncoder.encode(eq(password))).thenReturn("encode:" + password);

        userService.updateUserPassword(dbUser.getId(), password);

        AdminUserDO user = userMapper.selectById(dbUser.getId());
        assertEquals("encode:" + password, user.getPassword());
    }

    @Test
    public void testUpdateUserPassword02_allowsRecentHistoryPasswordReuse() {
        AdminUserDO dbUser = randomAdminUserDO(o -> o.setPassword("encode:current"));
        userMapper.insert(dbUser);
        AdminUserPasswordHistoryDO history = AdminUserPasswordHistoryDO.builder()
                .userId(dbUser.getId())
                .passwordHash("encode:old1")
                .changedAt(LocalDateTime.now().minusDays(1))
                .sourceType("SELF_CHANGE")
                .build();
        history.setTenantId(dbUser.getTenantId());
        passwordHistoryMapper.insert(history);
        String password = "Old@2026";
        when(passwordEncoder.matches(eq(password), eq(dbUser.getPassword()))).thenReturn(false);
        when(passwordEncoder.matches(eq(password), eq("encode:old1"))).thenReturn(true);
        when(passwordEncoder.encode(eq(password))).thenReturn("encode:" + password);

        userService.updateUserPassword(dbUser.getId(), password);

        AdminUserDO user = userMapper.selectById(dbUser.getId());
        assertEquals("encode:" + password, user.getPassword());
    }

    @Test
    public void testUpdateUserPassword02_weakPassword() {
        AdminUserDO dbUser = randomAdminUserDO();
        userMapper.insert(dbUser);

        assertServiceException(() -> userService.updateUserPassword(dbUser.getId(), "yudao"),
                USER_PASSWORD_STRENGTH_INVALID);
    }

    @Test
    public void testPasswordReset_revokesTargetSessionsAndKeepsAccountBindings() {
        AdminUserDO before = randomAdminUserDO(o -> {
            o.setPassword("encoded-before");
            o.setLoginLocked(1);
            o.setLoginLockedTime(LocalDateTime.now());
            o.setStatus(CommonStatusEnum.DISABLE.getStatus());
            o.setPostIds(asSet(7L, 8L));
            o.setPasswordCredentialStatus("ACTIVE");
        });
        userMapper.insert(before);
        before = userMapper.selectById(before.getId());
        when(passwordEncoder.encode(anyString())).thenReturn("encoded-after");

        userService.updateUserPassword(before.getId(), "Changed@2026");

        verify(oauth2TokenService).removeAccessToken(before.getId(), UserTypeEnum.ADMIN.getValue());
        AdminUserDO after = userMapper.selectById(before.getId());
        assertEquals("RESET_REQUIRED", after.getPasswordCredentialStatus());
        assertEquals(before.getStatus(), after.getStatus());
        assertEquals(before.getLoginLocked(), after.getLoginLocked());
        assertEquals(before.getLoginLockedTime(), after.getLoginLockedTime());
        assertEquals(before.getDeptId(), after.getDeptId());
        assertEquals(before.getPostIds(), after.getPostIds());
    }

    @Test
    public void testSelfPasswordChange_revokesSessions() {
        AdminUserDO before = randomAdminUserDO(o -> o.setPassword("encoded-before"));
        userMapper.insert(before);
        when(passwordEncoder.matches("old-secret", before.getPassword())).thenReturn(true);
        when(passwordEncoder.encode("Changed@2026")).thenReturn("encoded-after");

        userService.updateUserPassword(before.getId(), new UserProfileUpdatePasswordReqVO()
                .setOldPassword("old-secret").setNewPassword("Changed@2026"));

        verify(oauth2TokenService).removeAccessToken(before.getId(), UserTypeEnum.ADMIN.getValue());
        assertEquals("ACTIVE", userMapper.selectById(before.getId()).getPasswordCredentialStatus());
    }

    @Test
    public void testPasswordMutation_revocationFailureRollsBackPasswordAndHistory() {
        assertTrue(org.springframework.aop.support.AopUtils.isAopProxy(userService),
                "Password mutation must be called through the real Spring transaction proxy");
        for (boolean selfChange : new boolean[]{false, true}) {
            AdminUserDO before = randomAdminUserDO(o -> {
                o.setPassword("encoded-before");
                o.setPasswordCredentialStatus("ACTIVE");
                o.setPasswordUpdateTime(LocalDateTime.now().minusDays(1).withNano(0));
            });
            userMapper.insert(before);
            when(passwordEncoder.encode("Changed@2026")).thenReturn("encoded-after");
            when(passwordEncoder.matches("old-secret", before.getPassword())).thenReturn(true);
            doThrow(new IllegalStateException("session cache deletion failed"))
                    .when(oauth2TokenService).removeAccessToken(before.getId(), UserTypeEnum.ADMIN.getValue());

            assertThrows(IllegalStateException.class, () -> {
                if (selfChange) {
                    userService.updateUserPassword(before.getId(), new UserProfileUpdatePasswordReqVO()
                            .setOldPassword("old-secret").setNewPassword("Changed@2026"));
                } else {
                    userService.updateUserPassword(before.getId(), "Changed@2026");
                }
            });

            AdminUserDO after = userMapper.selectById(before.getId());
            assertEquals(before.getPassword(), after.getPassword());
            assertEquals(before.getPasswordUpdateTime(), after.getPasswordUpdateTime());
            assertEquals(before.getPasswordCredentialStatus(), after.getPasswordCredentialStatus());
            assertTrue(passwordHistoryMapper.selectLatestListByUserId(before.getId(), 5).isEmpty());
        }
    }

    @Test
    public void testLockUserForSessionMutation_requiresWritableTransactionAndMatchingTenant() {
        AdminUserDO user = randomAdminUserDO();
        userMapper.insert(user);
        assertThrows(IllegalStateException.class,
                () -> userService.lockUserForSessionMutation(1L, user.getId()));

        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);
        readOnly.executeWithoutResult(status -> assertThrows(IllegalStateException.class,
                () -> userService.lockUserForSessionMutation(1L, user.getId())));

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThrows(IllegalStateException.class,
                    () -> userService.lockUserForSessionMutation(null, user.getId()));
            assertThrows(IllegalStateException.class,
                    () -> userService.lockUserForSessionMutation(2L, user.getId()));
            assertThrows(IllegalArgumentException.class,
                    () -> userService.lockUserForSessionMutation(1L, 0L));
            TenantContextHolder.clear();
            try {
                assertThrows(IllegalStateException.class,
                        () -> userService.lockUserForSessionMutation(1L, user.getId()));
            } finally {
                TenantContextHolder.setTenantId(1L);
            }
        });
    }

    @Test
    public void testLockUserForSessionMutation_allowsDisabledLockedUserAndRejectsDeletedOrOtherTenant() {
        AdminUserDO user = randomAdminUserDO(o -> {
            o.setStatus(CommonStatusEnum.DISABLE.getStatus());
            o.setLoginLocked(1);
            o.setLoginLockedTime(LocalDateTime.now());
        });
        userMapper.insert(user);
        AdminUserDO otherTenant = randomAdminUserDO(o -> o.setTenantId(2L));
        userMapper.insert(otherTenant);
        AdminUserDO deleted = randomAdminUserDO();
        userMapper.insert(deleted);
        userMapper.deleteById(deleted.getId());

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            AdminUserDO locked = userService.lockUserForSessionMutation(1L, user.getId());
            assertEquals(CommonStatusEnum.DISABLE.getStatus(), locked.getStatus());
            assertEquals(1, locked.getLoginLocked());
            assertServiceException(() -> userService.lockUserForSessionMutation(1L, otherTenant.getId()),
                    USER_NOT_EXISTS);
            assertServiceException(() -> userService.lockUserForSessionMutation(1L, deleted.getId()),
                    USER_NOT_EXISTS);
        });
    }

    @Test
    public void testUpdateUserStatus_revocationFailureRollsBackStatus() {
        AdminUserDO before = randomAdminUserDO(o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        userMapper.insert(before);
        doThrow(new IllegalStateException("session cache deletion failed"))
                .when(oauth2TokenService).removeAccessToken(before.getId(), UserTypeEnum.ADMIN.getValue());

        assertThrows(IllegalStateException.class,
                () -> userService.updateUserStatus(before.getId(), CommonStatusEnum.DISABLE.getStatus()));
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), userMapper.selectById(before.getId()).getStatus());
    }

    @Test
    public void testLifecycleDeactivation_revocationFailureRollsBackDocumentAndStatus() {
        AdminUserDO before = randomAdminUserDO(o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        userMapper.insert(before);
        doThrow(new IllegalStateException("session cache deletion failed"))
                .when(oauth2TokenService).removeAccessToken(before.getId(), UserTypeEnum.ADMIN.getValue());
        LocalDateTime effectiveTime = LocalDateTime.now().minusMinutes(1).withNano(0);

        assertThrows(IllegalStateException.class, () -> userService.recordUserLifecycleDeactivation(
                buildLifecycleDeactivateReqVO(before.getId(), UserLifecycleDocumentTypeEnum.RESIGNATION.getType(),
                        "UM05-ROLLBACK", effectiveTime.minusDays(1), effectiveTime)));

        AdminUserDO after = userMapper.selectById(before.getId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), after.getStatus());
        assertNull(after.getLifecycleDocumentType());
        assertNull(after.getLifecycleDocumentNo());
        assertNull(after.getLifecycleDeactivatedTime());
    }

    @Test
    public void testProcessDueLifecycleDeactivations_locksByIdAndUsesCurrentUser() {
        AdminUserMapper mapper = mock(AdminUserMapper.class);
        AdminUserServiceImpl service = new AdminUserServiceImpl();
        ReflectionTestUtils.setField(service, "userMapper", mapper);
        ReflectionTestUtils.setField(service, "oauth2TokenService", oauth2TokenService);
        ReflectionTestUtils.setField(service, "approvalAuthority", approvalAuthority);
        ReflectionTestUtils.setField(service, "supervisorService", supervisorService);
        LocalDateTime now = LocalDateTime.now().withNano(0);
        when(mapper.selectListByPendingLifecycleDeactivation(now, 20)).thenReturn(List.of(
                new AdminUserDO().setId(3L), new AdminUserDO().setId(2L), new AdminUserDO().setId(1L)));
        when(mapper.selectPermissionSubjectForUpdate(1L, 1L)).thenReturn(new AdminUserDO().setId(1L)
                .setLifecycleDeactivatedTime(now.minusMinutes(1)));
        when(mapper.selectPermissionSubjectForUpdate(1L, 2L)).thenReturn(new AdminUserDO().setId(2L)
                .setLifecycleDocumentType(UserLifecycleDocumentTypeEnum.TRANSFER.getType())
                .setLifecycleDocumentNo("UM05-RESCHEDULED").setLifecycleEffectiveTime(now.plusDays(1)));
        when(mapper.selectPermissionSubjectForUpdate(1L, 3L)).thenReturn(new AdminUserDO().setId(3L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setLifecycleDocumentType(UserLifecycleDocumentTypeEnum.RESIGNATION.getType())
                .setLifecycleDocumentNo("UM05-DUE").setLifecycleEffectiveTime(now.minusMinutes(1)));
        when(mapper.update(isNull(), any())).thenReturn(1);

        Integer count = new TransactionTemplate(transactionManager)
                .execute(status -> service.processDueLifecycleDeactivations(now, 20));

        assertEquals(1, count);
        var order = inOrder(mapper, approvalAuthority, oauth2TokenService);
        order.verify(mapper).selectListByPendingLifecycleDeactivation(now, 20);
        order.verify(mapper).selectPermissionSubjectForUpdate(1L, 1L);
        order.verify(mapper).selectPermissionSubjectForUpdate(1L, 2L);
        order.verify(mapper).selectPermissionSubjectForUpdate(1L, 3L);
        order.verify(approvalAuthority).lockTenantApprovalAuthority(1L);
        order.verify(mapper).update(isNull(), any());
        order.verify(oauth2TokenService).removeAccessToken(3L, UserTypeEnum.ADMIN.getValue());
        order.verify(approvalAuthority).incrementLockedAuthorityRevision(1L, 1L);
        verify(approvalAuthority, times(1)).incrementLockedAuthorityRevision(1L, 1L);
        verify(mapper, times(1)).update(isNull(), any());
        verify(supervisorService).releaseAssignments(List.of(3L), "离职/转岗定时生效：UM05-DUE");
        verify(oauth2TokenService, never()).removeAccessToken(1L, UserTypeEnum.ADMIN.getValue());
        verify(oauth2TokenService, never()).removeAccessToken(2L, UserTypeEnum.ADMIN.getValue());
    }

    @Test
    public void testUpdateUserStatus() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO();
        userMapper.insert(dbUser);
        // 准备参数
        Long userId = dbUser.getId();
        Integer status = randomCommonStatus();

        // 调用
        userService.updateUserStatus(userId, status);
        // 断言
        AdminUserDO user = userMapper.selectById(userId);
        assertEquals(status, user.getStatus());
    }

    @Test
    public void testRecordUserLifecycleDeactivation_dueResignationDisablesAtEffectiveTime() {
        AdminUserDO dbUser = randomAdminUserDO(o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        userMapper.insert(dbUser);
        LocalDateTime documentTime = LocalDateTime.of(2026, 8, 1, 9, 0);
        LocalDateTime effectiveTime = LocalDateTime.of(2026, 8, 15, 18, 0);
        UserLifecycleDeactivateReqVO reqVO = buildLifecycleDeactivateReqVO(dbUser.getId(),
                UserLifecycleDocumentTypeEnum.RESIGNATION.getType(), "LZ-20260815-001",
                documentTime, effectiveTime);

        userService.recordUserLifecycleDeactivation(reqVO);

        AdminUserDO user = userMapper.selectById(dbUser.getId());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), user.getStatus());
        assertEquals(UserLifecycleDocumentTypeEnum.RESIGNATION.getType(), user.getLifecycleDocumentType());
        assertEquals("LZ-20260815-001", user.getLifecycleDocumentNo());
        assertEquals(documentTime, user.getLifecycleDocumentTime());
        assertEquals(effectiveTime, user.getLifecycleEffectiveTime());
        assertEquals(effectiveTime, user.getLifecycleDeactivatedTime());
        verify(oauth2TokenService).removeAccessToken(dbUser.getId(), UserTypeEnum.ADMIN.getValue());
    }

    @Test
    public void testRecordUserLifecycleDeactivation_futureTransferProcessedByDueJob() {
        AdminUserDO dbUser = randomAdminUserDO(o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        userMapper.insert(dbUser);
        LocalDateTime documentTime = LocalDateTime.of(2098, 12, 1, 9, 0);
        LocalDateTime effectiveTime = LocalDateTime.of(2099, 1, 1, 8, 30);
        UserLifecycleDeactivateReqVO reqVO = buildLifecycleDeactivateReqVO(dbUser.getId(),
                UserLifecycleDocumentTypeEnum.TRANSFER.getType(), "ZG-20990101-001",
                documentTime, effectiveTime);

        userService.recordUserLifecycleDeactivation(reqVO);

        AdminUserDO pendingUser = userMapper.selectById(dbUser.getId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), pendingUser.getStatus());
        assertEquals(UserLifecycleDocumentTypeEnum.TRANSFER.getType(), pendingUser.getLifecycleDocumentType());
        assertEquals("ZG-20990101-001", pendingUser.getLifecycleDocumentNo());
        assertEquals(documentTime, pendingUser.getLifecycleDocumentTime());
        assertEquals(effectiveTime, pendingUser.getLifecycleEffectiveTime());
        assertNull(pendingUser.getLifecycleDeactivatedTime());
        verify(oauth2TokenService, never()).removeAccessToken(eq(dbUser.getId()), anyInt());

        int notDueCount = userService.processDueLifecycleDeactivations(effectiveTime.minusMinutes(1), 20);
        assertEquals(0, notDueCount);

        int dueCount = userService.processDueLifecycleDeactivations(effectiveTime, 20);
        assertEquals(1, dueCount);
        AdminUserDO deactivatedUser = userMapper.selectById(dbUser.getId());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), deactivatedUser.getStatus());
        assertEquals(effectiveTime, deactivatedUser.getLifecycleDeactivatedTime());
        verify(oauth2TokenService).removeAccessToken(dbUser.getId(), UserTypeEnum.ADMIN.getValue());
    }

    @Test
    public void testUpdateUserStatus_enableLifecycleDeactivatedUserForbidden() {
        LocalDateTime effectiveTime = LocalDateTime.of(2026, 8, 15, 18, 0);
        AdminUserDO dbUser = randomAdminUserDO(o -> {
            o.setStatus(CommonStatusEnum.DISABLE.getStatus());
            o.setLifecycleDocumentType(UserLifecycleDocumentTypeEnum.RESIGNATION.getType());
            o.setLifecycleDocumentNo("LZ-20260815-002");
            o.setLifecycleDocumentTime(LocalDateTime.of(2026, 8, 1, 9, 0));
            o.setLifecycleEffectiveTime(effectiveTime);
            o.setLifecycleDeactivatedTime(effectiveTime);
        });
        userMapper.insert(dbUser);

        assertServiceException(() -> userService.updateUserStatus(dbUser.getId(), CommonStatusEnum.ENABLE.getStatus()),
                USER_LIFECYCLE_DEACTIVATED_ENABLE_FORBIDDEN, "LZ-20260815-002");
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), userMapper.selectById(dbUser.getId()).getStatus());
    }

    @Test
    public void testDeleteUser_success(){
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO();
        userMapper.insert(dbUser);
        // 准备参数
        Long userId = dbUser.getId();

        // 调用数据
        userService.deleteUser(userId);
        // 校验结果
        assertNull(userMapper.selectById(userId));
        // 校验调用次数
        verify(permissionService, times(1)).processUserDeleted(eq(userId));
    }

    @Test
    public void testDeleteUserList_empty() {
        assertServiceException(() -> userService.deleteUserList(Collections.emptyList()),
                USER_DELETE_LIST_IS_EMPTY);
    }

    @Test
    public void testGetUserByUsername() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO();
        userMapper.insert(dbUser);
        // 准备参数
        String username = dbUser.getUsername();

        // 调用
        AdminUserDO user = userService.getUserByUsername(username);
        // 断言
        assertPojoEquals(dbUser, user);
    }

    @Test
    public void testGetUserByMobile() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO();
        userMapper.insert(dbUser);
        // 准备参数
        String mobile = dbUser.getMobile();

        // 调用
        AdminUserDO user = userService.getUserByMobile(mobile);
        // 断言
        assertPojoEquals(dbUser, user);
    }

    @Test
    public void testGetUserPage() {
        // mock 数据
        AdminUserDO dbUser = initGetUserPageData();
        // 准备参数
        UserPageReqVO reqVO = new UserPageReqVO();
        reqVO.setUsername("tu");
        reqVO.setMobile("1560");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setCreateTime(buildBetweenTime(2020, 12, 1, 2020, 12, 24));
        reqVO.setDeptId(1L); // 其中，1L 是 2L 的父部门
        // mock 方法
        List<DeptDO> deptList = newArrayList(randomPojo(DeptDO.class, o -> o.setId(2L)));
        when(deptService.getChildDeptList(eq(reqVO.getDeptId()))).thenReturn(deptList);

        // 调用
        PageResult<AdminUserDO> pageResult = userService.getUserPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(dbUser, pageResult.getList().get(0));
    }

    @Test
    public void testGetUserPage_prioritizesDeptLeaderOnFirstPage() {
        UserPageReqVO reqVO = new UserPageReqVO();
        reqVO.setDeptId(1L);
        reqVO.setPageNo(1);
        reqVO.setPageSize(1);

        when(deptService.getChildDeptList(eq(reqVO.getDeptId()))).thenReturn(Collections.emptyList());

        AdminUserDO earliestMember = randomAdminUserDO(o -> {
            o.setDeptId(1L);
            o.setUsername("member-earliest");
        });
        userMapper.insert(earliestMember);
        AdminUserDO deptLeader = randomAdminUserDO(o -> {
            o.setDeptId(1L);
            o.setUsername("dept-leader");
        });
        userMapper.insert(deptLeader);
        AdminUserDO latestMember = randomAdminUserDO(o -> {
            o.setDeptId(1L);
            o.setUsername("member-latest");
        });
        userMapper.insert(latestMember);

        DeptDO persistedDept = new DeptDO().setId(1L).setName("选定部门").setStatus(0).setLeaderUserId(deptLeader.getId());
        persistedDept.setTenantId(1L);
        deptMapper.insert(persistedDept);

        PageResult<AdminUserDO> pageResult = userService.getUserPage(reqVO);

        assertEquals(3, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(deptLeader.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testGetUserPage_prioritizesSelectedDeptLeaderBeforeChildDeptUsers() {
        UserPageReqVO reqVO = new UserPageReqVO();
        reqVO.setDeptId(1L);
        reqVO.setPageNo(1);
        reqVO.setPageSize(1);

        when(deptService.getChildDeptList(eq(reqVO.getDeptId())))
                .thenReturn(singletonList(new DeptDO().setId(2L)));

        AdminUserDO selectedDeptMember = randomAdminUserDO(o -> {
            o.setDeptId(1L);
            o.setUsername("selected-member");
        });
        userMapper.insert(selectedDeptMember);
        AdminUserDO selectedDeptLeader = randomAdminUserDO(o -> {
            o.setDeptId(1L);
            o.setUsername("selected-leader");
        });
        userMapper.insert(selectedDeptLeader);
        AdminUserDO childDeptLeader = randomAdminUserDO(o -> {
            o.setDeptId(2L);
            o.setUsername("child-leader");
        });
        userMapper.insert(childDeptLeader);
        AdminUserDO childDeptMember = randomAdminUserDO(o -> {
            o.setDeptId(2L);
            o.setUsername("child-member");
        });
        userMapper.insert(childDeptMember);

        DeptDO persistedDept = new DeptDO().setId(1L).setName("选定部门").setStatus(0).setLeaderUserId(selectedDeptLeader.getId());
        persistedDept.setTenantId(1L);
        deptMapper.insert(persistedDept);
        DeptDO childDept = new DeptDO().setId(2L).setName("子部门").setStatus(0).setLeaderUserId(childDeptLeader.getId());
        childDept.setTenantId(1L);
        deptMapper.insert(childDept);

        PageResult<AdminUserDO> pageResult = userService.getUserPage(reqVO);

        assertEquals(4, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(selectedDeptLeader.getId(), pageResult.getList().get(0).getId());
    }

    /**
     * 初始化 getUserPage 方法的测试数据
     */
    private AdminUserDO initGetUserPageData() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO(o -> { // 等会查询到
            o.setUsername("tudou");
            o.setMobile("15601691300");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setCreateTime(buildTime(2020, 12, 12));
            o.setDeptId(2L);
        });
        userMapper.insert(dbUser);
        // 测试 username 不匹配
        userMapper.insert(cloneIgnoreId(dbUser, o -> {
            o.setUsername("dou");
            o.setCanonicalUsername(AdminUserServiceImpl.canonicalizeUsername("dou"));
        }));
        // 测试 mobile 不匹配
        userMapper.insert(cloneIgnoreId(dbUser, o -> {
            o.setUsername("tudou-mobile-not-match");
            o.setCanonicalUsername(AdminUserServiceImpl.canonicalizeUsername("tudou-mobile-not-match"));
            o.setMobile("18818260888");
        }));
        // 测试 status 不匹配
        userMapper.insert(cloneIgnoreId(dbUser, o -> {
            o.setUsername("tudou-status-not-match");
            o.setCanonicalUsername(AdminUserServiceImpl.canonicalizeUsername("tudou-status-not-match"));
            o.setStatus(CommonStatusEnum.DISABLE.getStatus());
        }));
        // 测试 createTime 不匹配
        userMapper.insert(cloneIgnoreId(dbUser, o -> {
            o.setUsername("tudou-create-not-match");
            o.setCanonicalUsername(AdminUserServiceImpl.canonicalizeUsername("tudou-create-not-match"));
            o.setCreateTime(buildTime(2020, 11, 11));
        }));
        // 测试 dept 不匹配
        userMapper.insert(cloneIgnoreId(dbUser, o -> {
            o.setUsername("tudou-dept-not-match");
            o.setCanonicalUsername(AdminUserServiceImpl.canonicalizeUsername("tudou-dept-not-match"));
            o.setDeptId(0L);
        }));
        return dbUser;
    }

    @Test
    public void testGetUser() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO();
        userMapper.insert(dbUser);
        // 准备参数
        Long userId = dbUser.getId();

        // 调用
        AdminUserDO user = userService.getUser(userId);
        // 断言
        assertPojoEquals(dbUser, user);
    }

    @Test
    public void testGetUserListByDeptIds() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO(o -> o.setDeptId(1L));
        userMapper.insert(dbUser);
        // 测试 deptId 不匹配
        userMapper.insert(cloneIgnoreId(dbUser, o -> {
            o.setUsername(dbUser.getUsername() + "-dept2");
            o.setCanonicalUsername(AdminUserServiceImpl.canonicalizeUsername(dbUser.getUsername() + "-dept2"));
            o.setDeptId(2L);
        }));
        // 准备参数
        Collection<Long> deptIds = singleton(1L);

        // 调用
        List<AdminUserDO> list = userService.getUserListByDeptIds(deptIds);
        // 断言
        assertEquals(1, list.size());
        assertEquals(dbUser, list.get(0));
    }

    /**
     * 情况一，校验不通过，导致插入失败
     */
    @Test
    public void testImportUserList_01() {
        // 准备参数
        UserImportExcelVO importUser = randomPojo(UserImportExcelVO.class, o -> {
            o.setDeptName(null); // 编号模板不携带部门名称
            o.setDeptPath(null);
            o.setLeaderDeptPaths(null);
            o.setEmail(randomEmail());
            o.setMobile(randomMobile());
        });
        // mock 方法，模拟失败
        doThrow(new ServiceException(DEPT_NOT_FOUND)).when(deptService).validateDeptList(any());

        // 调用
        UserImportRespVO respVO = userService.importUserList(newArrayList(importUser), true);
        // 断言
        assertEquals(0, respVO.getCreateUsernames().size());
        assertEquals(0, respVO.getUpdateUsernames().size());
        assertEquals(1, respVO.getFailureUsernames().size());
        assertEquals(DEPT_NOT_FOUND.getMsg(), respVO.getFailureUsernames().get(importUser.getUsername()));
    }

    /**
     * 情况二，不存在，进行插入
     */
    @Test
    public void testImportUserList_02() {
        // 准备参数
        UserImportExcelVO importUser = randomPojo(UserImportExcelVO.class, o -> {
            o.setDeptName(null); // 编号模板不携带部门名称
            o.setDeptPath(null);
            o.setLeaderDeptPaths(null);
            o.setStatus(randomEle(CommonStatusEnum.values()).getStatus()); // 保证 status 的范围
            o.setSex(randomEle(SexEnum.values()).getSex()); // 保证 sex 的范围
            o.setEmail(randomEmail());
            o.setMobile(randomMobile());
        });
        // mock deptService 的方法
        DeptDO dept = randomPojo(DeptDO.class, o -> {
            o.setId(importUser.getDeptId());
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        when(deptService.getDept(eq(dept.getId()))).thenReturn(dept);
        // mock passwordEncoder 的方法
        when(passwordEncoder.encode(eq(TEST_INIT_PASSWORD))).thenReturn("java");

        // 调用
        UserImportRespVO respVO = userService.importUserList(newArrayList(importUser), true);
        // 断言
        assertEquals(1, respVO.getCreateUsernames().size());
        AdminUserDO user = userMapper.selectByUsername(respVO.getCreateUsernames().get(0));
        assertPojoEquals(importUser, user);
        assertEquals("java", user.getPassword());
        assertEquals("RESET_REQUIRED", user.getPasswordCredentialStatus());
        assertEquals(0, respVO.getUpdateUsernames().size());
        assertEquals(0, respVO.getFailureUsernames().size());
        verify(signatureAuthorization).authorizeProvisionedUser(user.getId(), "用户导入自动授予电子签名授权");
    }

    @Test
    public void testImportUserList_explicitInitialPasswordOverridesWeakTenantConfiguration() {
        when(configApi.getConfigValueByKey(USER_INIT_PASSWORD_KEY)).thenReturn("Short@1");
        when(passwordEncoder.encode("Import@2026")).thenReturn("encoded-import-password");
        var row = UserImportExcelVO.builder().username("newuser01").nickname("导入用户").status(0).build();
        var result = userService.importUserList(List.of(row), false, "Import@2026");
        assertEquals(List.of("newuser01"), result.getCreateUsernames());
        var user = userMapper.selectByUsername("newuser01");
        assertEquals("encoded-import-password", user.getPassword());
        assertEquals("RESET_REQUIRED", user.getPasswordCredentialStatus());
    }

    @Test
    public void testImportUserList_rejectsWeakOrMissingInitialPasswordBeforeWriting() {
        var row = UserImportExcelVO.builder().username("newuser01").nickname("导入用户").status(0).build();
        for (String password : List.of("Short@1", "Example2026！")) {
            assertServiceException(() -> userService.importUserList(List.of(row), false, password),
                    USER_PASSWORD_STRENGTH_INVALID);
        }
        when(configApi.getConfigValueByKey(USER_INIT_PASSWORD_KEY)).thenReturn(null);
        assertServiceException(() -> userService.importUserList(List.of(row), false), USER_IMPORT_INIT_PASSWORD);
        assertTrue(userMapper.selectList().isEmpty());
        verify(deptService, never()).createDept(any());
    }

    /**
     * 情况三，存在，但是不强制更新
     */
    @Test
    public void testImportUserList_03() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO();
        userMapper.insert(dbUser);
        // 准备参数
        UserImportExcelVO importUser = randomPojo(UserImportExcelVO.class, o -> {
            o.setDeptName(null); // 编号模板不携带部门名称
            o.setDeptPath(null);
            o.setLeaderDeptPaths(null);
            o.setStatus(randomEle(CommonStatusEnum.values()).getStatus()); // 保证 status 的范围
            o.setSex(randomEle(SexEnum.values()).getSex()); // 保证 sex 的范围
            o.setUsername(dbUser.getUsername());
            o.setEmail(randomEmail());
            o.setMobile(randomMobile());
        });
        // mock deptService 的方法
        DeptDO dept = randomPojo(DeptDO.class, o -> {
            o.setId(importUser.getDeptId());
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        when(deptService.getDept(eq(dept.getId()))).thenReturn(dept);

        // 调用
        UserImportRespVO respVO = userService.importUserList(newArrayList(importUser), false);
        // 断言
        assertEquals(0, respVO.getCreateUsernames().size());
        assertEquals(0, respVO.getUpdateUsernames().size());
        assertEquals(1, respVO.getFailureUsernames().size());
        assertEquals(USER_USERNAME_EXISTS.getMsg(), respVO.getFailureUsernames().get(importUser.getUsername()));
        verifyNoInteractions(signatureAuthorization);
    }

    /**
     * 情况四，存在，强制更新
     */
    @Test
    public void testImportUserList_04() {
        // mock 数据
        AdminUserDO dbUser = randomAdminUserDO(o -> {
            o.setEmail(randomEmail());
            o.setMobile(randomMobile());
        });
        userMapper.insert(dbUser);
        // 准备参数
        UserImportExcelVO importUser = randomPojo(UserImportExcelVO.class, o -> {
            o.setDeptName(null); // 编号模板不携带部门名称
            o.setDeptPath(null);
            o.setLeaderDeptPaths(null);
            o.setStatus(randomEle(CommonStatusEnum.values()).getStatus()); // 保证 status 的范围
            o.setSex(randomEle(SexEnum.values()).getSex()); // 保证 sex 的范围
            o.setUsername(dbUser.getUsername());
            o.setEmail(dbUser.getEmail());
            o.setMobile(dbUser.getMobile());
        });
        // mock deptService 的方法
        DeptDO dept = randomPojo(DeptDO.class, o -> {
            o.setId(importUser.getDeptId());
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        when(deptService.getDept(eq(dept.getId()))).thenReturn(dept);

        // 调用
        UserImportRespVO respVO = userService.importUserList(newArrayList(importUser), true);
        // 断言
        assertEquals(0, respVO.getCreateUsernames().size());
        assertEquals(1, respVO.getUpdateUsernames().size());
        AdminUserDO user = userMapper.selectByUsername(respVO.getUpdateUsernames().get(0));
        assertPojoEquals(importUser, user);
        assertEquals(0, respVO.getFailureUsernames().size());
        verify(signatureAuthorization).authorizeProvisionedUser(user.getId(), "用户导入自动授予电子签名授权");
    }

    @Test
    public void testImportUserList_authorizationFailureRollsBackCreatedAndUpdatedUsers() {
        var existing = randomAdminUserDO(user -> {
            user.setUsername("existing01");
            user.setCanonicalUsername("existing01");
            user.setNickname("原姓名");
            user.setPassword("original-password-hash");
            user.setTenantId(1L);
            user.setDeptId(null);
        });
        userMapper.insert(existing);
        when(passwordEncoder.encode(TEST_INIT_PASSWORD)).thenReturn("hash");
        var created = UserImportExcelVO.builder().username("imported01").nickname("新用户").status(0).build();
        var updated = UserImportExcelVO.builder().username("existing01").nickname("新姓名").status(0).build();
        doThrow(new IllegalStateException("AUTHORIZATION_WRITE_FAILED"))
                .when(signatureAuthorization).authorizeProvisionedUser(eq(existing.getId()), anyString());

        var error = assertThrows(IllegalStateException.class,
                () -> userService.importUserList(List.of(created, updated), true));

        assertEquals("AUTHORIZATION_WRITE_FAILED", error.getMessage());
        assertNull(userMapper.selectByUsername("imported01"));
        assertEquals("原姓名", userMapper.selectById(existing.getId()).getNickname());
        assertEquals("original-password-hash", userMapper.selectById(existing.getId()).getPassword());
        assertEquals(1L, userMapper.selectCount());
    }

    @Test
    public void testImportUserList_canonicalUsernameDuplicateForbidden() {
        AdminUserDO dbUser = randomAdminUserDO(o -> {
            o.setUsername("CaseUser");
            o.setCanonicalUsername(AdminUserServiceImpl.canonicalizeUsername("CaseUser"));
        });
        userMapper.insert(dbUser);
        UserImportExcelVO importUser = randomPojo(UserImportExcelVO.class, o -> {
            o.setDeptName(null); // 编号模板不携带部门名称
            o.setDeptPath(null);
            o.setLeaderDeptPaths(null);
            o.setStatus(randomEle(CommonStatusEnum.values()).getStatus());
            o.setSex(randomEle(SexEnum.values()).getSex());
            o.setUsername("caseuser");
            o.setEmail(randomEmail());
            o.setMobile(randomMobile());
        });
        DeptDO dept = randomPojo(DeptDO.class, o -> {
            o.setId(importUser.getDeptId());
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        when(deptService.getDept(eq(dept.getId()))).thenReturn(dept);

        UserImportRespVO respVO = userService.importUserList(newArrayList(importUser), false);

        assertEquals(0, respVO.getCreateUsernames().size());
        assertEquals(0, respVO.getUpdateUsernames().size());
        assertEquals(1, respVO.getFailureUsernames().size());
        assertEquals(USER_USERNAME_EXISTS.getMsg(), respVO.getFailureUsernames().get(importUser.getUsername()));
    }

    @Test
    public void testImportUserList_genericAccountForbidden() {
        UserImportExcelVO importUser = UserImportExcelVO.builder()
                .username("guest")
                .nickname("访客")
                .email("guest@example.test")
                .mobile(randomMobile())
                .sex(SexEnum.MALE.getSex())
                .status(CommonStatusEnum.ENABLE.getStatus())
                .build();
        UserImportExcelVO allowedUser = UserImportExcelVO.builder()
                .username("operator02")
                .nickname("操作员")
                .email("operator02@example.test")
                .mobile(randomMobile())
                .sex(SexEnum.FEMALE.getSex())
                .status(CommonStatusEnum.ENABLE.getStatus())
                .build();
        when(passwordEncoder.encode(eq(TEST_INIT_PASSWORD))).thenReturn("java");

        UserImportRespVO respVO = userService.importUserList(newArrayList(importUser, allowedUser), true);

        assertEquals(List.of("operator02"), respVO.getCreateUsernames());
        assertEquals(0, respVO.getUpdateUsernames().size());
        assertEquals(1, respVO.getFailureUsernames().size());
        assertEquals("用户账号不能使用通用账户：guest", respVO.getFailureUsernames().get("guest"));
        assertNull(userMapper.selectByUsername("guest"));
        assertNotNull(userMapper.selectByUsername("operator02"));
    }

    @Test
    public void testImportDingTalkUserList_success() {
        when(passwordEncoder.encode(eq(TEST_INIT_PASSWORD))).thenReturn("java");
        List<UserDingTalkImportExcelVO> importUsers = List.of(
                buildDingTalkUser("张三", "zhangsan@example.test", "E001", "张三",
                        "上海瑛泰医疗器械股份有限公司", "dept-quality", "质量管理部", null, null, null, null, null),
                buildDingTalkUser("李四", "lisi@example.test", "E002", "张三",
                        "上海瑛泰医疗器械股份有限公司", "dept-doc-control", "质量管理部", "文控中心", null, null, null, null)
        );

        UserDingTalkImportRespVO respVO = userService.importDingTalkUserList(importUsers);

        assertEquals(List.of("zhangsan", "lisi"), respVO.getCreateUsernames());
        assertTrue(respVO.getFailureUsernames().isEmpty());
        assertTrue(respVO.getCreatedDeptPaths().contains("上海瑛泰医疗器械股份有限公司"));
        assertTrue(respVO.getCreatedDeptPaths().contains("上海瑛泰医疗器械股份有限公司 / 质量管理部"));
        assertTrue(respVO.getCreatedDeptPaths().contains("上海瑛泰医疗器械股份有限公司 / 质量管理部 / 文控中心"));

        AdminUserDO zhangsan = userMapper.selectByUsername("zhangsan");
        AdminUserDO lisi = userMapper.selectByUsername("lisi");
        assertNotNull(zhangsan);
        assertNotNull(lisi);
        assertEquals("java", zhangsan.getPassword());

        DeptDO company = deptMapper.selectByParentIdAndName(DeptDO.PARENT_ID_ROOT, "上海瑛泰医疗器械股份有限公司");
        assertNotNull(company);
        DeptDO quality = deptMapper.selectByParentIdAndName(company.getId(), "质量管理部");
        assertNotNull(quality);
        DeptDO docCenter = deptMapper.selectByParentIdAndName(quality.getId(), "文控中心");
        assertNotNull(docCenter);
        assertEquals(quality.getId(), zhangsan.getDeptId());
        assertEquals(docCenter.getId(), lisi.getDeptId());
        assertEquals(zhangsan.getId(), quality.getLeaderUserId());
        assertEquals(zhangsan.getId(), docCenter.getLeaderUserId());
        assertEquals("zhangsan", respVO.getLeaderAssignedDeptPaths().get("上海瑛泰医疗器械股份有限公司 / 质量管理部"));
        assertEquals("zhangsan", respVO.getLeaderAssignedDeptPaths().get("上海瑛泰医疗器械股份有限公司 / 质量管理部 / 文控中心"));
    }

    @Test
    public void testImportDingTalkUserList_genericGeneratedUsernameForbidden() {
        UserDingTalkImportRespVO respVO = userService.importDingTalkUserList(List.of(
                buildDingTalkUser("admin", "admin@example.test", "E001", "admin",
                        "上海瑛泰医疗器械股份有限公司", "dept-quality", "质量管理部", null, null, null, null, null)
        ));

        assertEquals(0, respVO.getCreateUsernames().size());
        assertEquals(1, respVO.getFailureUsernames().size());
        assertEquals("用户账号不能使用通用账户：admin", respVO.getFailureUsernames().get("admin"));
        assertNull(userMapper.selectByUsername("admin"));
    }

    @Test
    public void testImportDingTalkUserList_reimportAuthorizesExistingWithoutResettingUser() {
        when(passwordEncoder.encode(eq(TEST_INIT_PASSWORD))).thenReturn("original-password-hash");
        var rows = List.of(buildDingTalkUser("董李娜", "donglina@example.test", "E001", "",
                "测试公司", "dept-quality", "质量部", null, null, null, null, null));
        var first = userService.importDingTalkUserList(rows);
        AdminUserDO user = userMapper.selectByUsername("donglina");
        assertEquals(List.of("donglina"), first.getCreateUsernames());
        assertEquals(List.of("donglina"), first.getAuthorizedUsernames());
        verify(signatureAuthorization).authorizeProvisionedUser(user.getId(), "钉钉导入新用户自动授予电子签名授权");
        var originalPasswordTime = user.getPasswordUpdateTime();
        clearInvocations(signatureAuthorization, passwordEncoder);

        var second = userService.importDingTalkUserList(rows);
        assertTrue(second.getCreateUsernames().isEmpty());
        assertTrue(second.getFailureUsernames().isEmpty());
        assertEquals(List.of("donglina"), second.getExistingUsernames());
        assertEquals(List.of("donglina"), second.getAuthorizedUsernames());
        verify(signatureAuthorization).authorizeProvisionedUser(user.getId(), "钉钉重复导入自动授予电子签名授权");
        verify(passwordEncoder, never()).encode(anyString());
        AdminUserDO unchanged = userMapper.selectByUsername("donglina");
        assertEquals(user.getId(), unchanged.getId());
        assertEquals("original-password-hash", unchanged.getPassword());
        assertEquals(originalPasswordTime, unchanged.getPasswordUpdateTime());
        assertEquals(user.getPasswordCredentialStatus(), unchanged.getPasswordCredentialStatus());
        assertEquals(1L, userMapper.selectCount());
    }

    @Test
    public void testImportDingTalkUserList_authorizationFailureRollsBackUsersAndDepartments() {
        when(passwordEncoder.encode(eq(TEST_INIT_PASSWORD))).thenReturn("hash");
        doThrow(new IllegalStateException("AUTHORIZATION_AUDIT_FAILED"))
                .when(signatureAuthorization).authorizeProvisionedUser(anyLong(), anyString());
        var rows = List.of(buildDingTalkUser("董李娜", "donglina@example.test", "E001", "",
                "测试公司", "dept-quality", "质量部", null, null, null, null, null));
        assertThrows(IllegalStateException.class, () -> userService.importDingTalkUserList(rows));
        assertEquals(0L, userMapper.selectCount());
        assertEquals(0L, deptMapper.selectCount());
    }

    @Test
    public void testCreateUser_authorizationFailureRollsBackUser() {
        when(passwordEncoder.encode(anyString())).thenReturn("hash");
        doThrow(new IllegalStateException("AUTHORIZATION_WRITE_FAILED"))
                .when(signatureAuthorization).authorizeProvisionedUser(anyLong(), anyString());
        var request = new UserSaveReqVO().setUsername("operator01").setNickname("操作员")
                .setPassword("Create@2026").setPostIds(Set.of());
        assertThrows(IllegalStateException.class, () -> userService.createUser(request));
        assertEquals(0L, userMapper.selectCount());
    }

    @Test
    public void testImportDingTalkUserList_duplicatePinyinAndExistingUsername() {
        when(passwordEncoder.encode(eq(TEST_INIT_PASSWORD))).thenReturn("java");
        userMapper.insert(randomAdminUserDO(o -> {
            o.setUsername("liming");
            o.setTenantId(1L);
        }));

        List<UserDingTalkImportExcelVO> importUsers = List.of(
                buildDingTalkUser("李明", "liming1@example.test", "E001", "李明",
                        "上海瑛泰医疗器械股份有限公司", "dept-quality", "质量管理部", null, null, null, null, null),
                buildDingTalkUser("李明", "liming2@example.test", "E002", "李明",
                        "上海瑛泰医疗器械股份有限公司", "dept-quality", "质量管理部", null, null, null, null, null),
                buildDingTalkUser("李明", "liming3@example.test", "E003", "李明",
                        "上海瑛泰医疗器械股份有限公司", "dept-quality", "质量管理部", null, null, null, null, null)
        );

        UserDingTalkImportRespVO respVO = userService.importDingTalkUserList(importUsers);

        assertTrue(respVO.getCreateUsernames().contains("liming2"));
        assertTrue(respVO.getCreateUsernames().contains("liming3"));
        assertEquals("账号已存在，但姓名、部门或邮箱不匹配，无法自动授予电子签名授权", respVO.getFailureUsernames().get("liming"));
        verify(signatureAuthorization, never()).authorizeProvisionedUser(eq(userMapper.selectByUsername("liming").getId()), anyString());
        assertNotNull(userMapper.selectByUsername("liming2"));
        assertNotNull(userMapper.selectByUsername("liming3"));
    }

    @Test
    public void testImportDingTalkUserList_enableDisabledDept() {
        when(passwordEncoder.encode(eq(TEST_INIT_PASSWORD))).thenReturn("java");
        DeptDO company = randomPojo(DeptDO.class, o -> {
            o.setParentId(DeptDO.PARENT_ID_ROOT);
            o.setName("上海瑛泰医疗器械股份有限公司");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        deptMapper.insert(company);
        DeptDO disabledDept = randomPojo(DeptDO.class, o -> {
            o.setParentId(company.getId());
            o.setName("质量管理部");
            o.setStatus(CommonStatusEnum.DISABLE.getStatus());
        });
        deptMapper.insert(disabledDept);

        UserDingTalkImportRespVO respVO = userService.importDingTalkUserList(List.of(
                buildDingTalkUser("张三", "zhangsan@example.test", "E001", "张三",
                        "上海瑛泰医疗器械股份有限公司", "dept-quality", "质量管理部", null, null, null, null, null)
        ));

        DeptDO actualDept = deptMapper.selectById(disabledDept.getId());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), actualDept.getStatus());
        assertTrue(respVO.getEnabledDeptPaths().contains("上海瑛泰医疗器械股份有限公司 / 质量管理部"));
    }

    @Test
    public void testImportDingTalkUserList_skipLeaderWhenManagerConflicts() {
        when(passwordEncoder.encode(eq(TEST_INIT_PASSWORD))).thenReturn("java");
        List<UserDingTalkImportExcelVO> importUsers = List.of(
                buildDingTalkUser("张三", "zhangsan@example.test", "E001", "张三",
                        "上海瑛泰医疗器械股份有限公司", "dept-quality", "质量管理部", null, null, null, null, null),
                buildDingTalkUser("李四", "lisi@example.test", "E002", "李四",
                        "上海瑛泰医疗器械股份有限公司", "dept-quality", "质量管理部", null, null, null, null, null)
        );

        UserDingTalkImportRespVO respVO = userService.importDingTalkUserList(importUsers);

        DeptDO company = deptMapper.selectByParentIdAndName(DeptDO.PARENT_ID_ROOT, "上海瑛泰医疗器械股份有限公司");
        DeptDO quality = deptMapper.selectByParentIdAndName(company.getId(), "质量管理部");
        assertNull(quality.getLeaderUserId());
        assertTrue(respVO.getLeaderSkippedDeptPaths().containsKey("上海瑛泰医疗器械股份有限公司 / 质量管理部"));
    }

    @Test
    public void testDingTalkExcelParser_missingHeaders() {
        UserDingTalkImportExcelParser parser = new UserDingTalkImportExcelParser();

        assertServiceException(() -> parser.parse(new ByteArrayInputStream(createDingTalkWorkbookBytes(
                List.of("姓名", "邮箱"),
                List.of(List.of("张三", "zhangsan@example.test"))
        ))), USER_DING_TALK_IMPORT_HEADERS_MISSING);
    }

    @Test
    public void testImportDingTalkUserList_withoutSourceDepartmentIds() {
        when(passwordEncoder.encode(eq(TEST_INIT_PASSWORD))).thenReturn("java");
        var users = List.of(
                buildDingTalkUser("张三", "", "", "张三", "测试公司", "", "质量部", null, null, null, null, null),
                buildDingTalkUser("李四", "", "", "李四", "测试公司", "", "生产部", null, null, null, null, null));
        var result = userService.importDingTalkUserList(users);
        assertEquals(List.of("zhangsan", "lisi"), result.getCreateUsernames());
        assertTrue(result.getFailureUsernames().isEmpty());
        var company = deptMapper.selectByParentIdAndName(DeptDO.PARENT_ID_ROOT, "测试公司");
        var quality = deptMapper.selectByParentIdAndName(company.getId(), "质量部");
        var production = deptMapper.selectByParentIdAndName(company.getId(), "生产部");
        assertNotEquals(quality.getId(), production.getId());
        assertEquals(quality.getId(), userMapper.selectByUsername("zhangsan").getDeptId());
        assertEquals(production.getId(), userMapper.selectByUsername("lisi").getDeptId());
        assertEquals(userMapper.selectByUsername("zhangsan").getId(), quality.getLeaderUserId());
        assertEquals(userMapper.selectByUsername("lisi").getId(), production.getLeaderUserId());
    }

    @Test
    public void testDingTalkExcelParser_levelGap() {
        UserDingTalkImportExcelParser parser = new UserDingTalkImportExcelParser();

        assertServiceException(() -> parser.parse(new ByteArrayInputStream(createDingTalkWorkbookBytes(
                buildStandardDingTalkHeaders(),
                List.of(Arrays.asList("seed_emp_1", "张三", "zhangsan@example.test", "E001", "张三",
                        "上海瑛泰医疗器械股份有限公司", "dept-quality", "质量管理部", null, "文控中心", null, null, null))
        ))), USER_DING_TALK_IMPORT_LEVEL_GAP);
    }

    @Test
    public void testValidateUserExists_notExists() {
        assertServiceException(() -> userService.validateUserExists(randomLongId()), USER_NOT_EXISTS);
    }

    @Test
    public void testValidateUsernameUnique_usernameExistsForCreate() {
        // 准备参数
        String username = randomString();
        // mock 数据
        userMapper.insert(randomAdminUserDO(o -> {
            o.setUsername(username);
            o.setTenantId(1L);
        }));

        // 调用，校验异常
        assertServiceException(() -> userService.validateUsernameUnique(null, username),
                USER_USERNAME_EXISTS);
    }

    @Test
    public void testValidateUsernameUnique_deletedUsernameStillReserved() {
        String username = "CaseUser";
        AdminUserDO deletedUser = randomAdminUserDO(o -> {
            o.setUsername(" caseuser ");
            o.setCanonicalUsername(AdminUserServiceImpl.canonicalizeUsername(" caseuser "));
            o.setDeleted(true);
            o.setTenantId(1L);
        });
        userMapper.insert(deletedUser);

        assertServiceException(() -> userService.validateUsernameUnique(null, username),
                USER_USERNAME_EXISTS);
    }

    @Test
    public void testValidateUsernameUnique_usernameExistsForUpdate() {
        // 准备参数
        Long id = randomLongId();
        String username = randomString();
        // mock 数据
        userMapper.insert(randomAdminUserDO(o -> {
            o.setUsername(username);
            o.setTenantId(1L);
        }));

        // 调用，校验异常
        assertServiceException(() -> userService.validateUsernameUnique(id, username),
                USER_USERNAME_EXISTS);
    }

    @Test
    public void testValidateEmailUnique_emailExistsForCreate() {
        // 准备参数
        String email = randomString();
        // mock 数据
        userMapper.insert(randomAdminUserDO(o -> o.setEmail(email)));

        // 调用，校验异常
        assertServiceException(() -> userService.validateEmailUnique(null, email),
                USER_EMAIL_EXISTS);
    }

    @Test
    public void testValidateEmailUnique_emailExistsForUpdate() {
        // 准备参数
        Long id = randomLongId();
        String email = randomString();
        // mock 数据
        userMapper.insert(randomAdminUserDO(o -> o.setEmail(email)));

        // 调用，校验异常
        assertServiceException(() -> userService.validateEmailUnique(id, email),
                USER_EMAIL_EXISTS);
    }

    @Test
    public void testValidateMobileUnique_mobileExistsForCreate() {
        // 准备参数
        String mobile = randomString();
        // mock 数据
        userMapper.insert(randomAdminUserDO(o -> o.setMobile(mobile)));

        // 调用，校验异常
        assertServiceException(() -> userService.validateMobileUnique(null, mobile),
                USER_MOBILE_EXISTS);
    }

    @Test
    public void testValidateMobileUnique_mobileExistsForUpdate() {
        // 准备参数
        Long id = randomLongId();
        String mobile = randomString();
        // mock 数据
        userMapper.insert(randomAdminUserDO(o -> o.setMobile(mobile)));

        // 调用，校验异常
        assertServiceException(() -> userService.validateMobileUnique(id, mobile),
                USER_MOBILE_EXISTS);
    }

    @Test
    public void testValidateOldPassword_notExists() {
        assertServiceException(() -> userService.validateOldPassword(randomLongId(), randomString()),
                USER_NOT_EXISTS);
    }

    @Test
    public void testValidateOldPassword_passwordFailed() {
        // mock 数据
        AdminUserDO user = randomAdminUserDO();
        userMapper.insert(user);
        // 准备参数
        Long id = user.getId();
        String oldPassword = user.getPassword();

        // 调用，校验异常
        assertServiceException(() -> userService.validateOldPassword(id, oldPassword),
                USER_PASSWORD_FAILED);
        // 校验调用
        verify(passwordEncoder, times(1)).matches(eq(oldPassword), eq(user.getPassword()));
    }

    @Test
    public void testUserListByPostIds() {
        // 准备参数
        Collection<Long> postIds = asSet(10L, 20L);
        // mock user1 数据
        AdminUserDO user1 = randomAdminUserDO(o -> o.setPostIds(asSet(10L, 30L)));
        userMapper.insert(user1);
        userPostMapper.insert(new UserPostDO().setUserId(user1.getId()).setPostId(10L));
        userPostMapper.insert(new UserPostDO().setUserId(user1.getId()).setPostId(30L));
        // mock user2 数据
        AdminUserDO user2 = randomAdminUserDO(o -> o.setPostIds(singleton(100L)));
        userMapper.insert(user2);
        userPostMapper.insert(new UserPostDO().setUserId(user2.getId()).setPostId(100L));

        // 调用
        List<AdminUserDO> result = userService.getUserListByPostIds(postIds);
        // 断言
        assertEquals(1, result.size());
        assertEquals(user1, result.get(0));
    }

    @Test
    public void testGetUserList() {
        // mock 数据
        AdminUserDO user = randomAdminUserDO();
        userMapper.insert(user);
        // 测试 id 不匹配
        userMapper.insert(randomAdminUserDO());
        // 准备参数
        Collection<Long> ids = singleton(user.getId());

        // 调用
        List<AdminUserDO> result = userService.getUserList(ids);
        // 断言
        assertEquals(1, result.size());
        assertEquals(user, result.get(0));
    }

    @Test
    public void testGetUserMap() {
        // mock 数据
        AdminUserDO user = randomAdminUserDO();
        userMapper.insert(user);
        // 测试 id 不匹配
        userMapper.insert(randomAdminUserDO());
        // 准备参数
        Collection<Long> ids = singleton(user.getId());

        // 调用
        Map<Long, AdminUserDO> result = userService.getUserMap(ids);
        // 断言
        assertEquals(1, result.size());
        assertEquals(user, result.get(user.getId()));
    }

    @Test
    public void testGetUserListByNickname() {
        // mock 数据
        AdminUserDO user = randomAdminUserDO(o -> o.setNickname("芋头"));
        userMapper.insert(user);
        // 测试 nickname 不匹配
        userMapper.insert(randomAdminUserDO(o -> o.setNickname("源码")));
        // 准备参数
        String nickname = "芋";

        // 调用
        List<AdminUserDO> result = userService.getUserListByNickname(nickname);
        // 断言
        assertEquals(1, result.size());
        assertEquals(user, result.get(0));
    }

    @Test
    public void testGetUserListByStatus() {
        // mock 数据
        AdminUserDO user = randomAdminUserDO(o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        userMapper.insert(user);
        // 测试 status 不匹配
        userMapper.insert(randomAdminUserDO(o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus())));
        // 准备参数
        Integer status = CommonStatusEnum.DISABLE.getStatus();

        // 调用
        List<AdminUserDO> result = userService.getUserListByStatus(status);
        // 断言
        assertEquals(1, result.size());
        assertEquals(user, result.get(0));
    }

    @Test
    public void testGetGenericAccountUserList() {
        userMapper.insert(randomAdminUserDO(o -> o.setUsername("admin")));
        userMapper.insert(randomAdminUserDO(o -> o.setUsername("test01")));
        userMapper.insert(randomAdminUserDO(o -> o.setUsername("System2")));
        userMapper.insert(randomAdminUserDO(o -> o.setUsername("operator01")));

        List<AdminUserDO> result = userService.getGenericAccountUserList();

        Set<String> usernames = result.stream().map(AdminUserDO::getUsername).collect(Collectors.toSet());
        assertEquals(Set.of("admin", "test01", "System2"), usernames);
    }

    @Test
    public void testValidateUserList_success() {
        // mock 数据
        AdminUserDO userDO = randomAdminUserDO().setStatus(CommonStatusEnum.ENABLE.getStatus());
        userMapper.insert(userDO);
        // 准备参数
        List<Long> ids = singletonList(userDO.getId());

        // 调用，无需断言
        userService.validateUserList(ids);
    }

    @Test
    public void testValidateUserList_notFound() {
        // 准备参数
        List<Long> ids = singletonList(randomLongId());

        // 调用, 并断言异常
        assertServiceException(() -> userService.validateUserList(ids), USER_NOT_EXISTS);
    }

    @Test
    public void testValidateUserList_notEnable() {
        // mock 数据
        AdminUserDO userDO = randomAdminUserDO().setStatus(CommonStatusEnum.DISABLE.getStatus());
        userMapper.insert(userDO);
        // 准备参数
        List<Long> ids = singletonList(userDO.getId());

        // 调用, 并断言异常
        assertServiceException(() -> userService.validateUserList(ids), USER_IS_DISABLE,
                userDO.getNickname());
    }

    // ========== 随机对象 ==========

    @SafeVarargs
    private static AdminUserDO randomAdminUserDO(Consumer<AdminUserDO>... consumers) {
        Consumer<AdminUserDO> consumer = (o) -> {
            o.setStatus(randomEle(CommonStatusEnum.values()).getStatus()); // 保证 status 的范围
            o.setSex(randomEle(SexEnum.values()).getSex()); // 保证 sex 的范围
            o.setLoginFailureCount(0);
            o.setLoginLocked(0);
            o.setLoginLockedTime(null);
            o.setSignatureCredentialType("PASSWORD");
            o.setTenantId(1L);
            o.setLifecycleDocumentType(null);
            o.setLifecycleDocumentNo(null);
            o.setLifecycleDocumentTime(null);
            o.setLifecycleEffectiveTime(null);
            o.setLifecycleDeactivatedTime(null);
        };
        AdminUserDO user = randomPojo(AdminUserDO.class, ArrayUtils.append(consumer, consumers));
        user.setCanonicalUsername(AdminUserServiceImpl.canonicalizeUsername(user.getUsername()));
        return user;
    }

    private static UserLifecycleDeactivateReqVO buildLifecycleDeactivateReqVO(Long userId, String documentType,
                                                                              String documentNo,
                                                                              LocalDateTime documentTime,
                                                                              LocalDateTime effectiveTime) {
        UserLifecycleDeactivateReqVO reqVO = new UserLifecycleDeactivateReqVO();
        reqVO.setId(userId);
        reqVO.setDocumentType(documentType);
        reqVO.setDocumentNo(documentNo);
        reqVO.setDocumentTime(documentTime);
        reqVO.setEffectiveTime(effectiveTime);
        return reqVO;
    }

    private static UserDingTalkImportExcelVO buildDingTalkUser(String name, String email, String employeeNo,
                                                               String departmentManagerName, String companyName,
                                                               String sourceDepartmentId, String level2, String level3,
                                                               String level4, String level5, String level6,
                                                               String level7) {
        return UserDingTalkImportExcelVO.builder()
                .employeeUserId("seed_" + employeeNo)
                .name(name)
                .email(email)
                .employeeNo(employeeNo)
                .departmentManagerName(departmentManagerName)
                .companyName(companyName)
                .sourceDepartmentId(sourceDepartmentId)
                .level2DepartmentName(level2)
                .level3DepartmentName(level3)
                .level4DepartmentName(level4)
                .level5DepartmentName(level5)
                .level6DepartmentName(level6)
                .level7DepartmentName(level7)
                .build();
    }

    private static List<String> buildStandardDingTalkHeaders() {
        return List.of("员工UserID", "姓名", "邮箱", "工号", "部门主管", "1级部门", "主部门ID",
                "2级部门", "3级部门", "4级部门", "5级部门", "6级部门", "7级部门");
    }

    private static byte[] createDingTalkWorkbookBytes(List<String> headers, List<List<Object>> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("org_seed");
            var headerRow = sheet.createRow(0);
            for (int col = 0; col < headers.size(); col++) {
                headerRow.createCell(col).setCellValue(headers.get(col));
            }
            for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
                var row = sheet.createRow(rowIndex + 1);
                List<Object> values = rows.get(rowIndex);
                for (int col = 0; col < values.size(); col++) {
                    Object value = values.get(col);
                    if (value != null) {
                        row.createCell(col).setCellValue(String.valueOf(value));
                    }
                }
            }
            workbook.write(outputStream);
            return outputStream.toByteArray();
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }
    }

}
