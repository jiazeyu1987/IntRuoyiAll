package cn.iocoder.yudao.module.system.service.user;

import cn.iocoder.yudao.module.system.service.signature.SignatureCredentialPolicy;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import com.github.promeg.pinyinhelper.Pinyin;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.infra.enums.config.PasswordMaxAgeConfig;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthRegisterReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.profile.UserProfileUpdatePasswordReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.profile.UserProfileUpdateReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserDingTalkImportExcelVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserDingTalkImportRespVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserImportExcelVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserImportRespVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserLifecycleDeactivateReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserPageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserSaveReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserEditRespVO;
import cn.iocoder.yudao.module.system.convert.user.UserConvert;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.UserPostDO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.PostDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserPasswordHistoryDO;
import cn.iocoder.yudao.module.system.dal.mysql.dept.DeptMapper;
import cn.iocoder.yudao.module.system.dal.mysql.dept.UserPostMapper;
import cn.iocoder.yudao.module.system.dal.mysql.dept.PostMapper;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserPasswordHistoryMapper;
import cn.iocoder.yudao.module.system.enums.user.UserLifecycleDocumentTypeEnum;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import cn.iocoder.yudao.module.system.service.dept.PostService;
import cn.iocoder.yudao.module.system.service.oauth2.OAuth2TokenService;
import cn.iocoder.yudao.module.system.service.permission.PermissionService;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import com.google.common.annotations.VisibleForTesting;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.mzt.logapi.context.LogRecordContext;
import com.mzt.logapi.service.impl.DiffParseFunction;
import com.mzt.logapi.starter.annotation.LogRecord;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.apache.ibatis.executor.result.ResultMapException;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.IOException;
import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.system.enums.LogRecordConstants.*;

/**
 * 后台用户 Service 实现类
 *
 * @author 瑛泰源码
 */
@Service("adminUserService")
@Slf4j
public class AdminUserServiceImpl implements AdminUserService {

    @Resource
    private cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi approvalAuthority;

    @Resource
    @Lazy
    private cn.iocoder.yudao.module.system.api.signature.UserSignatureAuthorizationApi signatureAuthorization;

    private AdminUserDO lockSignatureIdentity(Long userId) {
        AdminUserDO user = lockUserForSessionMutation(TenantContextHolder.getRequiredTenantId(), userId);
        if (user == null || Boolean.TRUE.equals(user.getDeleted())) throw exception(USER_NOT_EXISTS);
        return user;
    }

    static final String USER_INIT_PASSWORD_KEY = "system.user.init-password";

    static final String USER_REGISTER_ENABLED_KEY = "system.user.register-enabled";

    static final int USER_LOGIN_FAILURE_LOCK_THRESHOLD = 5;

    static final int USER_LOGIN_FAILURE_WINDOW_MINUTES = 15;

    static final int USER_LOGIN_LOCK_MINUTES = 30;


    @Resource
    private AdminUserMapper userMapper;

    @Resource
    private AdminUserPasswordHistoryMapper passwordHistoryMapper;

    @Resource
    private DeptService deptService;
    @Resource
    private PostService postService;
    @Resource
    private PermissionService permissionService;
    @Resource
    private PasswordEncoder passwordEncoder;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private TenantService tenantService;
    @Resource
    @Lazy // 懒加载，避免循环依赖
    private OAuth2TokenService oauth2TokenService;

    @Resource
    private UserPostMapper userPostMapper;

    @Resource
    private PostMapper postMapper;

