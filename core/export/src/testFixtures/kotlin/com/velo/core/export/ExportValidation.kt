package com.velo.core.export

import org.w3c.dom.Document
import org.xml.sax.ErrorHandler
import org.xml.sax.SAXParseException
import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.stream.StreamSource
import javax.xml.validation.SchemaFactory

/**
 * Test-only validators (test fixtures): GPX against the official GPX 1.1 XSD (`gpx-1.1.xsd`,
 * downloaded from topografix.com) and CSV with a strict RFC 4180 parser.
 */
object ExportValidation {
    private val gpxSchema by lazy {
        val xsd = requireNotNull(javaClass.classLoader.getResource("gpx-1.1.xsd")) { "gpx-1.1.xsd missing" }
        SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI).newSchema(xsd)
    }

    /** Throws with every schema error if [xml] is not a valid GPX 1.1 document. */
    fun validateGpx(xml: String) {
        val errors = mutableListOf<String>()
        val validator = gpxSchema.newValidator()
        validator.errorHandler = object : ErrorHandler {
            override fun warning(e: SAXParseException) = Unit
            override fun error(e: SAXParseException) { errors += "${e.lineNumber}:${e.columnNumber} ${e.message}" }
            override fun fatalError(e: SAXParseException) { errors += "${e.lineNumber}:${e.columnNumber} FATAL ${e.message}"; throw e }
        }
        validator.validate(StreamSource(StringReader(xml)))
        if (errors.isNotEmpty()) throw AssertionError("GPX is not schema-valid:\n" + errors.joinToString("\n") + "\n---\n" + xml.take(2_000))
    }

    fun parseXml(xml: String): Document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        .newDocumentBuilder().parse(org.xml.sax.InputSource(StringReader(xml)))

    /**
     * Strict RFC 4180 parse: every record ends with CRLF, quoted fields may contain separators and
     * doubled quotes, and every record must have the header's field count.
     */
    fun parseCsv(text: String): List<List<String>> {
        require(!text.startsWith("﻿")) { "CSV must not start with a BOM" }
        require(text.isEmpty() || text.endsWith("\r\n")) { "CSV must end with CRLF" }
        val records = mutableListOf<List<String>>()
        var fields = mutableListOf<String>()
        val field = StringBuilder()
        var i = 0
        var quoted = false
        var fieldStart = true
        while (i < text.length) {
            val c = text[i]
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i++ } else quoted = false
                } else field.append(c)
            } else when {
                c == '"' && fieldStart -> quoted = true
                c == '"' -> error("unescaped quote in unquoted field at $i")
                c == ',' -> { fields += field.toString(); field.clear(); fieldStart = true; i++; continue }
                c == '\r' -> {
                    require(i + 1 < text.length && text[i + 1] == '\n') { "bare CR at $i" }
                    fields += field.toString(); field.clear(); records += fields; fields = mutableListOf(); fieldStart = true; i += 2; continue
                }
                c == '\n' -> error("bare LF at $i (records must end with CRLF)")
                else -> field.append(c)
            }
            fieldStart = false
            i++
        }
        require(!quoted) { "unterminated quoted field" }
        require(fields.isEmpty() && field.isEmpty()) { "trailing data without CRLF" }
        records.firstOrNull()?.let { header -> records.forEachIndexed { n, r -> require(r.size == header.size) { "record $n has ${r.size} fields, header has ${header.size}" } } }
        return records
    }
}
