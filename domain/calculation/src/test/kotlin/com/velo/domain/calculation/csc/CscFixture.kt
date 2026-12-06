package com.velo.domain.calculation.csc

/** A notification fixture (see tools/csc-fixtures and docs/BLUETOOTH.md for the format). */
data class CscFixture(
    val name: String,
    val metadata: Map<String, String>,
    val notifications: List<Pair<Long, ByteArray>>,
) {
    val origin: String get() = metadata.getValue("origin")
    val circumferenceMeters: Double get() = metadata.getValue("circumference_mm").toDouble() / 1000.0
    fun expect(key: String): String = metadata.getValue("expect.$key")

    companion object {
        fun load(name: String): CscFixture {
            val text = checkNotNull(CscFixture::class.java.getResourceAsStream("/csc/$name")) { "missing fixture $name" }
                .bufferedReader().readText()
            val metadata = mutableMapOf<String, String>()
            val notifications = mutableListOf<Pair<Long, ByteArray>>()
            text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
                if (line.startsWith("#")) {
                    val body = line.removePrefix("#").trim()
                    val colon = body.indexOf(':')
                    if (colon > 0 && !body.substring(0, colon).contains(' ')) {
                        metadata[body.substring(0, colon)] = body.substring(colon + 1).trim()
                    }
                } else {
                    val ms = line.substringBefore(' ').toLong()
                    val hex = if (line.contains(' ')) line.substringAfter(' ') else ""
                    notifications += ms to HexBytes.parse(hex)
                }
            }
            return CscFixture(name, metadata, notifications)
        }
    }
}
