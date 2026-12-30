package cn.iocoder.yudao.module.system.enums;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;

/**
 * System 错误码枚举类
 *
 * system 系统，使用 1-002-000-000 段
 */
public interface ErrorCodeConstants {

    // ========== AUTH 模块 1-002-000-000 ==========
    ErrorCode AUTH_LOGIN_BAD_CREDENTIALS = new ErrorCode(1_002_000_000, "登录失败，账号密码不正确");
    ErrorCode AUTH_LOGIN_USER_DISABLED = new ErrorCode(1_002_000_001, "登录失败，账号被禁用");
    ErrorCode AUTH_LOGIN_USER_LOCKED = new ErrorCode(1_002_000_010, "账号已锁定，请于{}分钟后重试，或联系管理员解锁。");
    ErrorCode AUTH_LOGIN_CAPTCHA_CODE_ERROR = new ErrorCode(1_002_000_004, "验证码不正确，原因：{}");
    ErrorCode AUTH_THIRD_LOGIN_NOT_BIND = new ErrorCode(1_002_000_005, "未绑定账号，需要进行绑定");
    ErrorCode AUTH_MOBILE_NOT_EXISTS = new ErrorCode(1_002_000_007, "手机号不存在");
    ErrorCode AUTH_REGISTER_CAPTCHA_CODE_ERROR = new ErrorCode(1_002_000_008, "验证码不正确，原因：{}");
    ErrorCode AUTH_LOGIN_PASSWORD_EXPIRED = new ErrorCode(1_002_000_009, "密码已过期，请修改密码后再登录");
    ErrorCode AUTH_LOGIN_PASSWORD_CHANGE_REQUIRED = new ErrorCode(1_002_000_011, "首次或重置后必须修改密码后再登录");
    ErrorCode AUTH_LOGIN_PASSWORD_CHANGE_NOT_ALLOWED = new ErrorCode(1_002_000_012, "当前账号不允许使用登录前改密入口");

    // ========== 菜单模块 1-002-001-000 ==========
    ErrorCode MENU_NAME_DUPLICATE = new ErrorCode(1_002_001_000, "已经存在该名字的菜单");
    ErrorCode MENU_PARENT_NOT_EXISTS = new ErrorCode(1_002_001_001, "父菜单不存在");
    ErrorCode MENU_PARENT_ERROR = new ErrorCode(1_002_001_002, "不能设置自己为父菜单");
    ErrorCode MENU_NOT_EXISTS = new ErrorCode(1_002_001_003, "菜单不存在");
    ErrorCode MENU_EXISTS_CHILDREN = new ErrorCode(1_002_001_004, "存在子菜单，无法删除");
    ErrorCode MENU_PARENT_NOT_DIR_OR_MENU = new ErrorCode(1_002_001_005, "父菜单的类型必须是目录或者菜单");
    ErrorCode MENU_COMPONENT_NAME_DUPLICATE = new ErrorCode(1_002_001_006, "已经存在该组件名的菜单");

    // ========== 角色模块 1-002-002-000 ==========
    ErrorCode ROLE_NOT_EXISTS = new ErrorCode(1_002_002_000, "角色不存在");
    ErrorCode ROLE_NAME_DUPLICATE = new ErrorCode(1_002_002_001, "已经存在名为【{}】的角色");
    ErrorCode ROLE_CODE_DUPLICATE = new ErrorCode(1_002_002_002, "已经存在标识为【{}】的角色");
    ErrorCode ROLE_CAN_NOT_UPDATE_SYSTEM_TYPE_ROLE = new ErrorCode(1_002_002_003, "不能操作类型为系统内置的角色");
    ErrorCode ROLE_IS_DISABLE = new ErrorCode(1_002_002_004, "名字为【{}】的角色已被禁用");
    ErrorCode ROLE_ADMIN_CODE_ERROR = new ErrorCode(1_002_002_005, "标识【{}】不能使用");
    ErrorCode ROLE_CATEGORY_NOT_EXISTS = new ErrorCode(1_002_002_006, "角色分类不存在");
    ErrorCode ROLE_CATEGORY_NAME_DUPLICATE = new ErrorCode(1_002_002_007, "已经存在名为【{}】的角色分类");
    ErrorCode ROLE_CATEGORY_CODE_DUPLICATE = new ErrorCode(1_002_002_008, "已经存在标识为【{}】的角色分类");
    ErrorCode ROLE_CATEGORY_DISABLE = new ErrorCode(1_002_002_009, "角色分类【{}】已被禁用");
    ErrorCode ROLE_CATEGORY_HAS_ROLES = new ErrorCode(1_002_002_010, "角色分类【{}】下仍存在权限角色，无法删除");

