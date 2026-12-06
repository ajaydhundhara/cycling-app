package com.velo.core.platform

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import com.velo.core.common.Dispatcher
import com.velo.core.common.VeloDispatcher
import com.velo.domain.repository.ExportDocumentSink
import com.velo.domain.repository.ExportWriteException
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream
import java.io.OutputStreamWriter
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException

/**
 * Writes exports to a document the user created with the Storage Access Framework
 * (`ACTION_CREATE_DOCUMENT`). The app holds no storage permission; the URI grant covers exactly
 * that one document.
 */
class SafExportDocumentSink @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:Dispatcher(VeloDispatcher.IO) private val io: CoroutineDispatcher,
) : ExportDocumentSink {

    override suspend fun write(destination: String, block: suspend (java.io.Writer) -> Unit) = withContext(io) {
        val resolver = context.contentResolver
        val uri = destination.toUri()
        val stream = open(resolver, uri)
        try {
            BufferedWriter(OutputStreamWriter(stream, Charsets.UTF_8), BUFFER_CHARS).use { writer ->
                block(writer)
                writer.flush()
            } // close() can fail too (e.g. a cloud provider uploading on close): handled below
        } catch (t: Throwable) {
            deleteQuietly(resolver, uri)
            when (t) {
                is CancellationException, is ExportWriteException -> throw t
                is IOException, is SecurityException -> throw ExportWriteException("Writing the document failed", t)
                else -> throw t
            }
        }
    }

    private fun open(resolver: ContentResolver, uri: Uri): OutputStream {
        // "wt" truncates; a few providers only support "w", which is fine for a freshly created document.
        val stream = try {
            resolver.openOutputStream(uri, "wt")
        } catch (e: FileNotFoundException) {
            fallback(resolver, uri, e)
        } catch (e: IllegalArgumentException) {
            fallback(resolver, uri, e)
        } catch (e: SecurityException) {
            throw ExportWriteException("No permission to write the document", e)
        }
        return stream ?: throw ExportWriteException("The document provider returned no stream")
    }

    private fun fallback(resolver: ContentResolver, uri: Uri, first: Exception): OutputStream? = try {
        resolver.openOutputStream(uri, "w")
    } catch (e: Exception) {
        e.addSuppressed(first)
        throw ExportWriteException("The document could not be opened", e)
    }

    private fun deleteQuietly(resolver: ContentResolver, uri: Uri) {
        try {
            DocumentsContract.deleteDocument(resolver, uri)
        } catch (_: Exception) {
            // Not deletable (provider without delete support, or not a document URI): leave it.
        }
    }

    private companion object {
        const val BUFFER_CHARS = 64 * 1024
    }
}