    @Resource
    private ConfigApi configApi;
    @Resource
    private DeptMapper deptMapper;
    @Resource
    private cn.iocoder.yudao.module.system.service.dept.DeptSupervisorService supervisorService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = SYSTEM_USER_TYPE, subType = SYSTEM_USER_CREATE_SUB_TYPE, bizNo = "{{#user.id}}",
            success = SYSTEM_USER_CREATE_SUCCESS)
    public Long createUser(UserSaveReqVO createReqVO) {
        validatePostIds(createReqVO.getPostIds(), false);
        var authority = approvalAuthority.lockTenantApprovalAuthority(TenantContextHolder.getRequiredTenantId());
        // 1.1 校验账户配合
        validateAccountQuota();
        // 1.2 校验正确性
        validateUserForCreateOrUpdate(null, createReqVO.getUsername(),
                createReqVO.getMobile(), createReqVO.getEmail(), createReqVO.getDeptId(), createReqVO.getPostIds());
        validatePasswordStrength(createReqVO.getPassword());
        // 2.1 插入用户
        AdminUserDO user = BeanUtils.toBean(createReqVO, AdminUserDO.class);
        user.setStatus(CommonStatusEnum.ENABLE.getStatus()); // 默认开启
        user.setCanonicalUsername(canonicalizeUsername(createReqVO.getUsername()));
        user.setPassword(encodePassword(createReqVO.getPassword())); // 加密密码
        user.setPasswordUpdateTime(LocalDateTime.now());
        user.setPasswordCredentialStatus("RESET_REQUIRED");
        if (userMapper.insert(user) != 1 || user.getId() == null || user.getId() <= 0) {
            throw new IllegalStateException("APPROVAL_USER_CREATE_ROW_COUNT");
        }
        // 2.2 插入关联岗位
        if (CollectionUtil.isNotEmpty(user.getPostIds())) {
            userPostMapper.insertBatch(convertList(user.getPostIds(),
                    postId -> new UserPostDO().setUserId(user.getId()).setPostId(postId)));
        }

        // 3. 记录操作日志上下文
        approvalAuthority.incrementLockedAuthorityRevision(authority.tenantId(), authority.revision());
        signatureAuthorization.authorizeProvisionedUser(user.getId(), "新建用户自动授予电子签名授权");
        LogRecordContext.putVariable("user", user);
        return user.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long registerUser(AuthRegisterReqVO registerReqVO) {
        // 1.1 校验是否开启注册
        if (ObjUtil.notEqual(configApi.getConfigValueByKey(USER_REGISTER_ENABLED_KEY), "true")) {
            throw exception(USER_REGISTER_DISABLED);
        }
        // 1.2 校验账户配合
        tenantService.handleTenantInfo(tenant -> {
            long count = userMapper.selectCount();
            if (count >= tenant.getAccountCount()) {
                throw exception(USER_COUNT_MAX, tenant.getAccountCount());
            }
        });
        // 1.3 校验正确性
        validateUserForCreateOrUpdate(null, registerReqVO.getUsername(), null, null, null, null);
        validatePasswordStrength(registerReqVO.getPassword());

        // 2. 插入用户
        AdminUserDO user = BeanUtils.toBean(registerReqVO, AdminUserDO.class);
        user.setStatus(CommonStatusEnum.ENABLE.getStatus()); // 默认开启
        user.setCanonicalUsername(canonicalizeUsername(registerReqVO.getUsername()));
        user.setPassword(encodePassword(registerReqVO.getPassword())); // 加密密码
        user.setPasswordUpdateTime(LocalDateTime.now());
        user.setPasswordCredentialStatus("ACTIVE");
        userMapper.insert(user);
        return user.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = SYSTEM_USER_TYPE, subType = SYSTEM_USER_UPDATE_SUB_TYPE, bizNo = "{{#updateReqVO.id}}",
            success = SYSTEM_USER_UPDATE_SUCCESS)
    public void updateUser(UserSaveReqVO updateReqVO) {
        validateEditUserId(updateReqVO.getId());
        validatePostIds(updateReqVO.getPostIds(), true);
        updateReqVO.setPassword(null); // 特殊：此处不更新密码
        Set<Long> targetPostIds = new TreeSet<>(updateReqVO.getPostIds());
        // 用户、有效关联、正式岗位依次取当前锁定读，禁止混用外层事务旧快照。
        AdminUserDO oldUser = lockUserForPostEdit(updateReqVO.getId());
        var authority = approvalAuthority.lockTenantApprovalAuthority(TenantContextHolder.getRequiredTenantId());
        UserPostSnapshot snapshot = lockAndValidateUserPosts(oldUser, targetPostIds);
        // 既有停用岗位由编辑快照校验；通用新增岗位启用校验保持原合同。
        validateUserForCreateOrUpdate(updateReqVO.getId(), updateReqVO.getUsername(),
                updateReqVO.getMobile(), updateReqVO.getEmail(), updateReqVO.getDeptId(), null);

        // 2.1 更新用户
        AdminUserDO updateObj = BeanUtils.toBean(updateReqVO, AdminUserDO.class);
        updateObj.setPostIds(targetPostIds);
        updateObj.setCanonicalUsername(canonicalizeUsername(updateReqVO.getUsername()));
        if (userMapper.update(updateObj, Wrappers.<AdminUserDO>lambdaUpdate()
                .eq(AdminUserDO::getId, updateReqVO.getId())
                .set(updateReqVO.isDeptIdSpecified() && updateReqVO.getDeptId() == null,
                        AdminUserDO::getDeptId, null)) != 1) {
            throw exception(USER_POST_WRITE_FAILED, oldUser.getId(), "用户资料更新异常");
        }
        // 2.2 更新岗位
        updateUserPost(oldUser.getId(), snapshot.postIds(), targetPostIds);
        approvalAuthority.incrementLockedAuthorityRevision(authority.tenantId(), authority.revision());

        // 3. 记录操作日志上下文
        // 省略部门表示保留；持久化后补齐实际值，避免审计将省略误记为清空。
        if (!updateReqVO.isDeptIdSpecified()) {
            updateReqVO.setDeptId(oldUser.getDeptId());
        }
        LogRecordContext.putVariable(DiffParseFunction.OLD_OBJECT, BeanUtils.toBean(oldUser, UserSaveReqVO.class));
        LogRecordContext.putVariable("user", oldUser);
    }

    private void updateUserPost(Long userId, Set<Long> dbPostIds, Set<Long> postIds) {
        // 计算新增和删除的岗位编号
        Collection<Long> createPostIds = CollUtil.subtract(postIds, dbPostIds);
        Collection<Long> deletePostIds = CollUtil.subtract(dbPostIds, postIds);
        // 执行新增和删除。对于已经授权的岗位，不用做任何处理
        if (!CollectionUtil.isEmpty(createPostIds)) {
            if (!Boolean.TRUE.equals(userPostMapper.insertBatch(convertList(createPostIds,
                    postId -> new UserPostDO().setUserId(userId).setPostId(postId))))) {
                throw exception(USER_POST_WRITE_FAILED, userId, "新增岗位关联失败");
            }
        }
        if (!CollectionUtil.isEmpty(deletePostIds)) {
            if (userPostMapper.deleteByUserIdAndPostId(userId, deletePostIds) != deletePostIds.size()) {
                throw exception(USER_POST_WRITE_FAILED, userId, "移除岗位关联行数异常");
            }
        }
    }

    private static void validateEditUserId(Long id) {
        if (id == null || id <= 0) {
            throw exception(USER_EDIT_ID_INVALID);
        }
    }

    private static void validatePostIds(Set<Long> postIds, boolean required) {
        if (postIds == null) {
            if (required) {
                throw exception(USER_POST_IDS_REQUIRED);
            }
            return;
        }
        for (Object id : postIds) {
            if (!(id instanceof Long value) || value <= 0) {
                throw exception(USER_POST_IDS_INVALID);
            }
        }
    }

    private UserPostSnapshot lockAndValidateUserPosts(AdminUserDO user, Set<Long> targetPostIds) {
        Long userId = user.getId();
        // Set<Long> 的全局 handler 会丢失小数和重复 token 信息，须校验同一锁内的原始 JSON。
        Set<Long> jsonPostIds = parseStoredPostIds(userId, userMapper.selectPostIdsForUpdate(
                TenantContextHolder.getRequiredTenantId(), userId));
        Set<Long> boundPostIds = new TreeSet<>();
        for (UserPostDO binding : userPostMapper.selectListByUserIdForUpdate(userId)) {
            if (!Objects.equals(binding.getUserId(), userId) || binding.getPostId() == null
                    || binding.getPostId() <= 0 || !boundPostIds.add(binding.getPostId())) {
                throw exception(USER_POST_BINDING_INCONSISTENT, userId, "有效关联编号非法或重复");
            }
        }
        if (!jsonPostIds.equals(boundPostIds)) {
            throw exception(USER_POST_BINDING_INCONSISTENT, userId, "JSON 岗位集合与有效关联不一致");
        }
        Set<Long> allPostIds = new TreeSet<>(boundPostIds);
        allPostIds.addAll(targetPostIds);
        Map<Long, PostDO> posts = convertMap(postMapper.selectListByIdsForUpdate(allPostIds), PostDO::getId);
        // 包括将被移除的绑定：普通编辑不得顺带治理已删或跨租户的正式绑定。
        List<PostDO> assignedPosts = new ArrayList<>();
        for (Long postId : boundPostIds) {
            PostDO post = posts.get(postId);
            if (post == null) {
                throw exception(USER_POST_BINDING_INCONSISTENT, userId, "既有岗位 " + postId + " 不存在于当前租户有效岗位中");
            }
            validatePostMetadata(userId, post);
            assignedPosts.add(post);
        }
        for (Long postId : targetPostIds) {
            if (boundPostIds.contains(postId)) {
                continue;
            }
            PostDO post = posts.get(postId);
            if (post == null) {
                throw exception(POST_NOT_FOUND);
            }
            validatePostMetadata(userId, post);
            if (!CommonStatusEnum.ENABLE.getStatus().equals(post.getStatus())) {
                throw exception(POST_NOT_ENABLE, post.getName());
            }
        }
        return new UserPostSnapshot(boundPostIds, assignedPosts);
    }

    private AdminUserDO lockUserForPostEdit(Long userId) {
        try {
            return lockUserForSessionMutation(TenantContextHolder.getRequiredTenantId(), userId);
        } catch (RuntimeException failure) {
            boolean postIdsMappingFailure = false;
            boolean jsonFailure = false;
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                postIdsMappingFailure |= cause instanceof ResultMapException && cause.getMessage() != null
                        && cause.getMessage().contains("column 'post_ids'");
                jsonFailure |= cause instanceof JsonProcessingException;
            }
            // 只归类明确的岗位列 JSON 映射错误，其他数据库/权限/事务异常保持原样。
            if (postIdsMappingFailure && jsonFailure) {
                ServiceException integrity = exception(USER_POST_BINDING_INCONSISTENT, userId, "JSON 岗位列无法解析");
                integrity.initCause(failure);
                throw integrity;
            }
            throw failure;
        }
    }

    private static Set<Long> parseStoredPostIds(Long userId, String rawPostIds) {
        // CREATE/注册既有合法未绑定表示；只有与空有效关联精确相等时才能通过后续校验。
        if (rawPostIds == null) {
            return Collections.emptySet();
        }
        Set<Long> ids = new TreeSet<>();
        try (JsonParser parser = new JsonFactory().createParser(rawPostIds)) {
            if (parser.nextToken() != JsonToken.START_ARRAY) {
                throw exception(USER_POST_BINDING_INCONSISTENT, userId, "JSON 岗位集合必须为数组");
            }
            while (parser.nextToken() != JsonToken.END_ARRAY) {
                JsonToken token = parser.currentToken();
                if (token != JsonToken.VALUE_NUMBER_INT && token != JsonToken.VALUE_STRING
                        || !parser.getText().matches("[1-9][0-9]*")) {
                    throw exception(USER_POST_BINDING_INCONSISTENT, userId, "JSON 岗位编号非法");
                }
                if (!ids.add(Long.parseLong(parser.getText()))) {
                    throw exception(USER_POST_BINDING_INCONSISTENT, userId, "JSON 岗位编号重复");
                }
            }
            if (parser.nextToken() != null) {
                throw exception(USER_POST_BINDING_INCONSISTENT, userId, "JSON 岗位集合有多余内容");
            }
            return ids;
        } catch (IOException | NumberFormatException failure) {
            ServiceException integrity = exception(USER_POST_BINDING_INCONSISTENT, userId, "JSON 岗位编号非法或超出 Long 范围");
            integrity.initCause(failure);
            throw integrity;
        }
    }

    private static void validatePostMetadata(Long userId, PostDO post) {
        if (StrUtil.isBlank(post.getName()) || (!CommonStatusEnum.ENABLE.getStatus().equals(post.getStatus())
                && !CommonStatusEnum.DISABLE.getStatus().equals(post.getStatus()))) {
            throw exception(USER_POST_BINDING_INCONSISTENT, userId, "岗位 " + post.getId() + " 名称或状态非法");
        }
    }

    private record UserPostSnapshot(Set<Long> postIds, List<PostDO> assignedPosts) {
    }

    @Override
    public void updateUserLogin(Long id, String loginIp) {
        userMapper.updateById(new AdminUserDO().setId(id).setLoginIp(loginIp).setLoginDate(LocalDateTime.now()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordUserLoginFailure(Long id) {
        AdminUserDO user = lockSignatureIdentity(id);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime windowStartTime = user.getLoginFailureWindowStartTime();
        int failureCount = Optional.ofNullable(user.getLoginFailureCount()).orElse(0);
        if (windowStartTime == null || windowStartTime.plusMinutes(USER_LOGIN_FAILURE_WINDOW_MINUTES).isBefore(now)) {
            windowStartTime = now;
            failureCount = 1;
        } else {
            failureCount++;
        }
        AdminUserDO updateObj = new AdminUserDO().setId(id)
                .setLoginFailureCount(failureCount)
                .setLoginFailureWindowStartTime(windowStartTime);
        if (failureCount >= USER_LOGIN_FAILURE_LOCK_THRESHOLD) {
            updateObj.setLoginLocked(1);
            updateObj.setLoginLockedTime(now);
        }
        userMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void resetUserLoginFailure(Long id) {
        lockSignatureIdentity(id);
        userMapper.update(null, Wrappers.lambdaUpdate(AdminUserDO.class)
                .eq(AdminUserDO::getId, id)
                .set(AdminUserDO::getLoginFailureCount, 0)
                .set(AdminUserDO::getLoginFailureWindowStartTime, null)
                .set(AdminUserDO::getLoginLocked, 0)
                .set(AdminUserDO::getLoginLockedTime, null));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = SYSTEM_USER_TYPE, subType = SYSTEM_USER_UNLOCK_SUB_TYPE, bizNo = "{{#id}}",
            success = SYSTEM_USER_UNLOCK_SUCCESS)
    public void resetUserLoginFailure(Long id, String reason) {
        if (StrUtil.isBlank(reason)) {
            throw exception(USER_UNLOCK_REASON_REQUIRED);
        }
        AdminUserDO user = lockSignatureIdentity(id);
        resetUserLoginFailure(id);
        LogRecordContext.putVariable("user", user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, noRollbackFor = ServiceException.class)
    public AdminUserDO reauthenticateForSignature(Long id, String rawPassword) {
        AdminUserDO user = userMapper.selectByIdForUpdate(id);
        if (user == null) {
            throw exception(USER_NOT_EXISTS);
        }
        if (CommonStatusEnum.isDisable(user.getStatus())) {
            throw exception(ESIGN_IDENTITY_DISABLED);
        }
        if (SignatureCredentialPolicy.isPin(user.getSignatureCredentialType())) {
            if (!SignatureCredentialPolicy.validPin(rawPassword)
                    || !isPasswordMatch(rawPassword, SignatureCredentialPolicy.credentialHash("PIN", user.getSignaturePinHash(), null)))
                throw exception(ESIGN_IDENTITY_BAD_CREDENTIALS);
            return user;
        }
        if (isLoginLockActive(user, LocalDateTime.now())) {
            throw exception(ESIGN_IDENTITY_LOCKED);
        }
        if (Objects.equals(user.getLoginLocked(), 1)) {
            resetUserLoginFailure(id);
            user.setLoginFailureCount(0);
            user.setLoginFailureWindowStartTime(null);
            user.setLoginLocked(0);
            user.setLoginLockedTime(null);
        }
        if (!isPasswordMatch(rawPassword, user.getPassword())) {
            recordUserLoginFailure(user.getId());
            throw exception(ESIGN_IDENTITY_BAD_CREDENTIALS);
        }
        if (Objects.equals(user.getPasswordCredentialStatus(), "INITIAL")
                || Objects.equals(user.getPasswordCredentialStatus(), "RESET_REQUIRED")) {
            throw exception(ESIGN_CREDENTIAL_CHANGE_REQUIRED);
        }
        if (AdminUserPasswordPolicy.isExpired(user.getPasswordUpdateTime(), LocalDateTime.now(),
                configApi.getConfigValueByKey(PasswordMaxAgeConfig.KEY))) {
            throw exception(ESIGN_CREDENTIAL_EXPIRED);
        }
        resetUserLoginFailure(id);
        return user;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateUserProfile(Long id, UserProfileUpdateReqVO reqVO) {
        lockSignatureIdentity(id);
        // 校验正确性
        validateUserExists(id);
        validateEmailUnique(id, reqVO.getEmail());
        validateMobileUnique(id, reqVO.getMobile());
        // 执行更新
        if (userMapper.update(new AdminUserDO(), Wrappers.<AdminUserDO>lambdaUpdate()
                .eq(AdminUserDO::getId, id)
                .set(reqVO.getNickname() != null, AdminUserDO::getNickname, reqVO.getNickname())
                .set(reqVO.getEmail() != null, AdminUserDO::getEmail, reqVO.getEmail())
                .set(reqVO.getMobile() != null, AdminUserDO::getMobile, reqVO.getMobile())
                .set(reqVO.getSex() != null, AdminUserDO::getSex, reqVO.getSex())
                .set(reqVO.getAvatar() != null, AdminUserDO::getAvatar, reqVO.getAvatar())) != 1) {
            throw new IllegalStateException("SIGNATURE_USER_PROFILE_UPDATE_ROW_COUNT");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateUserPassword(Long id, UserProfileUpdatePasswordReqVO reqVO) {
        AdminUserDO user = lockUserForSessionMutation(TenantContextHolder.getRequiredTenantId(), id);
        if (!isPasswordMatch(reqVO.getOldPassword(), user.getPassword())) {
            throw exception(USER_PASSWORD_FAILED);
        }
        validatePasswordStrength(reqVO.getNewPassword());
        // 自助改密允许复用当前和历史密码，仍校验旧密码、强度并保留变更记录。
        // 执行更新
        AdminUserDO updateObj = new AdminUserDO().setId(id);
        savePasswordHistory(user, "SELF_CHANGE");
        updateObj.setPassword(encodePassword(reqVO.getNewPassword())); // 加密密码
        updateObj.setPasswordUpdateTime(LocalDateTime.now());
        updateObj.setPasswordCredentialStatus("ACTIVE");
        if (userMapper.updateById(updateObj) != 1) throw new IllegalStateException("SIGNATURE_PASSWORD_UPDATE_ROW_COUNT");
        oauth2TokenService.removeAccessToken(id, UserTypeEnum.ADMIN.getValue());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = SYSTEM_USER_TYPE, subType = SYSTEM_USER_UPDATE_PASSWORD_SUB_TYPE, bizNo = "{{#id}}",
            success = SYSTEM_USER_UPDATE_PASSWORD_SUCCESS)
    public void updateUserPassword(Long id, String password) {
        // 1. 校验用户存在
        AdminUserDO user = lockUserForSessionMutation(TenantContextHolder.getRequiredTenantId(), id);
        validatePasswordStrength(password);

        // 2. 更新密码
        AdminUserDO updateObj = new AdminUserDO();
        updateObj.setId(id);
        savePasswordHistory(user, "ADMIN_RESET");
        updateObj.setPassword(encodePassword(password)); // 加密密码
        updateObj.setPasswordUpdateTime(LocalDateTime.now());
        updateObj.setPasswordCredentialStatus("RESET_REQUIRED");
        if (userMapper.updateById(updateObj) != 1) throw new IllegalStateException("SIGNATURE_PASSWORD_UPDATE_ROW_COUNT");
        oauth2TokenService.removeAccessToken(id, UserTypeEnum.ADMIN.getValue());

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("targetNickname", user.getNickname());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateUserStatus(Long id, Integer status) {
        // 校验用户存在
        AdminUserDO user = lockUserForSessionMutation(TenantContextHolder.getRequiredTenantId(), id);
        var authority = approvalAuthority.lockTenantApprovalAuthority(TenantContextHolder.getRequiredTenantId());
        if (CommonStatusEnum.isEnable(status) && user.getLifecycleDeactivatedTime() != null) {
            throw exception(USER_LIFECYCLE_DEACTIVATED_ENABLE_FORBIDDEN, user.getLifecycleDocumentNo());
        }
        // 更新状态
        AdminUserDO updateObj = new AdminUserDO();
        updateObj.setId(id);
        updateObj.setStatus(status);
        if (userMapper.updateById(updateObj) != 1) throw new IllegalStateException("APPROVAL_USER_UPDATE_ROW_COUNT");

        approvalAuthority.incrementLockedAuthorityRevision(authority.tenantId(), authority.revision());

        // 如果是禁用用户，则删除其 Token 信息
        if (CommonStatusEnum.isDisable(status)) {
            supervisorService.releaseAssignments(List.of(id), "账号停用");
            oauth2TokenService.removeAccessToken(id, UserTypeEnum.ADMIN.getValue());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void recordUserLifecycleDeactivation(UserLifecycleDeactivateReqVO reqVO) {
        AdminUserDO user = lockUserForSessionMutation(TenantContextHolder.getRequiredTenantId(), reqVO.getId());
        var authority = approvalAuthority.lockTenantApprovalAuthority(TenantContextHolder.getRequiredTenantId());
        if (user.getLifecycleDeactivatedTime() != null) {
            throw exception(USER_LIFECYCLE_ALREADY_DEACTIVATED, user.getLifecycleDocumentNo());
        }
        String documentType = StrUtil.trim(reqVO.getDocumentType());
        String documentNo = StrUtil.trim(reqVO.getDocumentNo());
        validateLifecycleDeactivationRequest(documentType, documentNo, reqVO.getDocumentTime(), reqVO.getEffectiveTime());

        boolean due = !reqVO.getEffectiveTime().isAfter(LocalDateTime.now());
        LocalDateTime updatedAt = LocalDateTime.now();
        var updateWrapper = Wrappers.lambdaUpdate(AdminUserDO.class)
                .eq(AdminUserDO::getId, user.getId())
                .set(AdminUserDO::getLifecycleDocumentType, documentType)
                .set(AdminUserDO::getLifecycleDocumentNo, documentNo)
                .set(AdminUserDO::getLifecycleDocumentTime, reqVO.getDocumentTime())
                .set(AdminUserDO::getLifecycleEffectiveTime, reqVO.getEffectiveTime())
                .set(AdminUserDO::getLifecycleDeactivatedTime, due ? reqVO.getEffectiveTime() : null)
                .set(AdminUserDO::getUpdateTime, updatedAt);
        if (due) {
            updateWrapper.set(AdminUserDO::getStatus, CommonStatusEnum.DISABLE.getStatus());
        }
        if (userMapper.update(null, updateWrapper) != 1) throw new IllegalStateException("USER_LIFECYCLE_UPDATE_ROW_COUNT");
        if (due) supervisorService.releaseAssignments(List.of(user.getId()), "离职/转岗生效：" + documentNo);
        approvalAuthority.incrementLockedAuthorityRevision(authority.tenantId(), authority.revision());
        if (due && !CommonStatusEnum.isDisable(user.getStatus())) {
            oauth2TokenService.removeAccessToken(user.getId(), UserTypeEnum.ADMIN.getValue());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int processDueLifecycleDeactivations(LocalDateTime now, int limit) {
        if (now == null) {
            throw exception(USER_LIFECYCLE_PROCESS_TIME_REQUIRED);
        }
        if (limit <= 0) {
            throw exception(USER_LIFECYCLE_PROCESS_LIMIT_INVALID);
        }
        List<AdminUserDO> users = userMapper.selectListByPendingLifecycleDeactivation(now, limit).stream()
                .sorted(Comparator.comparing(AdminUserDO::getId)).map(user -> lockSignatureIdentity(user.getId())).toList();
        if (users.isEmpty()) return 0;
        var authority = approvalAuthority.lockTenantApprovalAuthority(TenantContextHolder.getRequiredTenantId());
        int processedCount = 0;
        for (AdminUserDO user : users) {
            if (user.getLifecycleDeactivatedTime() != null
                    || user.getLifecycleDocumentType() == null || user.getLifecycleDocumentNo() == null
                    || user.getLifecycleEffectiveTime() == null || user.getLifecycleEffectiveTime().isAfter(now)) {
                continue;
            }
            if (applyLifecycleDeactivation(user)) {
                processedCount++;
            }
        }
        if (processedCount > 0) {
            approvalAuthority.incrementLockedAuthorityRevision(authority.tenantId(), authority.revision());
        }
        return processedCount;
    }

    @Override
    public AdminUserDO lockUserForSessionMutation(Long tenantId, Long userId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new IllegalStateException("User session mutation requires an existing writable Spring transaction");
        }
        if (tenantId == null || !Objects.equals(tenantId, TenantContextHolder.getTenantId())) {
            throw new IllegalStateException("User session mutation requires a matching explicit tenant");
        }
        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException("User session mutation requires a positive user ID");
        }
        AdminUserDO user = userMapper.selectPermissionSubjectForUpdate(tenantId, userId);
        if (user == null) {
            throw exception(USER_NOT_EXISTS);
        }
        return user;
    }

    private boolean applyLifecycleDeactivation(AdminUserDO user) {
        int updatedCount = userMapper.update(null, Wrappers.lambdaUpdate(AdminUserDO.class)
                .eq(AdminUserDO::getId, user.getId())
                .isNull(AdminUserDO::getLifecycleDeactivatedTime)
                .set(AdminUserDO::getStatus, CommonStatusEnum.DISABLE.getStatus())
                .set(AdminUserDO::getLifecycleDeactivatedTime, user.getLifecycleEffectiveTime())
                .set(AdminUserDO::getUpdateTime, LocalDateTime.now()));
        if (updatedCount <= 0) {
            return false;
        }
        supervisorService.releaseAssignments(List.of(user.getId()), "离职/转岗定时生效：" + user.getLifecycleDocumentNo());
        if (!CommonStatusEnum.isDisable(user.getStatus())) {
            oauth2TokenService.removeAccessToken(user.getId(), UserTypeEnum.ADMIN.getValue());
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = SYSTEM_USER_TYPE, subType = SYSTEM_USER_DELETE_SUB_TYPE, bizNo = "{{#id}}",
            success = SYSTEM_USER_DELETE_SUCCESS)
    public void deleteUser(Long id) {
        // 1. 校验用户存在
        AdminUserDO user = lockSignatureIdentity(id);
        var authority = approvalAuthority.lockTenantApprovalAuthority(TenantContextHolder.getRequiredTenantId());

        // 与删除账号同一事务解除所有主管配置，不转移已有审批。
        supervisorService.releaseAssignments(List.of(id), "删除账号");
        // 2.1 删除用户
        userMapper.deleteById(id);
        // 2.2 删除用户关联数据
        permissionService.processUserDeleted(id);
        // 2.2 删除用户岗位
        userPostMapper.deleteByUserId(id);
        approvalAuthority.incrementLockedAuthorityRevision(authority.tenantId(), authority.revision());

        // 3. 记录操作日志上下文
        LogRecordContext.putVariable("user", user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUserList(List<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            throw exception(USER_DELETE_LIST_IS_EMPTY);
        }
        ids.stream().distinct().sorted().forEach(this::lockSignatureIdentity);
        var authority = approvalAuthority.lockTenantApprovalAuthority(TenantContextHolder.getRequiredTenantId());
        supervisorService.releaseAssignments(ids, "批量删除账号");
        // 1. 批量删除用户
        userMapper.deleteByIds(ids);

        // 2. 批量删除用户关联数据
        ids.forEach(id -> {
            permissionService.processUserDeleted(id);
            userPostMapper.deleteByUserId(id);
        });
        approvalAuthority.incrementLockedAuthorityRevision(authority.tenantId(), authority.revision());
    }

    @Override
    public AdminUserDO getUserByUsername(String username) {
        return userMapper.selectByUsername(username);
    }

    @Override
    public AdminUserDO getUserByMobile(String mobile) {
        return userMapper.selectByMobile(mobile);
    }

    @Override
    public PageResult<AdminUserDO> getUserPage(UserPageReqVO reqVO) {
        // 如果有角色编号，查询角色对应的用户编号
        Set<Long> userIds = null;
        if (reqVO.getRoleId() != null) {
            userIds = permissionService.getUserRoleIdListByRoleId(singleton(reqVO.getRoleId()));
            if (CollUtil.isEmpty(userIds)) {
                return PageResult.empty();
            }
        }

        if (reqVO.getPostId() != null) {
            Set<Long> postUserIds = convertSet(userPostMapper.selectListByPostIds(singleton(reqVO.getPostId())), UserPostDO::getUserId);
            if (userIds == null) userIds = postUserIds;
            else { userIds = new HashSet<>(userIds); userIds.retainAll(postUserIds); }
            if (CollUtil.isEmpty(userIds)) return PageResult.empty();
        }
        List<Set<Long>> fixedUserScopes = new ArrayList<>();
        if (reqVO.getScopeRoleId() != null) fixedUserScopes.add(permissionService.getUserRoleIdListByRoleId(singleton(reqVO.getScopeRoleId())));
        if (reqVO.getScopePostId() != null) fixedUserScopes.add(convertSet(userPostMapper.selectListByPostIds(singleton(reqVO.getScopePostId())), UserPostDO::getUserId));
        if (reqVO.getIds() != null) fixedUserScopes.add(new HashSet<>(reqVO.getIds()));
        for (Set<Long> scope : fixedUserScopes) {
            if (userIds == null) userIds = new HashSet<>(scope);
            else { userIds = new HashSet<>(userIds); userIds.retainAll(scope); }
            if (userIds.isEmpty()) return PageResult.empty();
        }
        Set<Long> deptIds = reqVO.getDeptId() != null && Boolean.FALSE.equals(reqVO.getIncludeChildDepts())
                ? new HashSet<>(singleton(reqVO.getDeptId())) : getDeptCondition(reqVO.getDeptId());
        boolean hasDepartmentFilter = reqVO.getDeptId() != null;
        if (CollUtil.isNotEmpty(reqVO.getDeptIds())) {
            Set<Long> selectedDeptIds = new HashSet<>();
            for (Long selectedDeptId : reqVO.getDeptIds()) {
                if (Boolean.FALSE.equals(reqVO.getIncludeChildDepts())) selectedDeptIds.add(selectedDeptId);
                else selectedDeptIds.addAll(getDeptCondition(selectedDeptId));
            }
            if (hasDepartmentFilter) deptIds.retainAll(selectedDeptIds);
            else deptIds = selectedDeptIds;
            if (deptIds.isEmpty()) return PageResult.empty();
            hasDepartmentFilter = true;
        }
        if (reqVO.getScopeDeptId() != null) {
            Set<Long> scope = getDeptCondition(reqVO.getScopeDeptId());
            if (!hasDepartmentFilter) deptIds = scope;
            else deptIds.retainAll(scope);
            if (deptIds.isEmpty()) return PageResult.empty();
        }
        Set<Long> excludedUserIds = Collections.emptySet();
        if (hasDepartmentFilter && ("LEADER".equals(reqVO.getDeptLeaderMode())
                || "MEMBER".equals(reqVO.getDeptLeaderMode()))) {
            Set<Long> leaderIds = new HashSet<>(convertSet(deptService.getDeptList(deptIds), DeptDO::getLeaderUserId));
            leaderIds.remove(null);
            if ("LEADER".equals(reqVO.getDeptLeaderMode())) {
                if (userIds == null) userIds = leaderIds;
                else { userIds = new HashSet<>(userIds); userIds.retainAll(leaderIds); }
                if (CollUtil.isEmpty(userIds)) return PageResult.empty();
                // Department heads may belong to a different home department. Only the fixed business scope still applies.
                Set<Long> leaderHomeDeptScope = reqVO.getScopeDeptId() == null
                        ? Collections.emptySet() : getDeptCondition(reqVO.getScopeDeptId());
                return userMapper.selectPage(reqVO, leaderHomeDeptScope, userIds);
            }
            excludedUserIds = leaderIds;
        }
        return excludedUserIds.isEmpty() ? userMapper.selectPage(reqVO, deptIds, userIds)
                : userMapper.selectPage(reqVO, deptIds, userIds, excludedUserIds);
    }

    @Override
    public AdminUserDO getUser(Long id) {
        return userMapper.selectById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserEditRespVO getUserForUpdate(Long id) {
        validateEditUserId(id);
        AdminUserDO user = lockUserForPostEdit(id);
        UserPostSnapshot snapshot = lockAndValidateUserPosts(user, Collections.emptySet());
        UserEditRespVO response = UserConvert.INSTANCE.convertForUpdate(user, snapshot.assignedPosts());
        response.setYintaiAdminUsernameAllowed(isYintaiAdministrator(user));
        DeptDO dept = deptService.getDept(user.getDeptId());
        if (dept != null) {
            response.setDeptName(dept.getName());
        }
        return response;
    }

    @Override
    public List<AdminUserDO> getUserListByDeptIds(Collection<Long> deptIds) {
        if (CollUtil.isEmpty(deptIds)) {
            return Collections.emptyList();
        }
        return userMapper.selectListByDeptIds(deptIds);
    }

    @Override
    public List<AdminUserDO> getUserListByPostIds(Collection<Long> postIds) {
        if (CollUtil.isEmpty(postIds)) {
            return Collections.emptyList();
        }
        Set<Long> userIds = convertSet(userPostMapper.selectListByPostIds(postIds), UserPostDO::getUserId);
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyList();
        }
        return userMapper.selectByIds(userIds);
    }

    @Override
    public List<AdminUserDO> getUserList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return userMapper.selectByIds(ids);
    }

    @Override
    public void validateUserList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        // 获得岗位信息
        List<AdminUserDO> users = userMapper.selectByIds(ids);
        Map<Long, AdminUserDO> userMap = CollectionUtils.convertMap(users, AdminUserDO::getId);
        // 校验
        ids.forEach(id -> {
            AdminUserDO user = userMap.get(id);
            if (user == null) {
                throw exception(USER_NOT_EXISTS);
            }
            if (!CommonStatusEnum.ENABLE.getStatus().equals(user.getStatus())) {
                throw exception(USER_IS_DISABLE, user.getNickname());
            }
        });
    }

    @Override
    public List<AdminUserDO> getUserListByNickname(String nickname) {
        return userMapper.selectListByNickname(nickname);
    }

    @Override
    public List<AdminUserDO> getGenericAccountUserList() {
        return userMapper.selectList().stream()
                .filter(user -> AdminUserGenericAccountPolicy.isGenericUsername(user.getUsername()))
                .toList();
    }

    /**
     * 获得部门条件：查询指定部门的子部门编号们，包括自身
     *
     * @param deptId 部门编号
     * @return 部门编号集合
     */
    private Set<Long> getDeptCondition(Long deptId) {
        if (deptId == null) {
            return Collections.emptySet();
        }
        Set<Long> deptIds = convertSet(deptService.getChildDeptList(deptId), DeptDO::getId);
        deptIds.add(deptId); // 包括自身
        return deptIds;
    }

    private AdminUserDO validateUserForCreateOrUpdate(Long id, String username, String mobile, String email,
                                               Long deptId, Set<Long> postIds) {
        // 关闭数据权限，避免因为没有数据权限，查询不到数据，进而导致唯一校验不正确
        return DataPermissionUtils.executeIgnore(() -> {
            // 校验用户存在
            AdminUserDO user = validateUserExists(id);
            // 校验用户名不是通用账户
            validateGenericAccountUsername(user, username);
            // 校验用户名唯一
            validateUsernameUnique(id, username);
            // 校验手机号唯一
            validateMobileUnique(id, mobile);
            // 校验邮箱唯一
            validateEmailUnique(id, email);
            // 校验部门处于开启状态
            deptService.validateDeptList(CollectionUtils.singleton(deptId));
            // 校验岗位处于开启状态
            postService.validatePostList(postIds);
            return user;
        });
    }

    @VisibleForTesting
    AdminUserDO validateUserExists(Long id) {
        if (id == null) {
            return null;
        }
        AdminUserDO user = userMapper.selectById(id);
        if (user == null) {
            throw exception(USER_NOT_EXISTS);
        }
        return user;
    }

    @VisibleForTesting
    void validateGenericAccountUsername(String username) {
        if (AdminUserGenericAccountPolicy.isGenericUsername(username)) {
            throw exception(USER_GENERIC_ACCOUNT_FORBIDDEN, StrUtil.trim(username));
        }
    }

    @VisibleForTesting
    void validateGenericAccountUsername(AdminUserDO user, String username) {
        if ("admin".equals(username) && isYintaiAdministrator(user)) {
            return;
        }
        validateGenericAccountUsername(username);
    }

    private boolean isYintaiAdministrator(AdminUserDO user) {
        return user != null && YintaiAdminAccountPolicy.TENANT_ID.equals(TenantContextHolder.getTenantId())
                && YintaiAdminAccountPolicy.TENANT_ID.equals(user.getTenantId())
                && YintaiAdminAccountPolicy.isAdministrator(user,
                        tenantService.getTenant(YintaiAdminAccountPolicy.TENANT_ID));
    }

    @VisibleForTesting
    void validateUsernameUnique(Long id, String username) {
        if (StrUtil.isBlank(username)) {
            return;
        }
        AdminUserDO user = userMapper.selectByCanonicalUsernameIncludingDeleted(
                TenantContextHolder.getTenantId(), canonicalizeUsername(username));
        if (user == null) {
            return;
        }
        // 如果 id 为空，说明不用比较是否为相同 id 的用户
        if (id == null) {
            throw exception(USER_USERNAME_EXISTS);
        }
        if (!user.getId().equals(id)) {
            throw exception(USER_USERNAME_EXISTS);
        }
    }

    @VisibleForTesting
    void validateEmailUnique(Long id, String email) {
        if (StrUtil.isBlank(email)) {
            return;
        }
        AdminUserDO user = userMapper.selectByEmail(email);
        if (user == null) {
            return;
        }
        // 如果 id 为空，说明不用比较是否为相同 id 的用户
        if (id == null) {
            throw exception(USER_EMAIL_EXISTS);
        }
        if (!user.getId().equals(id)) {
            throw exception(USER_EMAIL_EXISTS);
        }
    }

    @VisibleForTesting
    void validateMobileUnique(Long id, String mobile) {
        if (StrUtil.isBlank(mobile)) {
            return;
        }
        AdminUserDO user = userMapper.selectByMobile(mobile);
        if (user == null) {
            return;
        }
        // 如果 id 为空，说明不用比较是否为相同 id 的用户
        if (id == null) {
            throw exception(USER_MOBILE_EXISTS);
        }
        if (!user.getId().equals(id)) {
            throw exception(USER_MOBILE_EXISTS);
        }
    }

    /**
     * 校验旧密码
     * @param id          用户 id
     * @param oldPassword 旧密码
     */
    @Override
    @VisibleForTesting
    public void validateOldPassword(Long id, String oldPassword) {
        AdminUserDO user = userMapper.selectById(id);
        if (user == null) {
            throw exception(USER_NOT_EXISTS);
        }
        validateOldPassword(user, oldPassword);
    }

    private void validateOldPassword(AdminUserDO user, String oldPassword) {
        if (!isPasswordMatch(oldPassword, user.getPassword())) {
            throw exception(USER_PASSWORD_FAILED);
        }
    }

    @VisibleForTesting
    void validatePasswordStrength(String password) {
        if (!AdminUserPasswordPolicy.isStrong(password)) {
            throw exception(USER_PASSWORD_STRENGTH_INVALID);
        }
    }

    @VisibleForTesting
    static String canonicalizeUsername(String username) {
        if (StrUtil.isBlank(username)) {
            return username;
        }
        return Normalizer.normalize(StrUtil.trim(username), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @LogRecord(type = SYSTEM_USER_TYPE, subType = "锁定用户", bizNo = "{{#id}}",
            success = "锁定了用户【{{#user.nickname}}】30分钟，原因：{{#reason}}")
    public void lockUser(Long id, String reason) {
        if (StrUtil.isBlank(reason)) {
            throw new IllegalArgumentException("锁定原因不能为空");
        }
        AdminUserDO user = lockSignatureIdentity(id);
        userMapper.updateById(new AdminUserDO().setId(id)
                .setLoginLocked(1).setLoginLockedTime(LocalDateTime.now()));
        LogRecordContext.putVariable("user", user);
    }

    public static boolean isLoginLockActive(AdminUserDO user, LocalDateTime now) {
        return remainingLoginLockMinutes(user, now) > 0;
    }

    public static long remainingLoginLockMinutes(AdminUserDO user, LocalDateTime now) {
        if (!Objects.equals(user.getLoginLocked(), 1) || user.getLoginLockedTime() == null) {
            return 0;
        }
        LocalDateTime unlockTime = user.getLoginLockedTime().plusMinutes(USER_LOGIN_LOCK_MINUTES);
        // 不足一分钟按一分钟提示，避免仍在锁定时显示 0 分钟。
        return unlockTime.isAfter(now) ? Duration.between(now, unlockTime).minusNanos(1).toMinutes() + 1 : 0;
    }

    private void savePasswordHistory(AdminUserDO user, String sourceType) {
        if (StrUtil.isBlank(user.getPassword())) {
            throw exception(USER_PASSWORD_FAILED);
        }
        passwordHistoryMapper.insert(AdminUserPasswordHistoryDO.builder()
                .userId(user.getId())
                .passwordHash(user.getPassword())
                .changedAt(LocalDateTime.now())
                .sourceType(sourceType)
                .build());
    }

    @VisibleForTesting
    void validateLifecycleDeactivationRequest(String documentType, String documentNo,
                                              LocalDateTime documentTime, LocalDateTime effectiveTime) {
        if (StrUtil.isBlank(documentType) || StrUtil.isBlank(documentNo)
                || documentTime == null || effectiveTime == null) {
            throw exception(USER_LIFECYCLE_DOCUMENT_REQUIRED);
        }
        if (!UserLifecycleDocumentTypeEnum.isValid(documentType)) {
            throw exception(USER_LIFECYCLE_DOCUMENT_TYPE_INVALID, documentType);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class) // 添加事务，异常则回滚所有导入
    public UserImportRespVO importUserList(List<UserImportExcelVO> importUsers, boolean isUpdateSupport) {
        return importUserList(importUsers, isUpdateSupport, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserImportRespVO importUserList(List<UserImportExcelVO> importUsers, boolean isUpdateSupport, String initialPassword) {
        // 1.1 参数校验
        if (CollUtil.isEmpty(importUsers)) {
            throw exception(USER_IMPORT_LIST_IS_EMPTY);
        }
        // Only new accounts need the tenant's initial password. Existing-account imports
        // must remain usable even when that tenant has no initial-password configuration.
        boolean hasNewUsers = importUsers.stream().anyMatch(row ->
                userMapper.selectByCanonicalUsernameIncludingDeleted(TenantContextHolder.getRequiredTenantId(),
                        canonicalizeUsername(row.getUsername())) == null);
        String initPassword = hasNewUsers
                ? (StrUtil.isEmpty(initialPassword) ? configApi.getConfigValueByKey(USER_INIT_PASSWORD_KEY) : initialPassword)
                : null;
        if (hasNewUsers) {
            if (StrUtil.isEmpty(initPassword)) {
                throw exception(USER_IMPORT_INIT_PASSWORD);
            }
            validatePasswordStrength(initPassword);
        }

        // 同一部门只能有一名负责人；在写入账号和组织之前拒绝文件内相互冲突的声明。
        Map<String, String> requestedLeaders = new LinkedHashMap<>();
        for (UserImportExcelVO row : importUsers) {
            for (String path : UserDepartmentPath.parseLeaderPaths(row.getLeaderDeptPaths())) {
                String username = canonicalizeUsername(row.getUsername());
                String previous = requestedLeaders.putIfAbsent(path, username);
                if (previous != null && !previous.equals(username)) {
                    throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                            "部门[" + path + "]在文件中配置了多名负责人");
                }
            }
        }
        // 2. 遍历，逐个创建 or 更新
        importUsers.stream().map(row -> userMapper.selectByCanonicalUsernameIncludingDeleted(
                        TenantContextHolder.getRequiredTenantId(), canonicalizeUsername(row.getUsername())))
                .filter(Objects::nonNull).filter(row -> !Boolean.TRUE.equals(row.getDeleted()))
                .map(AdminUserDO::getId).distinct().sorted().forEach(this::lockSignatureIdentity);
        var authority = approvalAuthority.lockTenantApprovalAuthority(TenantContextHolder.getRequiredTenantId());
        approvalAuthority.incrementLockedAuthorityRevision(authority.tenantId(), authority.revision());
        // 在租户组织锁内解析名称，避免并发导入重复创建；只查当前租户，不沿用源部门编号。
        Map<String, List<DeptDO>> importDepartments = !requestedLeaders.isEmpty() || importUsers.stream()
                .anyMatch(row -> StrUtil.isNotBlank(row.getDeptName()) || StrUtil.isNotBlank(row.getDeptPath()))
                ? DataPermissionUtils.executeIgnore(() -> deptService.getDeptList(
                        new cn.iocoder.yudao.module.system.controller.admin.dept.vo.dept.DeptListReqVO()))
                    .stream().collect(java.util.stream.Collectors.groupingBy(DeptDO::getName))
                : new HashMap<>();
        for (UserImportExcelVO row : importUsers) {
            if (StrUtil.isNotBlank(row.getDeptPath())) {
                row.setDeptId(UserDepartmentPath.resolve(row.getDeptPath(), row.getDeptName(),
                        importDepartments, deptService, false));
                continue;
            }
            if (StrUtil.isBlank(row.getDeptName())) continue;
            List<DeptDO> matches = importDepartments.getOrDefault(row.getDeptName(), List.of());
            if (matches.size() > 1) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                        "用户[" + row.getUsername() + "]的部门[" + row.getDeptName()
                                + "]在目标租户中存在重名，请使用导入模板明确填写目标部门编号");
            }
            if (matches.isEmpty()) {
                throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                        "用户[" + row.getUsername() + "]的部门[" + row.getDeptName()
                                + "]不存在，文件缺少部门路径，无法恢复组织层级，请从源租户重新导出");
            }
            row.setDeptId(matches.get(0).getId());
        }
        UserImportRespVO respVO = UserImportRespVO.builder().createUsernames(new ArrayList<>())
                .updateUsernames(new ArrayList<>()).failureUsernames(new LinkedHashMap<>()).build();
        Map<Long, UserImportExcelVO> successfulRows = new LinkedHashMap<>();
        AtomicInteger index = new AtomicInteger(1);
        importUsers.forEach(importUser -> {
            int currentIndex = index.getAndIncrement();
            AdminUserDO existUser = userMapper.selectByCanonicalUsernameIncludingDeleted(
                    TenantContextHolder.getTenantId(), canonicalizeUsername(importUser.getUsername()));
            // 2.1.1 校验字段是否符合要求
            try {
                ValidationUtils.validate(BeanUtils.toBean(importUser, UserSaveReqVO.class)
                        .setId(existUser == null ? null : existUser.getId())
                        .setPassword(existUser == null ? initPassword : null));
            } catch (ConstraintViolationException ex) {
                String key = StrUtil.blankToDefault(importUser.getUsername(), "第 " + currentIndex + " 行");
                respVO.getFailureUsernames().put(key, ex.getMessage());
                return;
            }
            // 2.1.2 校验，判断是否有不符合的原因
            try {
                validateGenericAccountUsername(importUser.getUsername());
                validateUserForCreateOrUpdate(existUser != null && !Boolean.TRUE.equals(existUser.getDeleted())
                                && isUpdateSupport ? existUser.getId() : null, null, importUser.getMobile(), importUser.getEmail(),
                        importUser.getDeptId(), null);
            } catch (ServiceException ex) {
                respVO.getFailureUsernames().put(importUser.getUsername(), ex.getMessage());
                return;
            }

            // 2.2.1 按规范化账号判断是否已存在，避免大小写、首尾空格、Unicode 表示差异绕过账号唯一性

            if (existUser != null && Boolean.TRUE.equals(existUser.getDeleted())) {
                respVO.getFailureUsernames().put(importUser.getUsername(), USER_USERNAME_EXISTS.getMsg());
                return;
            }
            if (existUser == null) {
                validateAccountQuota();
                resolveImportDepartment(importUser, importDepartments);
                AdminUserDO createdUser = BeanUtils.toBean(importUser, AdminUserDO.class)
                        .setCanonicalUsername(canonicalizeUsername(importUser.getUsername()))
                        .setPassword(encodePassword(initPassword))
                        .setPasswordUpdateTime(LocalDateTime.now())
                        .setPasswordCredentialStatus("RESET_REQUIRED")
                        .setPostIds(new HashSet<>()); // 设置默认密码及空岗位编号数组
                if (userMapper.insert(createdUser) != 1) throw new IllegalStateException("USER_IMPORT_CREATE_ROW_COUNT");
                respVO.getCreateUsernames().add(importUser.getUsername());
                successfulRows.put(createdUser.getId(), importUser);
                return;
            }
            // 2.2.2 如果存在，判断是否允许更新
            if (!isUpdateSupport) {
                respVO.getFailureUsernames().put(importUser.getUsername(), USER_USERNAME_EXISTS.getMsg());
                return;
            }
            resolveImportDepartment(importUser, importDepartments);
            AdminUserDO updateUser = BeanUtils.toBean(importUser, AdminUserDO.class);
            updateUser.setId(existUser.getId());
            updateUser.setCanonicalUsername(canonicalizeUsername(importUser.getUsername()));
            if (userMapper.updateById(updateUser) != 1) throw new IllegalStateException("USER_IMPORT_UPDATE_ROW_COUNT");
            if (CommonStatusEnum.isDisable(updateUser.getStatus())) {
                supervisorService.releaseAssignments(List.of(updateUser.getId()), "导入更新停用账号");
                oauth2TokenService.removeAccessToken(updateUser.getId(), UserTypeEnum.ADMIN.getValue());
            }
            respVO.getUpdateUsernames().add(importUser.getUsername());
            successfulRows.put(updateUser.getId(), importUser);
        });
        restoreImportedDepartmentLeaders(successfulRows, importDepartments, isUpdateSupport);
        successfulRows.keySet().forEach(userId -> signatureAuthorization.authorizeProvisionedUser(
                userId, "用户导入自动授予电子签名授权"));
        return respVO;
    }

    private void restoreImportedDepartmentLeaders(Map<Long, UserImportExcelVO> successfulRows,
                                                   Map<String, List<DeptDO>> departments,
                                                   boolean updateSupport) {
        // 先完成用户写入，再用目标租户的账号和部门路径建立关系；跳过或失败的账号不修改组织。
        for (var entry : successfulRows.entrySet()) {
            Long leaderId = entry.getKey();
            UserImportExcelVO row = entry.getValue();
            List<String> paths = UserDepartmentPath.parseLeaderPaths(row.getLeaderDeptPaths());
            if (paths.isEmpty()) continue;
            supervisorService.validateSupervisor(leaderId);
            for (String path : paths) {
                Long id = UserDepartmentPath.resolve(path, null, departments, deptService, true);
                DeptDO dept = departments.values().stream().flatMap(Collection::stream)
                        .filter(value -> id.equals(value.getId())).findFirst().orElseThrow();
                if (leaderId.equals(dept.getLeaderUserId())) continue;
                if (dept.getLeaderUserId() != null && !updateSupport) {
                    throw cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException(
                            "部门[" + path + "]已有其他负责人，请核对后勾选更新已有用户再导入");
                }
                var request = BeanUtils.toBean(dept,
                        cn.iocoder.yudao.module.system.controller.admin.dept.vo.dept.DeptSaveReqVO.class);
                request.setLeaderUserId(leaderId);
                ValidationUtils.validate(request);
                deptService.updateDept(request);
                dept.setLeaderUserId(leaderId);
            }
        }
    }

    private void resolveImportDepartment(UserImportExcelVO row, Map<String, List<DeptDO>> departments) {
        if (StrUtil.isNotBlank(row.getDeptPath())) {
            row.setDeptId(UserDepartmentPath.resolve(row.getDeptPath(), row.getDeptName(),
                    departments, deptService, true));
            deptService.validateDeptList(java.util.Collections.singleton(row.getDeptId()));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserDingTalkImportRespVO importDingTalkUserList(List<UserDingTalkImportExcelVO> importUsers) {
        if (CollUtil.isEmpty(importUsers)) {
            throw exception(USER_DING_TALK_IMPORT_LIST_IS_EMPTY);
        }
        String initPassword = configApi.getConfigValueByKey(USER_INIT_PASSWORD_KEY);
        if (StrUtil.isBlank(initPassword)) {
            throw exception(USER_IMPORT_INIT_PASSWORD);
        }
        validatePasswordStrength(initPassword);
        var authority = approvalAuthority.lockTenantApprovalAuthority(TenantContextHolder.getRequiredTenantId());
        approvalAuthority.incrementLockedAuthorityRevision(authority.tenantId(), authority.revision());

        UserDingTalkImportRespVO respVO = UserDingTalkImportRespVO.builder()
                .createUsernames(new ArrayList<>())
                .existingUsernames(new ArrayList<>())
                .authorizedUsernames(new ArrayList<>())
                .failureUsernames(new LinkedHashMap<>())
                .createdDeptPaths(new ArrayList<>())
                .enabledDeptPaths(new ArrayList<>())
                .leaderAssignedDeptPaths(new LinkedHashMap<>())
                .leaderSkippedDeptPaths(new LinkedHashMap<>())
                .build();
        Map<String, DeptDO> deptPathMap = new LinkedHashMap<>();
        Map<String, String> pathSourceDeptIdMap = new LinkedHashMap<>();
        Map<String, String> sourceDeptIdPathMap = new LinkedHashMap<>();
        Map<String, Set<String>> leaderNamesByDeptPath = new LinkedHashMap<>();
        Map<String, List<AdminUserDO>> createdUsersByName = new LinkedHashMap<>();
        Map<String, Integer> usernameCounters = new LinkedHashMap<>();
        AtomicInteger rowIndex = new AtomicInteger(1);

        for (UserDingTalkImportExcelVO importUser : importUsers) {
            int currentRowIndex = rowIndex.getAndIncrement();
            List<String> pathParts = new ArrayList<>();
            pathParts.add(StrUtil.trim(importUser.getCompanyName()));
            List<String> departments = Arrays.asList(importUser.getLevel2DepartmentName(), importUser.getLevel3DepartmentName(),
                    importUser.getLevel4DepartmentName(), importUser.getLevel5DepartmentName(),
                    importUser.getLevel6DepartmentName(), importUser.getLevel7DepartmentName());

            Long parentId = DeptDO.PARENT_ID_ROOT;
            DeptDO companyDept = getOrCreateDept(parentId, pathParts.get(0), String.join(" / ", pathParts), respVO);
            deptPathMap.put(String.join(" / ", pathParts), companyDept);
            parentId = companyDept.getId();
            DeptDO targetDept = companyDept;

            for (String departmentName : departments) {
                if (StrUtil.isBlank(departmentName)) {
                    break;
                }
                pathParts.add(StrUtil.trim(departmentName));
                String path = String.join(" / ", pathParts);
                targetDept = getOrCreateDept(parentId, StrUtil.trim(departmentName), path, respVO);
                deptPathMap.put(path, targetDept);
                parentId = targetDept.getId();
            }
            String targetDeptPath = String.join(" / ", pathParts);
            // 精简员工表按完整路径定位部门；仅在源文件提供正式部门ID时核对其映射。
            if (pathParts.size() > 1 && StrUtil.isNotBlank(importUser.getSourceDepartmentId())) {
                String sourceDepartmentId = StrUtil.trim(importUser.getSourceDepartmentId());
                String existingSourceDeptId = pathSourceDeptIdMap.get(targetDeptPath);
                if (existingSourceDeptId != null && !StrUtil.equals(existingSourceDeptId, sourceDepartmentId)) {
                    throw exception(USER_DING_TALK_IMPORT_SOURCE_DEPT_ID_CONFLICT);
                }
                String existingDeptPath = sourceDeptIdPathMap.get(sourceDepartmentId);
                if (existingDeptPath != null && !StrUtil.equals(existingDeptPath, targetDeptPath)) {
                    throw exception(USER_DING_TALK_IMPORT_SOURCE_DEPT_ID_CONFLICT);
                }
                pathSourceDeptIdMap.put(targetDeptPath, sourceDepartmentId);
                sourceDeptIdPathMap.put(sourceDepartmentId, targetDeptPath);
            }

            String leaderName = StrUtil.trim(importUser.getDepartmentManagerName());
            if (StrUtil.isNotBlank(leaderName)) {
                leaderNamesByDeptPath.computeIfAbsent(targetDeptPath, key -> new LinkedHashSet<>()).add(leaderName);
            }

            String username;
            try {
                username = generateImportUsername(importUser.getName(), usernameCounters);
            } catch (ServiceException ex) {
                respVO.getFailureUsernames().put(resolveFailureKey(null, importUser, currentRowIndex), ex.getMessage());
                continue;
            }
            AdminUserDO existingUser = userMapper.selectByCanonicalUsernameIncludingDeleted(
                    TenantContextHolder.getRequiredTenantId(), canonicalizeUsername(username));
            if (existingUser != null) {
                // Legacy imports have no persisted DingTalk employee ID. Match all stored identity
                // fields before granting; a pinyin collision alone is never sufficient.
                if (Boolean.TRUE.equals(existingUser.getDeleted())
                        || !Objects.equals(existingUser.getNickname(), StrUtil.trim(importUser.getName()))
                        || !Objects.equals(existingUser.getDeptId(), targetDept.getId())
                        || !Objects.equals(StrUtil.trimToEmpty(existingUser.getEmail()),
                                StrUtil.trimToEmpty(importUser.getEmail()))) {
                    respVO.getFailureUsernames().put(username, "账号已存在，但姓名、部门或邮箱不匹配，无法自动授予电子签名授权");
                    continue;
                }
                if (!CommonStatusEnum.isEnable(existingUser.getStatus())) {
                    respVO.getFailureUsernames().put(username, "已有账号已停用，请管理员核对离职/转岗状态后单独维护");
                    continue;
                }
                validateGenericAccountUsername(username);
                signatureAuthorization.authorizeProvisionedUser(existingUser.getId(), "钉钉重复导入自动授予电子签名授权");
                respVO.getExistingUsernames().add(existingUser.getUsername());
                respVO.getAuthorizedUsernames().add(existingUser.getUsername());
                createdUsersByName.computeIfAbsent(StrUtil.trim(importUser.getName()), key -> new ArrayList<>()).add(existingUser);
                continue;
            }
            try {
                validateUserForCreateOrUpdate(null, username, null, importUser.getEmail(), targetDept.getId(), null);
            } catch (ServiceException ex) {
                respVO.getFailureUsernames().put(username, ex.getMessage());
                continue;
            }

            validateAccountQuota();
            AdminUserDO user = AdminUserDO.builder()
                    .username(username)
                    .canonicalUsername(canonicalizeUsername(username))
                    .nickname(StrUtil.trim(importUser.getName()))
                    .deptId(targetDept.getId())
                    .postIds(new HashSet<>())
                    .email(StrUtil.emptyToDefault(StrUtil.trim(importUser.getEmail()), ""))
                    .mobile("")
                    .status(CommonStatusEnum.ENABLE.getStatus())
                    .password(encodePassword(initPassword))
                    .passwordUpdateTime(LocalDateTime.now())
                    .passwordCredentialStatus("RESET_REQUIRED")
                    .build();
            user.setTenantId(TenantContextHolder.getRequiredTenantId());
            if (userMapper.insert(user) != 1 || user.getId() == null || user.getId() <= 0) {
                throw new IllegalStateException("DINGTALK_USER_CREATE_ROW_COUNT");
            }
            signatureAuthorization.authorizeProvisionedUser(user.getId(), "钉钉导入新用户自动授予电子签名授权");
            respVO.getCreateUsernames().add(username);
            respVO.getAuthorizedUsernames().add(username);
            createdUsersByName.computeIfAbsent(StrUtil.trim(importUser.getName()), key -> new ArrayList<>()).add(user);
        }

        for (Map.Entry<String, Set<String>> entry : leaderNamesByDeptPath.entrySet()) {
            String deptPath = entry.getKey();
            Set<String> leaderNames = entry.getValue();
            if (leaderNames.size() > 1) {
                respVO.getLeaderSkippedDeptPaths().put(deptPath, "部门主管姓名不一致");
                continue;
            }
            String leaderName = leaderNames.iterator().next();
            List<AdminUserDO> matchedUsers = createdUsersByName.getOrDefault(leaderName, Collections.emptyList());
            if (matchedUsers.isEmpty()) {
                respVO.getLeaderSkippedDeptPaths().put(deptPath, "部门主管未成功导入");
                continue;
            }
            if (matchedUsers.size() > 1) {
                respVO.getLeaderSkippedDeptPaths().put(deptPath, "部门主管匹配到多个导入用户");
                continue;
            }
            AdminUserDO leaderUser = matchedUsers.get(0);
            DeptDO dept = deptPathMap.get(deptPath);
            DeptDO updateObj = new DeptDO();
            updateObj.setId(dept.getId());
            updateObj.setLeaderUserId(leaderUser.getId());
            supervisorService.validateSupervisor(leaderUser.getId());
            if (deptMapper.updateById(updateObj) != 1) throw new IllegalStateException("DEPT_IMPORT_SUPERVISOR_ROW_COUNT");
            supervisorService.recordChange(dept, leaderUser.getId(), "钉钉导入设置主管");
            respVO.getLeaderAssignedDeptPaths().put(deptPath, leaderUser.getUsername());
        }
        return respVO;
    }

    @Override
    public List<AdminUserDO> getUserListByStatus(Integer status) {
        return userMapper.selectListByStatus(status);
    }

    @Override
    public boolean isPasswordMatch(String rawPassword, String encodedPassword) {
        return passwordEncoder.matches(rawPassword, encodedPassword);
    }

    /**
     * 对密码进行加密
     *
     * @param password 密码
     * @return 加密后的密码
     */
    private String encodePassword(String password) {
        return passwordEncoder.encode(password);
    }

    private DeptDO getOrCreateDept(Long parentId, String deptName, String pathName, UserDingTalkImportRespVO respVO) {
        DeptDO existingDept = deptMapper.selectByParentIdAndName(parentId, deptName);
        if (existingDept != null) {
            if (!CommonStatusEnum.ENABLE.getStatus().equals(existingDept.getStatus())) {
                DeptDO updateObj = new DeptDO();
                updateObj.setId(existingDept.getId());
                updateObj.setStatus(CommonStatusEnum.ENABLE.getStatus());
                if (deptMapper.updateById(updateObj) != 1) throw new IllegalStateException("DINGTALK_DEPT_ENABLE_ROW_COUNT");
                respVO.getEnabledDeptPaths().add(pathName);
                existingDept.setStatus(CommonStatusEnum.ENABLE.getStatus());
            }
            return existingDept;
        }
        DeptDO dept = new DeptDO();
        dept.setParentId(parentId);
        dept.setName(deptName);
        dept.setSort(Math.toIntExact(deptMapper.selectCountByParentId(parentId)));
        dept.setStatus(CommonStatusEnum.ENABLE.getStatus());
        if (deptMapper.insert(dept) != 1 || dept.getId() == null) throw new IllegalStateException("DINGTALK_DEPT_CREATE_ROW_COUNT");
        respVO.getCreatedDeptPaths().add(pathName);
        return dept;
    }

    private void validateAccountQuota() {
        tenantService.handleTenantInfo(tenant -> {
            if (userMapper.selectCount() >= tenant.getAccountCount()) {
                throw exception(USER_COUNT_MAX, tenant.getAccountCount());
            }
        });
    }

    private String resolveFailureKey(String username, UserDingTalkImportExcelVO importUser, int rowIndex) {
        if (StrUtil.isNotBlank(username)) {
            return username;
        }
        if (StrUtil.isNotBlank(importUser.getEmployeeNo())) {
            return importUser.getEmployeeNo();
        }
        return "第 " + rowIndex + " 行";
    }

    private String generateImportUsername(String rawName, Map<String, Integer> usernameCounters) {
        String normalized = StrUtil.trim(rawName);
        StringBuilder builder = new StringBuilder();
        for (char ch : normalized.toCharArray()) {
            if (Pinyin.isChinese(ch)) {
                builder.append(Pinyin.toPinyin(ch).toLowerCase(Locale.ROOT));
            } else if (Character.isLetterOrDigit(ch)) {
                builder.append(Character.toLowerCase(ch));
            }
        }
        String base = builder.toString();
        if (StrUtil.isBlank(base)) {
            throw exception(USER_DING_TALK_IMPORT_USERNAME_INVALID);
        }
        base = StrUtil.sub(base, 0, 30);
        int index = usernameCounters.getOrDefault(base, 0) + 1;
        usernameCounters.put(base, index);
        if (index == 1) {
            return base;
        }
        String suffix = String.valueOf(index);
        int maxBaseLength = 30 - suffix.length();
        if (maxBaseLength <= 0) {
            throw exception(USER_DING_TALK_IMPORT_USERNAME_INVALID);
        }
        return StrUtil.sub(base, 0, maxBaseLength) + suffix;
    }

}