    // ========== 配置包 1-002-030-000 ==========
    ErrorCode CONFIG_PACKAGE_FILE_EMPTY = new ErrorCode(1_002_030_000, "配置包文件不能为空");
    ErrorCode CONFIG_PACKAGE_SHEET_MISSING = new ErrorCode(1_002_030_001, "配置包缺少 Sheet【{}】");
    ErrorCode CONFIG_PACKAGE_MANIFEST_INVALID = new ErrorCode(1_002_030_002, "配置包 manifest 非法，原因：{}");
    ErrorCode CONFIG_PACKAGE_COMPONENT_MISSING = new ErrorCode(1_002_030_003, "菜单【{}】的组件路径【{}】在当前前端构建中不存在");
    ErrorCode CONFIG_PACKAGE_REFERENCE_MISSING = new ErrorCode(1_002_030_004, "配置包引用缺失，原因：{}");
    ErrorCode CONFIG_PACKAGE_PASSWORD_POLICY_MISMATCH = new ErrorCode(1_002_030_005, "配置包用户密码策略与目标环境不一致，原因：{}");
    ErrorCode CONFIG_PACKAGE_SNAPSHOT_MISMATCH = new ErrorCode(1_002_030_006, "目标环境已变化，请重新预检后再导入");
    ErrorCode CONFIG_PACKAGE_CONFIRM_REQUIRED = new ErrorCode(1_002_030_007, "请确认覆盖后再执行导入");
    ErrorCode CONFIG_PACKAGE_FORMAT_UNSUPPORTED = new ErrorCode(1_002_030_008, "配置包版本不支持，当前版本：{}");
    ErrorCode CONFIG_PACKAGE_CONTENT_INVALID = new ErrorCode(1_002_030_009, "配置包内容非法，原因：{}");

    // ========== Codex 自动测试管理 1-002-031-000 ==========
    ErrorCode CODEX_TEST_CASE_NOT_EXISTS = new ErrorCode(1_002_031_000, "测试项不存在");
    ErrorCode CODEX_TEST_CASE_EMPTY_METHOD = new ErrorCode(1_002_031_001, "自然语言测试方法不能为空");
    ErrorCode CODEX_TEST_CASE_EMPTY_CHECKPOINT = new ErrorCode(1_002_031_002, "测试项至少需要一个检查点");
    ErrorCode CODEX_TEST_TARGET_TENANT_INVALID = new ErrorCode(1_002_031_003, "目标测试租户不可用：{}");
    ErrorCode CODEX_TEST_RUNNER_OFFLINE = new ErrorCode(1_002_031_004, "没有在线 Codex Runner");
    ErrorCode CODEX_TEST_RUNNER_CAPABILITY_MISSING = new ErrorCode(1_002_031_005, "Codex Runner 缺少能力：{}");
    ErrorCode CODEX_TEST_PARALLEL_UNSAFE_CASE = new ErrorCode(1_002_031_006, "并行执行包含未标记并行安全的测试项：{}");
    ErrorCode CODEX_TEST_EXECUTION_RUNNING = new ErrorCode(1_002_031_007, "测试项存在运行中执行，无法执行当前操作");
    ErrorCode CODEX_TEST_ARTIFACT_NOT_FOUND = new ErrorCode(1_002_031_008, "失败截图不存在或已过期");
    ErrorCode CODEX_TEST_RESULT_SCHEMA_INVALID = new ErrorCode(1_002_031_009, "Runner 回写结果不符合结构化契约：{}");
    ErrorCode CODEX_TEST_EXECUTION_NOT_EXISTS = new ErrorCode(1_002_031_010, "测试执行不存在");
    ErrorCode CODEX_TEST_RUNNER_TOKEN_INVALID = new ErrorCode(1_002_031_011, "Codex Runner token 无效或未配置");
    ErrorCode CODEX_TEST_DISABLED_CASE = new ErrorCode(1_002_031_012, "禁用测试项不能执行：{}");
    ErrorCode CODEX_TEST_RUNNER_STARTER_MISSING = new ErrorCode(1_002_031_013, "Codex Runner 按需启动脚本未配置：{}");
    ErrorCode CODEX_TEST_RUNNER_START_FAILED = new ErrorCode(1_002_031_014, "Codex Runner 按需启动失败：{}");

