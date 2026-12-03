package cn.iocoder.yudao.module.system.convert.logger;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.system.controller.admin.logger.LoginLogController;
import cn.iocoder.yudao.module.system.controller.admin.logger.vo.loginlog.LoginLogPageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.logger.vo.loginlog.LoginLogRespVO;
import cn.iocoder.yudao.module.system.dal.dataobject.logger.LoginLogDO;
import cn.iocoder.yudao.module.system.service.logger.LoginLogService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.argThat;

class LoginLogClientInfoTest {

    private static final String WINDOWS_CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
            + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36";

    static Stream<Arguments> clients() {
        return Stream.of(
                Arguments.of(WINDOWS_CHROME, "Windows", "Chrome", "143.0.0.0"),
                Arguments.of(WINDOWS_CHROME + " Edg/143.0.3650.66", "Windows", "Edge", "143.0.3650.66"),
                Arguments.of("Mozilla/5.0 (X11; Linux x86_64; rv:144.0) Gecko/20100101 Firefox/144.0",
                        "Linux", "Firefox", "144.0"),
                Arguments.of("Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 "
                        + "(KHTML, like Gecko) Version/18.0 Safari/605.1.15", "macOS", "Safari", "18.0"),
                Arguments.of("Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 "
                        + "(KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36",
                        "Android", "Chrome", "143.0.0.0"),
                Arguments.of("Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 "
                        + "(KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1",
                        "iOS / iPadOS", "Safari", "18.0"),
                Arguments.of(null, "未知", "未知", "未知"),
                Arguments.of(" ", "未知", "未知", "未知"),
                Arguments.of("unrecognized-client", "未知", "未知", "未知"));
    }

    @ParameterizedTest
    @MethodSource("clients")
    void parsesSavedLoginClientWithoutGuessingVersions(String ua, String os, String browser, String version) {
        LoginLogDO log = new LoginLogDO();
        log.setUserAgent(ua);
        LoginLogRespVO response = BeanUtils.toBean(log, LoginLogRespVO.class, LoginLogConvert::fillClientInfo);
        assertEquals(os, response.getOperatingSystem());
        assertEquals(browser, response.getBrowserName());
        assertEquals(version, response.getBrowserVersion());
        assertEquals(ua, response.getUserAgent());
    }

    @Test
    void detailAndPageExposeClientInfoAndKeepAccountAndIp() {
        LoginLogDO log = new LoginLogDO();
        log.setId(7L);
        log.setUsername("audit-user");
        log.setUserIp("192.168.20.35");
        log.setUserAgent(WINDOWS_CHROME);
        LoginLogService service = mock(LoginLogService.class);
        LoginLogController controller = new LoginLogController();
        ReflectionTestUtils.setField(controller, "loginLogService", service);
        LoginLogPageReqVO request = new LoginLogPageReqVO();
        when(service.getLoginLog(7L)).thenReturn(log);
        when(service.getLoginLogPage(request)).thenReturn(new PageResult<>(List.of(log), 1L));

        LoginLogRespVO detail = controller.getLoginLog(7L).getData();
        LoginLogRespVO pageRow = controller.getLoginLogPage(request).getData().getList().get(0);
        assertEquals(detail, pageRow);
        assertEquals("Windows", detail.getOperatingSystem());
        assertEquals("Chrome", detail.getBrowserName());
        assertEquals("audit-user", detail.getUsername());
        assertEquals("192.168.20.35", detail.getUserIp());
    }

    @Test
    void exportUsesTheSameClientInfoForAllMatchingRows() throws Exception {
        LoginLogDO log = new LoginLogDO();
        log.setUserAgent(WINDOWS_CHROME);
        LoginLogService service = mock(LoginLogService.class);
        LoginLogController controller = new LoginLogController();
        ReflectionTestUtils.setField(controller, "loginLogService", service);
        LoginLogPageReqVO request = new LoginLogPageReqVO();
        when(service.getLoginLogPage(request)).thenReturn(new PageResult<>(List.of(log), 1L));
        MockHttpServletResponse response = new MockHttpServletResponse();
        try (var excel = mockStatic(ExcelUtils.class)) {
            controller.exportLoginLog(response, request);
            excel.verify(() -> ExcelUtils.write(eq(response), eq("登录日志.xls"), eq("数据列表"),
                    eq(LoginLogRespVO.class), argThat((List<LoginLogRespVO> rows) -> rows.size() == 1
                            && "Windows".equals(rows.get(0).getOperatingSystem())
                            && "Chrome".equals(rows.get(0).getBrowserName())
                            && "143.0.0.0".equals(rows.get(0).getBrowserVersion()))));
        }
        assertEquals(PageParam.PAGE_SIZE_NONE, request.getPageSize());
    }
}
