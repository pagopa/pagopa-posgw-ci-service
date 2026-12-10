package it.pagopa.posgw.ci.service.utils

import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.AppenderBase
import org.slf4j.LoggerFactory

/**
 * Captures log events with their MDC, copied at append time (LogTracingUtils clears it right
 * after).
 */
class MdcCapturingAppender private constructor(private val logger: Logger) :
    AppenderBase<ILoggingEvent>(), AutoCloseable {

    data class CapturedEvent(val level: String, val message: String, val mdc: Map<String, String>)

    val events: MutableList<CapturedEvent> = mutableListOf()

    override fun append(event: ILoggingEvent) {
        events.add(
            CapturedEvent(
                event.level.toString(), event.formattedMessage, event.mdcPropertyMap.toMap()))
    }

    override fun close() {
        logger.detachAppender(this)
        stop()
    }

    companion object {
        fun attachTo(loggerName: String): MdcCapturingAppender {
            val logger = LoggerFactory.getLogger(loggerName) as Logger
            return MdcCapturingAppender(logger).also {
                it.start()
                logger.addAppender(it)
            }
        }
    }
}