    // ========== GxP 审计追踪 1-002-032-000 ==========
    ErrorCode GXP_AUDIT_POLICY_NOT_FOUND = new ErrorCode(1_002_032_000, "GxP 审计策略不存在或未启用：{}");
    ErrorCode GXP_AUDIT_REASON_REQUIRED = new ErrorCode(1_002_032_001, "GxP 审计变更原因不能为空：{}");
    ErrorCode GXP_AUDIT_BEFORE_AFTER_REQUIRED = new ErrorCode(1_002_032_002, "GxP 审计缺少变更前后快照：{}");
    ErrorCode GXP_AUDIT_SIGNATURE_REQUIRED = new ErrorCode(1_002_032_003, "GxP 审计缺少电子签名关联：{}");
    ErrorCode GXP_AUDIT_ACTOR_MISMATCH = new ErrorCode(1_002_032_004, "GxP 审计操作人上下文缺失或不一致：{}");
    ErrorCode GXP_AUDIT_IDEMPOTENCY_CONFLICT = new ErrorCode(1_002_032_005, "GxP 审计幂等键载荷冲突：{}");
    ErrorCode GXP_AUDIT_APPEND_FAILED = new ErrorCode(1_002_032_006, "GxP 审计写入失败，业务已回滚：{}");
    ErrorCode GXP_AUDIT_COVERAGE_GAP = new ErrorCode(1_002_032_007, "GxP 审计覆盖登记存在缺口：{}");
    ErrorCode GXP_AUDIT_V2_CONTRACT_INVALID = new ErrorCode(1_002_032_008, "GxP V2 审计契约无效：{}");
    ErrorCode GXP_AUDIT_POLICY_BUNDLE_INVALID = new ErrorCode(1_002_032_009, "GxP 审计策略包无效：{}");
    ErrorCode GXP_AUDIT_POLICY_ACTIVATION_INVALID = new ErrorCode(1_002_032_010, "GxP 审计策略激活无效：{}");
    ErrorCode GXP_AUDIT_ATTEMPT_INVALID = new ErrorCode(1_002_032_011, "GxP 审计失败尝试无效：{}");
    ErrorCode GXP_AUDIT_RECEIPT_MISSING = new ErrorCode(1_002_032_012, "GXP_AUDIT_RECEIPT_MISSING：缺少原审计回执，须历史治理：{}");

