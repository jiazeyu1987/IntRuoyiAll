package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.biz.system.logger.dto.OperateLogCreateReqDTO;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.monitor.TracerUtils;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesLeaderEntrySettingMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesLeaderEntrySettingMapper.Setting;
import cn.iocoder.yudao.module.system.service.logger.OperateLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@RequiredArgsConstructor
public class MesLeaderEntrySettingService {
    private final MesLeaderEntrySettingMapper mapper;
    private final MesPackagingLeaderAccess packagingAccess;
    private final OperateLogService operateLogService;

    public record EntryPolicy(boolean packagingLeader, boolean signatureRequired) {}

    public Setting get() {
        Setting setting = mapper.get(TenantContextHolder.getRequiredTenantId());
        if (setting == null || setting.productionRequired() == null || setting.packagingRequired() == null) {
            throw new IllegalStateException("当前租户工作台身份验证配置缺失，请检查租户及数据库迁移");
        }
        return setting;
    }

    public EntryPolicy currentPolicy() {
        Setting setting = get();
        boolean packaging = packagingAccess.isPackagingLeader(currentActor());
        return new EntryPolicy(packaging, packaging ? setting.packagingRequired() : setting.productionRequired());
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(boolean productionRequired, boolean packagingRequired) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        Long actor = currentActor();
        if (mapper.update(tenantId, productionRequired, packagingRequired, actor.toString()) != 1) {
            throw new IllegalStateException("当前租户工作台身份验证配置保存失败");
        }
        OperateLogCreateReqDTO log = new OperateLogCreateReqDTO();
        log.setUserId(actor);
        log.setUserType(UserTypeEnum.ADMIN.getValue());
        log.setType("基础配置");
        log.setSubType("修改工作台身份验证");
        log.setBizId(tenantId);
        log.setAction("进入工作台时验证电子签名：生产班长" + (productionRequired ? "开启" : "关闭")
                + "，包装组长" + (packagingRequired ? "开启" : "关闭"));
        log.setTraceId(TracerUtils.getTraceId());
        var request = Objects.requireNonNull(ServletUtils.getRequest(), "工作台身份验证操作日志缺少请求信息");
        log.setRequestMethod(request.getMethod());
        log.setRequestUrl(request.getRequestURI());
        log.setUserIp(ServletUtils.getClientIP(request));
        log.setUserAgent(ServletUtils.getUserAgent(request));
        operateLogService.createOperateLog(log);
    }

    private static Long currentActor() {
        return Objects.requireNonNull(SecurityFrameworkUtils.getLoginUserId(), "工作台身份验证缺少当前登录用户");
    }
}
