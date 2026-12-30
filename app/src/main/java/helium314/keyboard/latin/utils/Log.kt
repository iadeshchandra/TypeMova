package helium314.keyboard.latin.utils

import android.os.Build
import java.time.LocalDateTime
import java.util.Date

/**
 * Queue 6 (M10): every message (and exception text, which can embed a
 * key-bearing URL) is LogScrubber-scrubbed before storage and logcat.
 *
 * Logger that does the android logging, but also allows reading the log in the app.
 * It's only a little slower than the android logger, but since both are used we end up at
 * half performance (still fast enough to not be noticeable, unless spamming thousands of log lines)
 */
object Log {
    fun wtf(tag: String?, message: String) {
        val scrubbed = LogScrubber.scrub(message)
        log(LogLine('F', tag, scrubbed))
        android.util.Log.wtf(tag, scrubbed)
    }

    fun e(tag: String?, message: String, e: Throwable?) {
        val scrubbed = LogScrubber.scrub(message + "\n" + (e?.stackTraceToString() ?: ""))
        log(LogLine('E', tag, scrubbed))
        android.util.Log.e(tag, scrubbed)
    }

    fun e(tag: String?, message: String) {
        val scrubbed = LogScrubber.scrub(message)
        log(LogLine('E', tag, scrubbed))
        android.util.Log.e(tag, scrubbed)
    }

    fun w(tag: String?, message: String, e: Throwable?) {
        val scrubbed = LogScrubber.scrub(message + "\n" + (e?.stackTraceToString() ?: ""))
        log(LogLine('W', tag, scrubbed))
        android.util.Log.w(tag, scrubbed)
    }

    fun w(tag: String?, message: String) {
        val scrubbed = LogScrubber.scrub(message)
        log(LogLine('W', tag, scrubbed))
        android.util.Log.w(tag, scrubbed)
    }

    fun i(tag: String?, message: String, e: Throwable?) {
        val scrubbed = LogScrubber.scrub(message + "\n" + (e?.stackTraceToString() ?: ""))
        log(LogLine('I', tag, scrubbed))
        android.util.Log.i(tag, scrubbed)
    }

    fun i(tag: String?, message: String) {
        val scrubbed = LogScrubber.scrub(message)
        log(LogLine('I', tag, scrubbed))
        android.util.Log.i(tag, scrubbed)
    }

    fun d(tag: String?, message: String, e: Throwable?) {
        val scrubbed = LogScrubber.scrub(message + "\n" + (e?.stackTraceToString() ?: ""))
        log(LogLine('D', tag, scrubbed))
        android.util.Log.d(tag, scrubbed)
    }

    fun d(tag: String?, message: String) {
        val scrubbed = LogScrubber.scrub(message)
        log(LogLine('D', tag, scrubbed))
        android.util.Log.d(tag, scrubbed)
    }

    fun v(tag: String?, message: String) {
        val scrubbed = LogScrubber.scrub(message)
        log(LogLine('V', tag, scrubbed))
        android.util.Log.v(tag, scrubbed)
    }

    private fun log(line: LogLine) {
        // fixes16: 12k lines with stack traces is real RAM on a 2GB IME;
        // 2k lines + per-line truncation keeps crash reports useful.
        val capped = if (line.message.length > 2000)
            line.copy(message = line.message.take(2000) + "…[truncated]") else line
        synchronized(logLines) {
            if (logLines.size > 2000)
                logLines.subList(0, 500).clear()
            logLines.add(capped)
        }
    }

    private val logLines: MutableList<LogLine> = ArrayList(2000)

    /** returns a copy of [logLines] */
    fun getLog(maxLines: Int = logLines.size) = synchronized(logLines) { logLines.takeLast(maxLines) }

    /** clears all in-memory [logLines] */
    fun clear() = synchronized(logLines) { logLines.clear() }
}

data class LogLine(val level: Char, val tag: String?, val message: String) {

    // time can be Date or LocalDateTime, doesn't matter because but it's used for toString only
    private val time = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        LocalDateTime.now()
    } else {
        Date(System.currentTimeMillis())
    }

    override fun toString(): String = // should look like a normal android log line, at least for api26+
        "${time.toString().replace('T', ' ')} $level $tag: $message"
}
