package org.hashtagcms.core.logging;

import org.hashtagcms.core.logging.exporters.GraylogLogExporter;
import org.hashtagcms.core.logging.exporters.Last9LogExporter;
import org.hashtagcms.core.logging.exporters.NullLogExporter;
import org.slf4j.ILoggerFactory;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

import java.util.Locale;

/**
 * Wires external log shipping when {@code htcms.log-export.enabled=true} (PHP:
 * {@code HTCMS_LOG_EXPORT_ENABLED}). Picks the exporter by {@code htcms.log-export.driver} and
 * attaches an appender to the root logger of whichever backend is active (Logback or
 * Log4j2). A host app can supply its own backend with a bean named
 * {@code <driver>LogExporter}.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(LogExportProperties.class)
@ConditionalOnProperty(prefix = "htcms.log-export", name = "enabled", havingValue = "true")
public class LogExportConfiguration {

    @Bean(destroyMethod = "shutdown")
    public LogShipper logShipper(LogExportProperties props, ApplicationContext context) {
        return new LogShipper(props, exporter(props, context));
    }

    static LogExporter exporter(LogExportProperties props, ApplicationContext context) {
        String driver = props.getDriver() == null ? "none" : props.getDriver().trim().toLowerCase(Locale.ROOT);
        String custom = driver + "LogExporter";
        if (context != null && context.containsBean(custom) && context.getBean(custom) instanceof LogExporter e) {
            return e;
        }
        ObjectMapper mapper = new ObjectMapper();
        return switch (driver) {
            case "graylog" -> new GraylogLogExporter(props.getGraylog(), mapper);
            case "last9", "otlp" -> new Last9LogExporter(props.getLast9(), mapper);
            default -> new NullLogExporter();
        };
    }

    @Bean
    public LogExportInstaller logExportInstaller(LogShipper shipper) {
        return new LogExportInstaller(shipper);
    }

    /** Attaches the appender once the context is up and detaches it on shutdown. */
    public static class LogExportInstaller implements SmartInitializingSingleton, DisposableBean {
        private final LogShipper shipper;
        private Runnable detach;

        LogExportInstaller(LogShipper shipper) {
            this.shipper = shipper;
        }

        @Override
        public void afterSingletonsInstantiated() {
            ILoggerFactory factory = LoggerFactory.getILoggerFactory();
            String type = factory.getClass().getName();
            try {
                if (type.startsWith("ch.qos.logback.")) {
                    detach = LogbackExportAppender.install(factory, shipper);
                } else if (type.startsWith("org.apache.logging.slf4j.") && log4jCorePresent()) {
                    detach = Log4j2ExportAppender.install(shipper);
                }
            } catch (Throwable ignored) {
                // unsupported backend: log export stays off
            }
        }

        public boolean isAttached() {
            return detach != null;
        }

        private static boolean log4jCorePresent() {
            try {
                Class.forName("org.apache.logging.log4j.core.LoggerContext");
                return true;
            } catch (ClassNotFoundException e) {
                return false;
            }
        }

        @Override
        public void destroy() {
            if (detach != null) detach.run();
        }
    }
}
