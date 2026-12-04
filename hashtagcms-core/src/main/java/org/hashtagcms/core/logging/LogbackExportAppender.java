package org.hashtagcms.core.logging;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxy;
import ch.qos.logback.core.AppenderBase;

/** Logback adapter: forwards root-logger events to the {@link LogShipper}. */
final class LogbackExportAppender extends AppenderBase<ILoggingEvent> {

    static final String NAME = "HTCMS_LOG_EXPORT";
    private final LogShipper shipper;

    private LogbackExportAppender(LogShipper shipper) {
        this.shipper = shipper;
    }

    @Override
    protected void append(ILoggingEvent e) {
        IThrowableProxy tp = e.getThrowableProxy();
        Throwable thrown = tp instanceof ThrowableProxy p ? p.getThrowable() : null;
        shipper.offer(e.getLevel().toString(), e.getFormattedMessage(), e.getLoggerName(), e.getThreadName(),
                e.getMDCPropertyMap(), thrown, e.getTimeStamp());
    }

    /** Attaches to the root logger when Logback is the active SLF4J backend. */
    static Runnable install(Object loggerFactory, LogShipper shipper) {
        LoggerContext ctx = (LoggerContext) loggerFactory;
        Logger root = ctx.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        LogbackExportAppender appender = new LogbackExportAppender(shipper);
        appender.setContext(ctx);
        appender.setName(NAME);
        appender.start();
        root.addAppender(appender);
        return () -> {
            root.detachAppender(appender);
            appender.stop();
        };
    }
}