    // ========== 用户模块 1-002-003-000 ==========
    ErrorCode USER_USERNAME_EXISTS = new ErrorCode(1_002_003_000, "用户账号已经存在");
    ErrorCode USER_MOBILE_EXISTS = new ErrorCode(1_002_003_001, "手机号已经存在");
    ErrorCode USER_EMAIL_EXISTS = new ErrorCode(1_002_003_002, "邮箱已经存在");
    ErrorCode USER_NOT_EXISTS = new ErrorCode(1_002_003_003, "用户不存在");
    ErrorCode USER_IMPORT_LIST_IS_EMPTY = new ErrorCode(1_002_003_004, "导入用户数据不能为空！");
    ErrorCode USER_PASSWORD_FAILED = new ErrorCode(1_002_003_005, "用户密码校验失败");
    ErrorCode USER_IS_DISABLE = new ErrorCode(1_002_003_006, "名字为【{}】的用户已被禁用");
    ErrorCode USER_COUNT_MAX = new ErrorCode(1_002_003_008, "创建用户失败，原因：超过租户最大租户配额({})！");
    ErrorCode USER_IMPORT_INIT_PASSWORD = new ErrorCode(1_002_003_009, "初始密码不能为空");
    ErrorCode USER_MOBILE_NOT_EXISTS = new ErrorCode(1_002_003_010, "该手机号尚未注册");
    ErrorCode USER_REGISTER_DISABLED = new ErrorCode(1_002_003_011, "注册功能已关闭");
    ErrorCode USER_DING_TALK_IMPORT_LIST_IS_EMPTY = new ErrorCode(1_002_003_012, "钉钉导入用户数据不能为空！");
    ErrorCode USER_DING_TALK_IMPORT_HEADERS_MISSING = new ErrorCode(1_002_003_013, "钉钉导入 Excel 缺少必填表头");
    ErrorCode USER_DING_TALK_IMPORT_LEVEL_GAP = new ErrorCode(1_002_003_014, "钉钉导入 Excel 部门层级存在断层");
    ErrorCode USER_DING_TALK_IMPORT_COMPANY_REQUIRED = new ErrorCode(1_002_003_015, "钉钉导入 Excel 公司不能为空");
    ErrorCode USER_DING_TALK_IMPORT_NAME_REQUIRED = new ErrorCode(1_002_003_016, "钉钉导入 Excel 姓名不能为空");
    ErrorCode USER_DING_TALK_IMPORT_SOURCE_DEPT_ID_REQUIRED = new ErrorCode(1_002_003_017, "钉钉导入 Excel 主部门ID不能为空");
    ErrorCode USER_DING_TALK_IMPORT_SOURCE_DEPT_ID_CONFLICT = new ErrorCode(1_002_003_018, "钉钉导入 Excel 主部门ID与部门路径不一致");
    ErrorCode USER_DING_TALK_IMPORT_USERNAME_INVALID = new ErrorCode(1_002_003_019, "钉钉导入生成的登录账号不合法");
    ErrorCode USER_DELETE_LIST_IS_EMPTY = new ErrorCode(1_002_003_020, "请选择需要删除的用户");
    ErrorCode USER_PASSWORD_STRENGTH_INVALID = new ErrorCode(1_002_003_021, "密码强度不足，至少 8 位且必须包含大写字母、小写字母、数字和特殊字符");
    ErrorCode USER_TABLE_COLUMN_CONFIG_INVALID = new ErrorCode(1_002_003_022, "用户列表列配置非法");
    ErrorCode PROFILE_WORKBENCH_TASK_VISIBILITY_INVALID = new ErrorCode(1_002_003_023, "个人工作台任务隐藏配置非法");
    ErrorCode USER_ASSIGN_HIGH_PERMISSION_FORBIDDEN = new ErrorCode(1_002_003_024, "普通用户不能被分配管理员或日志权限");
    ErrorCode USER_GENERIC_ACCOUNT_FORBIDDEN = new ErrorCode(1_002_003_025, "用户账号不能使用通用账户：{}");
    ErrorCode USER_LIFECYCLE_DOCUMENT_REQUIRED = new ErrorCode(1_002_003_026, "离职/转岗单据信息不能为空");
    ErrorCode USER_LIFECYCLE_DOCUMENT_TYPE_INVALID = new ErrorCode(1_002_003_027, "离职/转岗单据类型不支持：{}");
    ErrorCode USER_LIFECYCLE_ALREADY_DEACTIVATED = new ErrorCode(1_002_003_028, "账号已按离职/转岗单【{}】联动停用");
    ErrorCode USER_LIFECYCLE_DEACTIVATED_ENABLE_FORBIDDEN = new ErrorCode(1_002_003_029, "账号已按离职/转岗单【{}】联动停用，不能手工启用");
    ErrorCode USER_LIFECYCLE_PROCESS_TIME_REQUIRED = new ErrorCode(1_002_003_030, "账号生命周期停用处理时间不能为空");
    ErrorCode USER_LIFECYCLE_PROCESS_LIMIT_INVALID = new ErrorCode(1_002_003_031, "账号生命周期停用处理数量必须大于 0");
    ErrorCode USER_PASSWORD_REUSE_FORBIDDEN = new ErrorCode(1_002_003_032, "新密码不能与当前密码或最近 5 次历史密码重复");
    ErrorCode ESIGN_IDENTITY_BAD_CREDENTIALS = new ErrorCode(1_002_003_033, "电子签名身份验证失败");
    ErrorCode ESIGN_IDENTITY_LOCKED = new ErrorCode(1_002_003_034, "电子签名身份已锁定");
    ErrorCode ESIGN_CREDENTIAL_CHANGE_REQUIRED = new ErrorCode(1_002_003_035, "首次或重置后必须修改密码后再签名");
    ErrorCode ESIGN_CREDENTIAL_EXPIRED = new ErrorCode(1_002_003_036, "签名凭据已过期");
    ErrorCode ESIGN_IDENTITY_DISABLED = new ErrorCode(1_002_003_037, "电子签名账号已禁用");
    ErrorCode USER_UNLOCK_REASON_REQUIRED = new ErrorCode(1_002_003_038, "管理员解锁原因不能为空");
    ErrorCode USER_EDIT_ID_INVALID = new ErrorCode(1_002_003_039, "编辑用户编号必须是正整数");
    ErrorCode USER_POST_IDS_REQUIRED = new ErrorCode(1_002_003_040, "修改用户必须提交完整岗位编号数组，清空请提交空数组");
    ErrorCode USER_POST_IDS_INVALID = new ErrorCode(1_002_003_041, "岗位编号集合必须只包含正 Long 编号");
    ErrorCode USER_POST_BINDING_INCONSISTENT = new ErrorCode(1_002_003_042, "用户({})岗位绑定数据完整性异常：{}，请先处理正式绑定数据");
    ErrorCode USER_POST_WRITE_FAILED = new ErrorCode(1_002_003_043, "用户({})岗位资料保存失败：{}，本次修改已撤销");

