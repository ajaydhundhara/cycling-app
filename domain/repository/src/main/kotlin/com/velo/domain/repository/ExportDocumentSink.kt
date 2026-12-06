package com.velo.domain.repository

import java.io.IOException
import java.io.Writer

/** The destination could not be opened or written. Any partially written document has been removed where possible. */
class ExportWriteException(message: String, cause: Throwable? = null) : IOException(message, cause)

/**
 * Writes an export to a document the user chose (Storage Access Framework on Android).
 * No storage permission is involved: the user grants access to exactly one document.
 */
interface ExportDocumentSink {
    /**
     * Opens [destination] (a document URI) for writing, replacing any content, and runs [block] with
     * a buffered UTF-8 writer (no BOM). The document is closed afterwards. If [block] fails, is
     * cancelled, or the provider fails, the partial document is deleted where the provider allows it.
     *
     * @throws ExportWriteException when the document cannot be opened, written or closed.
     */
    suspend fun write(destination: String, block: suspend (Writer) -> Unit)
}
