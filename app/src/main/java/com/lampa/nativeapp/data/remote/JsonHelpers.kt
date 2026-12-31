package com.lampa.nativeapp.data.remote

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

fun JsonElement?.asObjectOrNull(): JsonObject? = this as? JsonObject

fun JsonElement?.asArrayOrNull(): JsonArray? = this as? JsonArray

fun JsonElement?.asPrimitiveOrNull(): JsonPrimitive? =
    if (this == null || this is JsonNull) null else this as? JsonPrimitive

fun JsonElement?.asStringOrNull(): String? {
    val prim = asPrimitiveOrNull() ?: return null
    val content = prim.content
    return if (content == "null") null else content
}

fun JsonElement?.asIntOrNull(): Int? = asPrimitiveOrNull()?.intOrNull

fun JsonElement?.asLongOrNull(): Long? = asPrimitiveOrNull()?.longOrNull

fun JsonElement?.asDoubleOrNull(): Double? = asPrimitiveOrNull()?.doubleOrNull

fun JsonElement?.asBooleanOrNull(): Boolean? = asPrimitiveOrNull()?.booleanOrNull

fun String.escapeJson(): String = buildString(length + 8) {
    for (ch in this@escapeJson) {
        when (ch) {
            '\\' -> append("\\\\")
            '"' -> append("\\\"")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> append(ch)
        }
    }
}

fun normalizeBaseUrl(raw: String, defaultScheme: String = "http"): String {
    val trimmed = raw.trim().trimEnd('/')
    if (trimmed.isBlank()) return ""
    return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        trimmed
    } else {
        "$defaultScheme://$trimmed"
    }
}
