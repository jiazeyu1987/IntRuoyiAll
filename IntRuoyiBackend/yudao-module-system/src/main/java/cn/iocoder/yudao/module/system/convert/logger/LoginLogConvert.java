package cn.iocoder.yudao.module.system.convert.logger;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.useragent.UserAgent;
import cn.hutool.http.useragent.UserAgentUtil;
import cn.iocoder.yudao.module.system.controller.admin.logger.vo.loginlog.LoginLogRespVO;

/** 登录日志列表、详情和导出统一使用登录时保存的 UA，不读取管理员当前浏览器。 */
public final class LoginLogConvert {

    private LoginLogConvert() {
    }

    public static void fillClientInfo(LoginLogRespVO response) {
        response.setOperatingSystem("未知");
        response.setBrowserName("未知");
        response.setBrowserVersion("未知");
        if (StrUtil.isBlank(response.getUserAgent())) {
            return;
        }
        UserAgent agent = UserAgentUtil.parse(response.getUserAgent());
        if (agent.getPlatform().isIos()) {
            response.setOperatingSystem("iOS / iPadOS");
        } else if (!agent.getOs().isUnknown()) {
            String os = agent.getOs().getName();
            // NT 10.0 同时用于 Windows 10 和 11，不能据此猜测系统版本。
            response.setOperatingSystem(os.startsWith("Windows") ? "Windows"
                    : agent.getOs().isMacOS() ? "macOS" : os);
        }
        if (!agent.getBrowser().isUnknown()) {
            String browser = agent.getBrowser().getName();
            response.setBrowserName("MSEdge".equals(browser) ? "Edge" : browser);
            if (StrUtil.isNotBlank(agent.getVersion())) {
                response.setBrowserVersion(agent.getVersion());
            }
        }
    }
}
