package com.velo.domain.repository.fake

import com.velo.core.model.CalendarContext
import com.velo.domain.repository.CalendarSource
import com.velo.domain.repository.ExportDocumentSink
import com.velo.domain.repository.ExportWriteException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.StringWriter
import java.io.Writer
import java.time.DayOfWeek
import java.time.ZonedDateTime

class FakeCalendarSource(initial: CalendarContext) : CalendarSource {
    val calendar = MutableStateFlow(initial)
    override fun observe(): Flow<CalendarContext> = calendar

    fun set(now: ZonedDateTime, firstDayOfWeek: DayOfWeek = calendar.value.firstDayOfWeek) {
        calendar.value = CalendarContext(now, firstDayOfWeek)
    }
}

/** In-memory documents keyed by destination. */
class FakeExportDocumentSink : ExportDocumentSink {
    val documents = mutableMapOf<String, String>()
    val deleted = mutableListOf<String>()

    /** When set, opening fails with this message. */
    var failOpen: String? = null

    /** When set, the write fails after this many characters (simulates a full disk / revoked access). */
    var failAfterChars: Int? = null

    override suspend fun write(destination: String, block: suspend (Writer) -> Unit) {
        failOpen?.let { throw ExportWriteException(it) }
        val buffer = StringWriter()
        val limit = failAfterChars
        val writer = if (limit == null) buffer else object : Writer() {
            override fun write(cbuf: CharArray, off: Int, len: Int) {
                if (buffer.buffer.length + len > limit) throw java.io.IOException("disk full")
                buffer.write(cbuf, off, len)
            }
            override fun flush() = Unit
            override fun close() = Unit
        }
        try {
            block(writer)
            documents[destination] = buffer.toString()
        } catch (t: Throwable) {
            deleted += destination
            if (t is java.io.IOException && t !is ExportWriteException) throw ExportWriteException("write failed", t)
            throw t
        }
    }
}
