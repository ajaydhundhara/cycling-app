package com.velo.core.database

import androidx.room.TypeConverter
import java.time.Instant
import java.util.UUID

/**
 * UUIDs are stored as TEXT (readable in exports and the database inspector) and instants as
 * INTEGER epoch milliseconds in UTC. Enums use Room's built-in by-name conversion; constants
 * must therefore never be renamed without a migration.
 */
internal class Converters {
    @TypeConverter fun uuidToString(value: UUID?): String? = value?.toString()
    @TypeConverter fun stringToUuid(value: String?): UUID? = value?.let(UUID::fromString)
    @TypeConverter fun instantToMillis(value: Instant?): Long? = value?.toEpochMilli()
    @TypeConverter fun millisToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
}