    // ========== 临时角色授权 1-002-003-100 ==========
    ErrorCode TEMPORARY_ROLE_GRANT_EXPIRE_TIME_INVALID = new ErrorCode(1_002_003_100, "临时角色授权有效期必须晚于当前时间");
    ErrorCode TEMPORARY_ROLE_GRANT_REASON_REQUIRED = new ErrorCode(1_002_003_101, "临时角色授权原因不能为空");
    ErrorCode TEMPORARY_ROLE_GRANT_NOT_EXISTS = new ErrorCode(1_002_003_102, "临时角色授权记录不存在");
    ErrorCode TEMPORARY_ROLE_GRANT_STATUS_INVALID = new ErrorCode(1_002_003_103, "临时角色授权状态不允许当前操作：{}");
    ErrorCode TEMPORARY_ROLE_GRANT_ACTIVE_DUPLICATE = new ErrorCode(1_002_003_104, "用户已存在相同角色的待审批或有效临时授权");

    // ========== 部门模块 1-002-004-000 ==========
    ErrorCode DEPT_NAME_DUPLICATE = new ErrorCode(1_002_004_000, "已经存在该名字的部门");
    ErrorCode DEPT_PARENT_NOT_EXITS = new ErrorCode(1_002_004_001,"父级部门不存在");
    ErrorCode DEPT_NOT_FOUND = new ErrorCode(1_002_004_002, "当前部门不存在");
    ErrorCode DEPT_EXITS_CHILDREN = new ErrorCode(1_002_004_003, "存在子部门，无法删除");
    ErrorCode DEPT_PARENT_ERROR = new ErrorCode(1_002_004_004, "不能设置自己为父部门");
    ErrorCode DEPT_NOT_ENABLE = new ErrorCode(1_002_004_006, "部门({})不处于开启状态，不允许选择");
    ErrorCode DEPT_PARENT_IS_CHILD = new ErrorCode(1_002_004_007, "不能设置自己的子部门为父部门");
    ErrorCode DEPT_SUPERVISOR_REQUIRED = new ErrorCode(1_002_004_009, "部门（{}）及其上级部门均无可用主管，请先配置主管");
    ErrorCode DEPT_SUPERVISOR_INVALID = new ErrorCode(1_002_004_010, "用户（{}）不存在、已停用或已离职，不能设为主管");
    ErrorCode DEPT_HIERARCHY_INVALID = new ErrorCode(1_002_004_011, "部门（{}）的上级关系缺失或存在循环，请修复组织关系");
    ErrorCode DEPT_DELETE_HAS_USERS = new ErrorCode(1_002_004_012, "部门（{}）仍有员工（含停用员工），本次删除未执行");
    ErrorCode DEPT_DELETE_HAS_CHILDREN = new ErrorCode(1_002_004_013, "部门（{}）仍有子部门，本次批量删除未执行");
    ErrorCode DEPT_EXITS_USERS = new ErrorCode(1_002_004_008, "当前公司或部门下仍存在员工，请先删除员工后再删除组织");

    // ========== 岗位模块 1-002-005-000 ==========
    ErrorCode POST_NOT_FOUND = new ErrorCode(1_002_005_000, "当前岗位不存在");
    ErrorCode POST_NOT_ENABLE = new ErrorCode(1_002_005_001, "岗位({}) 不处于开启状态，不允许选择");
    ErrorCode POST_NAME_DUPLICATE = new ErrorCode(1_002_005_002, "已经存在该名字的岗位");
    ErrorCode POST_CODE_DUPLICATE = new ErrorCode(1_002_005_003, "已经存在该标识的岗位");

