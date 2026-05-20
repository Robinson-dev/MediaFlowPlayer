package com.mediaflow.data.local.database

import androidx.room.TypeConverter
import com.mediaflow.domain.model.Source

class Converters {
    @TypeConverter
    fun fromSource(source: Source): String = source.name

    @TypeConverter
    fun toSource(value: String): Source = Source.valueOf(value)
}
