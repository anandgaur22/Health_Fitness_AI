package com.anandgaur.healthfitnessai.data.local

import androidx.room.TypeConverter

/** Room type converters for non-primitive entity fields. */
class Converters {
    @TypeConverter
    fun fromIntList(value: List<Int>?): String =
        value?.joinToString(separator = ",") ?: ""

    @TypeConverter
    fun toIntList(value: String?): List<Int> =
        if (value.isNullOrBlank()) emptyList()
        else value.split(",").mapNotNull { it.trim().toIntOrNull() }
}