    // ========== 字典类型 1-002-006-000 ==========
    ErrorCode DICT_TYPE_NOT_EXISTS = new ErrorCode(1_002_006_001, "当前字典类型不存在");
    ErrorCode DICT_TYPE_NOT_ENABLE = new ErrorCode(1_002_006_002, "字典类型不处于开启状态，不允许选择");
    ErrorCode DICT_TYPE_NAME_DUPLICATE = new ErrorCode(1_002_006_003, "已经存在该名字的字典类型");
    ErrorCode DICT_TYPE_TYPE_DUPLICATE = new ErrorCode(1_002_006_004, "已经存在该类型的字典类型");
    ErrorCode DICT_TYPE_HAS_CHILDREN = new ErrorCode(1_002_006_005, "无法删除，该字典类型还有字典数据");

    // ========== 字典数据 1-002-007-000 ==========
    ErrorCode DICT_DATA_NOT_EXISTS = new ErrorCode(1_002_007_001, "当前字典数据不存在");
    ErrorCode DICT_DATA_NOT_ENABLE = new ErrorCode(1_002_007_002, "字典数据({})不处于开启状态，不允许选择");
    ErrorCode DICT_DATA_VALUE_DUPLICATE = new ErrorCode(1_002_007_003, "已经存在该值的字典数据");

    // ========== 通知公告 1-002-008-000 ==========
    ErrorCode NOTICE_NOT_FOUND = new ErrorCode(1_002_008_001, "当前通知公告不存在");

    // ========== 短信渠道 1-002-011-000 ==========
    ErrorCode SMS_CHANNEL_NOT_EXISTS = new ErrorCode(1_002_011_000, "短信渠道不存在");
    ErrorCode SMS_CHANNEL_DISABLE = new ErrorCode(1_002_011_001, "短信渠道不处于开启状态，不允许选择");
    ErrorCode SMS_CHANNEL_HAS_CHILDREN = new ErrorCode(1_002_011_002, "无法删除，该短信渠道还有短信模板");

    // ========== 短信模板 1-002-012-000 ==========
    ErrorCode SMS_TEMPLATE_NOT_EXISTS = new ErrorCode(1_002_012_000, "短信模板不存在");
    ErrorCode SMS_TEMPLATE_CODE_DUPLICATE = new ErrorCode(1_002_012_001, "已经存在编码为【{}】的短信模板");
    ErrorCode SMS_TEMPLATE_API_ERROR = new ErrorCode(1_002_012_002, "短信 API 模板调用失败，原因是：{}");
    ErrorCode SMS_TEMPLATE_API_AUDIT_CHECKING = new ErrorCode(1_002_012_003, "短信 API 模版无法使用，原因：审批中");
    ErrorCode SMS_TEMPLATE_API_AUDIT_FAIL = new ErrorCode(1_002_012_004, "短信 API 模版无法使用，原因：审批不通过，{}");
    ErrorCode SMS_TEMPLATE_API_NOT_FOUND = new ErrorCode(1_002_012_005, "短信 API 模版无法使用，原因：模版不存在");

    // ========== 短信发送 1-002-013-000 ==========
    ErrorCode SMS_SEND_MOBILE_NOT_EXISTS = new ErrorCode(1_002_013_000, "手机号不存在");
    ErrorCode SMS_SEND_MOBILE_TEMPLATE_PARAM_MISS = new ErrorCode(1_002_013_001, "模板参数({})缺失");
    ErrorCode SMS_SEND_TEMPLATE_NOT_EXISTS = new ErrorCode(1_002_013_002, "短信模板不存在");

    // ========== 短信验证码 1-002-014-000 ==========
    ErrorCode SMS_CODE_NOT_FOUND = new ErrorCode(1_002_014_000, "验证码不存在");
    ErrorCode SMS_CODE_EXPIRED = new ErrorCode(1_002_014_001, "验证码已过期");
    ErrorCode SMS_CODE_USED = new ErrorCode(1_002_014_002, "验证码已使用");
    ErrorCode SMS_CODE_EXCEED_SEND_MAXIMUM_QUANTITY_PER_DAY = new ErrorCode(1_002_014_004, "超过每日短信发送数量");
    ErrorCode SMS_CODE_SEND_TOO_FAST = new ErrorCode(1_002_014_005, "短信发送过于频繁");

