package com.velo.core.platform

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.velo.domain.repository.ExportWriteException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class SafExportDocumentSinkTest {
    @get:Rule val tmp = TemporaryFolder()

    private val sink = SafExportDocumentSink(ApplicationProvider.getApplicationContext(), Dispatchers.Unconfined)

    @Test
    fun `writes UTF-8 without BOM and replaces existing content`() = runBlocking {
        val file = File(tmp.root, "ride.csv").apply { writeText("old content that is longer than the new one") }
        sink.write(Uri.fromFile(file).toString()) { it.write("a,b\r\nkm/h,é\r\n") }
        assertArrayEquals("a,b\r\nkm/h,é\r\n".toByteArray(Charsets.UTF_8), file.readBytes())
        assertTrue(file.readBytes()[0] != 0xEF.toByte())
    }

    @Test
    fun `a destination that cannot be opened is reported as a write failure`() = runBlocking {
        val dir = tmp.newFolder("not-a-file")
        try {
            sink.write(Uri.fromFile(dir).toString()) { it.write("x") }
            fail("expected ExportWriteException")
        } catch (e: ExportWriteException) {
            assertTrue(e.message!!.isNotEmpty())
        }
    }

    @Test
    fun `an IO failure while writing becomes ExportWriteException`() = runBlocking {
        val file = tmp.newFile("partial.gpx")
        try {
            sink.write(Uri.fromFile(file).toString()) { w ->
                w.write("<gpx>")
                throw IOException("disk full")
            }
            fail("expected ExportWriteException")
        } catch (e: ExportWriteException) {
            assertEquals("disk full", e.cause!!.message)
        }
    }

    @Test
    fun `cancellation is propagated, not reported as a failure`() = runBlocking {
        val file = tmp.newFile("cancelled.csv")
        try {
            sink.write(Uri.fromFile(file).toString()) { throw CancellationException("left the screen") }
            fail("expected CancellationException")
        } catch (e: CancellationException) {
            assertEquals("left the screen", e.message)
        }
    }
}
