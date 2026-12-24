package cn.iocoder.yudao.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.boot.context.metrics.buffering.BufferingApplicationStartup;
import org.springframework.core.env.MapPropertySource;
import cn.iocoder.yudao.framework.common.release.ReleaseActivationFiles;
import java.nio.file.Path;
import java.io.IOException;
import java.util.Map;

/**
 * 项目的启动类
 *
 * 如果你碰到启动的问题，请认真阅读 https://doc.iocoder.cn/quick-start/ 文章
 * 如果你碰到启动的问题，请认真阅读 https://doc.iocoder.cn/quick-start/ 文章
 * 如果你碰到启动的问题，请认真阅读 https://doc.iocoder.cn/quick-start/ 文章
 *
 * @author 瑛泰源码
 */
@SuppressWarnings("SpringComponentScan") // 忽略 IDEA 无法识别 ${yudao.info.base-package}
@SpringBootApplication(scanBasePackages = {"${yudao.info.base-package}.server", "${yudao.info.base-package}.module"})
public class YudaoServerApplication {

    public static void main(String[] args) {
        // 如果你碰到启动的问题，请认真阅读 https://doc.iocoder.cn/quick-start/ 文章
        // 如果你碰到启动的问题，请认真阅读 https://doc.iocoder.cn/quick-start/ 文章
        // 如果你碰到启动的问题，请认真阅读 https://doc.iocoder.cn/quick-start/ 文章

        SpringApplication application = new SpringApplication(YudaoServerApplication.class);
        application.setApplicationStartup(new BufferingApplicationStartup(16384));
        application.addListeners(event -> {
            if (event instanceof ApplicationEnvironmentPreparedEvent prepared) {
                var environment = prepared.getEnvironment();
                Path directory = Path.of(environment.getProperty("intruoyi.release.control-directory", ReleaseActivationFiles.DIRECTORY));
                Path info = Path.of(environment.getProperty("intruoyi.release.info-path", "/yudao-server/release-info.json"));
                try {
                    if (ReleaseActivationFiles.enabled(directory, info)
                            && !"test58".equals(environment.getProperty("intruoyi.release.checkpoint-target"))) {
                        environment.getPropertySources().addFirst(new MapPropertySource("verifiedReleaseOpening",
                                Map.of("intruoyi.release.maintenance", false)));
                    }
                } catch (IOException error) {
                    throw new IllegalStateException("Cannot verify durable release activation", error);
                }
                if (environment.getProperty("intruoyi.release.maintenance", Boolean.class, false)) {
                    environment.getPropertySources().addFirst(new MapPropertySource("releaseConsumerStartupFence", Map.of(
                            "spring.kafka.listener.auto-startup", false,
                            "spring.rabbitmq.listener.simple.auto-startup", false,
                            "spring.rabbitmq.listener.direct.auto-startup", false)));
                }
            }
        });
        application.run(args);

        // 如果你碰到启动的问题，请认真阅读 https://doc.iocoder.cn/quick-start/ 文章
        // 如果你碰到启动的问题，请认真阅读 https://doc.iocoder.cn/quick-start/ 文章
        // 如果你碰到启动的问题，请认真阅读 https://doc.iocoder.cn/quick-start/ 文章
    }

}