    // ========== 租户信息 1-002-015-000 ==========
    ErrorCode TENANT_NOT_EXISTS = new ErrorCode(1_002_015_000, "租户不存在");
    ErrorCode TENANT_DISABLE = new ErrorCode(1_002_015_001, "名字为【{}】的租户已被禁用");
    ErrorCode TENANT_EXPIRE = new ErrorCode(1_002_015_002, "名字为【{}】的租户已过期");
    ErrorCode TENANT_CAN_NOT_UPDATE_SYSTEM = new ErrorCode(1_002_015_003, "系统租户不能进行修改、删除等操作！");
    ErrorCode TENANT_NAME_DUPLICATE = new ErrorCode(1_002_015_004, "名字为【{}】的租户已存在");
    ErrorCode TENANT_WEBSITE_DUPLICATE = new ErrorCode(1_002_015_005, "域名为【{}】的租户已存在");
    ErrorCode TENANT_DEFAULT_LOGIN_CANNOT_DISABLE = new ErrorCode(1_002_015_006, "请先将登录默认租户切换到其他启用租户");
    ErrorCode TENANT_DEFAULT_LOGIN_CANNOT_DELETE = new ErrorCode(1_002_015_007, "请先将登录默认租户切换到其他租户");

    // ========== 租户套餐 1-002-016-000 ==========
    ErrorCode TENANT_PACKAGE_NOT_EXISTS = new ErrorCode(1_002_016_000, "租户套餐不存在");
    ErrorCode TENANT_PACKAGE_USED = new ErrorCode(1_002_016_001, "租户正在使用该套餐，请给租户重新设置套餐后再尝试删除");
    ErrorCode TENANT_PACKAGE_DISABLE = new ErrorCode(1_002_016_002, "名字为【{}】的租户套餐已被禁用");
    ErrorCode TENANT_PACKAGE_NAME_DUPLICATE = new ErrorCode(1_002_016_003, "已经存在该名字的租户套餐");

    // ========== 社交用户 1-002-018-000 ==========
    ErrorCode SOCIAL_USER_AUTH_FAILURE = new ErrorCode(1_002_018_000, "社交授权失败，原因是：{}");
    ErrorCode SOCIAL_USER_NOT_FOUND = new ErrorCode(1_002_018_001, "社交授权失败，找不到对应的用户");

    ErrorCode SOCIAL_CLIENT_WEIXIN_MINI_APP_PHONE_CODE_ERROR = new ErrorCode(1_002_018_200, "获得手机号失败");
    ErrorCode SOCIAL_CLIENT_WEIXIN_MINI_APP_QRCODE_ERROR = new ErrorCode(1_002_018_201, "获得小程序码失败");
    ErrorCode SOCIAL_CLIENT_WEIXIN_MINI_APP_SUBSCRIBE_TEMPLATE_ERROR = new ErrorCode(1_002_018_202, "获得小程序订阅消息模版失败");
    ErrorCode SOCIAL_CLIENT_WEIXIN_MINI_APP_SUBSCRIBE_MESSAGE_ERROR = new ErrorCode(1_002_018_203, "发送小程序订阅消息失败");
    ErrorCode SOCIAL_CLIENT_WEIXIN_MINI_APP_ORDER_UPLOAD_SHIPPING_INFO_ERROR = new ErrorCode(1_002_018_204, "上传微信小程序发货信息失败");
    ErrorCode SOCIAL_CLIENT_WEIXIN_MINI_APP_ORDER_NOTIFY_CONFIRM_RECEIVE_ERROR = new ErrorCode(1_002_018_205, "上传微信小程序订单收货信息失败");
    ErrorCode SOCIAL_CLIENT_NOT_EXISTS = new ErrorCode(1_002_018_210, "社交客户端不存在");
    ErrorCode SOCIAL_CLIENT_UNIQUE = new ErrorCode(1_002_018_211, "社交客户端已存在配置");

