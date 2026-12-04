package org.hashtagcms.core.logging;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.config.Property;

/** Log4j2 adapter: forwards root-logger events to the {@link LogShipper}. */
final class Log4j2ExportAppender extends AbstractAppender {

    static final String NAME = "HTCMS_LOG_EXPORT";
    private final LogShipper shipper;

    private Log4j2ExportAppender(LogShipper shipper) {
        super(NAME, null, null, true, Property.EMPTY_ARRAY);
        this.shipper = shipper;
    }

    @Override
    public void append(LogEvent e) {
        shipper.offer(e.getLevel().name(), e.getMessage() != null ? e.getMessage().getFormattedMessage() : "",
                e.getLoggerName(), e.getThreadName(), e.getContextData().toMap(), e.getThrown(),
                e.getInstant().getEpochMillisecond());
    }

    /** Attaches to the root logger config when Log4j2 core is the active backend. */
    static Runnable install(LogShipper shipper) {
        LoggerContext ctx = (LoggerContext) LogManager.getContext(false);
        Configuration config = ctx.getConfiguration();
        Log4j2ExportAppender appender = new Log4j2ExportAppender(shipper);
        appender.start();
        config.addAppender(appender);
        LoggerConfig root = config.getRootLogger();
        root.addAppender(appender, null, null);
        ctx.updateLoggers();
        return () -> {
            root.removeAppender(NAME);
            ctx.updateLoggers();
            appender.stop();
        };
    }
}
