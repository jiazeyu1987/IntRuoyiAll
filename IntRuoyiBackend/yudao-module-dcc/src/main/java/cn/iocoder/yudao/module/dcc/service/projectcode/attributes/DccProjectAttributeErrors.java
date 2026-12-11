package cn.iocoder.yudao.module.dcc.service.projectcode.attributes;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;

public final class DccProjectAttributeErrors {
    private DccProjectAttributeErrors() {}
    public static final ErrorCode INVALID = new ErrorCode(1_080_090_001, "项目属性缺失或组合不合法，请检查市场、身份与转移目标");
    public static final ErrorCode DEFAULTS_MISSING = new ErrorCode(1_080_090_002, "所选项目未配置默认属性（目标市场、是否为注册人、是否为生产方、文件转移）。请到【基础数据 → DCC项目代码】选中该项目，点击【修改项目默认属性与负责人账号】补齐并保存，再重新选择项目；无维护权限请联系项目管理员。");
    public static final ErrorCode LEADER_INVALID = new ErrorCode(1_080_090_003, "项目负责人必须是存在且启用的正式系统账号");
    public static final ErrorCode LEADER_REQUIRED = new ErrorCode(1_080_090_004, "仅当前项目正式负责人可办理此操作");
    public static final ErrorCode SNAPSHOT_INVALID = new ErrorCode(1_080_090_005, "申请属性身份、轮次或项目不匹配");
    public static final ErrorCode SNAPSHOT_FROZEN = new ErrorCode(1_080_090_006, "申请属性已冻结，不能覆盖历史轮次");
    public static final ErrorCode TEMPLATE_INVALID = new ErrorCode(1_080_090_007, "文件夹模板不存在、已停用或结构不合法");
    public static final ErrorCode TEMPLATE_USED = new ErrorCode(1_080_090_008, "文件夹模板已使用，请停用并保留历史");
    public static final ErrorCode TEMPLATE_FORBIDDEN = new ErrorCode(1_080_090_009, "没有文件夹模板编辑权限");
    public static final ErrorCode FOLDER_INVALID = new ErrorCode(1_080_090_010, "项目文件夹不存在或不属于当前项目");
    public static final ErrorCode FOLDER_USED = new ErrorCode(1_080_090_011, "项目目录仍有子目录、文件位置或引用，不能删除");
    public static final ErrorCode DEFAULTS_CHANGED = new ErrorCode(1_080_090_012, "项目默认属性已变化，请重新读取并确认恢复");
    public static final ErrorCode REJECTED_REQUEST_REWORK_INVALID = new ErrorCode(1_080_090_013, "仅原申请人可从未重提的驳回申请修改后重新提交");
    public static final ErrorCode WRITE_INCOMPLETE = new ErrorCode(1_080_090_014, "项目配置写入不完整：{}，请重试");
    public static final ErrorCode CONFIGURATION_CHANGED = new ErrorCode(1_080_090_020, "项目默认属性或负责人配置已变化，请重新打开并核对后保存");
    public static final ErrorCode CHANGE_REASON_INVALID = new ErrorCode(1_080_090_021, "请填写500字以内的配置修改或删除原因");
    public static final ErrorCode FOLDER_NAME_CONFLICT = new ErrorCode(1_080_090_022, "项目根目录已存在同名文件夹：{}，本次模板未应用，请先调整项目文件夹名称");
    public static final ErrorCode FOLDER_SOURCE_CONFLICT = new ErrorCode(1_080_090_023, "当前项目已存在该模板的目录来源（含已删除目录），本次未应用；请编辑现有文件夹或选择其他模板");
    public static ServiceException fail(ErrorCode code) { return exception(code); }
}