    // ========== OAuth2 客户端 1-002-020-000 =========
    ErrorCode OAUTH2_CLIENT_NOT_EXISTS = new ErrorCode(1_002_020_000, "OAuth2 客户端不存在");
    ErrorCode OAUTH2_CLIENT_EXISTS = new ErrorCode(1_002_020_001, "OAuth2 客户端编号已存在");
    ErrorCode OAUTH2_CLIENT_DISABLE = new ErrorCode(1_002_020_002, "OAuth2 客户端已禁用");
    ErrorCode OAUTH2_CLIENT_AUTHORIZED_GRANT_TYPE_NOT_EXISTS = new ErrorCode(1_002_020_003, "不支持该授权类型");
    ErrorCode OAUTH2_CLIENT_SCOPE_OVER = new ErrorCode(1_002_020_004, "授权范围过大");
    ErrorCode OAUTH2_CLIENT_REDIRECT_URI_NOT_MATCH = new ErrorCode(1_002_020_005, "无效 redirect_uri: {}");
    ErrorCode OAUTH2_CLIENT_CLIENT_SECRET_ERROR = new ErrorCode(1_002_020_006, "无效 client_secret: {}");

    // ========== OAuth2 授权 1-002-021-000 =========
    ErrorCode OAUTH2_GRANT_CLIENT_ID_MISMATCH = new ErrorCode(1_002_021_000, "client_id 不匹配");
    ErrorCode OAUTH2_GRANT_REDIRECT_URI_MISMATCH = new ErrorCode(1_002_021_001, "redirect_uri 不匹配");
    ErrorCode OAUTH2_GRANT_STATE_MISMATCH = new ErrorCode(1_002_021_002, "state 不匹配");

    // ========== OAuth2 授权 1-002-022-000 =========
    ErrorCode OAUTH2_CODE_NOT_EXISTS = new ErrorCode(1_002_022_000, "code 不存在");
    ErrorCode OAUTH2_CODE_EXPIRE = new ErrorCode(1_002_022_001, "code 已过期");

    // ========== 邮箱账号 1-002-023-000 ==========
    ErrorCode MAIL_ACCOUNT_NOT_EXISTS = new ErrorCode(1_002_023_000, "邮箱账号不存在");
    ErrorCode MAIL_ACCOUNT_RELATE_TEMPLATE_EXISTS = new ErrorCode(1_002_023_001, "无法删除，该邮箱账号还有邮件模板");

    // ========== 邮件模版 1-002-024-000 ==========
    ErrorCode MAIL_TEMPLATE_NOT_EXISTS = new ErrorCode(1_002_024_000, "邮件模版不存在");
    ErrorCode MAIL_TEMPLATE_CODE_EXISTS = new ErrorCode(1_002_024_001, "邮件模版 code({}) 已存在");

    // ========== 邮件发送 1-002-025-000 ==========
    ErrorCode MAIL_SEND_TEMPLATE_PARAM_MISS = new ErrorCode(1_002_025_000, "模板参数({})缺失");
    ErrorCode MAIL_SEND_MAIL_NOT_EXISTS = new ErrorCode(1_002_025_001, "邮箱不存在");

    // ========== 站内信模版 1-002-026-000 ==========
    ErrorCode NOTIFY_TEMPLATE_NOT_EXISTS = new ErrorCode(1_002_026_000, "站内信模版不存在");
    ErrorCode NOTIFY_TEMPLATE_CODE_DUPLICATE = new ErrorCode(1_002_026_001, "已经存在编码为【{}】的站内信模板");

    // ========== 站内信消息 1-002-027-000 ==========
    ErrorCode NOTIFY_MESSAGE_NOT_EXISTS = new ErrorCode(1_002_027_000, "站内信不存在或无权访问");

    // ========== 站内信发送 1-002-028-000 ==========
    ErrorCode NOTIFY_SEND_TEMPLATE_PARAM_MISS = new ErrorCode(1_002_028_000, "模板参数({})缺失");
    ErrorCode NOTIFY_SEND_TEMPLATE_DISABLED = new ErrorCode(1_002_028_001, "站内信模板已禁用");
    ErrorCode NOTIFY_SEND_BUSINESS_KEY_INVALID = new ErrorCode(1_002_028_002, "站内信业务键不能为空且长度不能超过 255");
    ErrorCode NOTIFY_SEND_BUSINESS_KEY_CONFLICT = new ErrorCode(1_002_028_003, "站内信业务键({})已绑定不同发送内容");
    ErrorCode NOTIFY_SEND_MESSAGE_ID_EMPTY = new ErrorCode(1_002_028_004, "站内信创建后未返回消息编号");
    ErrorCode NOTIFY_SEND_TEMPLATE_PARAMS_REQUIRED = new ErrorCode(1_002_028_005, "站内信模板参数不能为空");

}
