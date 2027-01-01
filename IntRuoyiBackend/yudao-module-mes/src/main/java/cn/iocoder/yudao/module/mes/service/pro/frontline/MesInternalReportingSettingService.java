package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesInternalReportingSettingMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@RequiredArgsConstructor
public class MesInternalReportingSettingService {
    private final MesInternalReportingSettingMapper mapper;

    public boolean isEnabled() {
        Boolean enabled = mapper.getEnabled(TenantContextHolder.getRequiredTenantId());
        if (enabled == null) throw new IllegalStateException("当前租户内部工序报工配置缺失");
        return enabled;
    }

    @Transactional(rollbackFor = Exception.class)
    public void update(boolean enabled) {
        Long actor = Objects.requireNonNull(SecurityFrameworkUtils.getLoginUserId(), "缺少当前登录用户");
        if (mapper.updateEnabled(TenantContextHolder.getRequiredTenantId(), enabled, actor.toString()) != 1) {
            throw new IllegalStateException("内部工序报工配置保存失败");
        }
    }
}
