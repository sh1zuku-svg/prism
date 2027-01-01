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

fun normalizeBaseUrl(raw: String, defaultScheme: String? = null): String {
    var trimmed = raw.trim().trimEnd('/')
    if (trimmed.isBlank()) return ""
    trimmed = trimmed.replace("jacred.xyz", "jac.red", ignoreCase = true)
    if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        return trimmed
    }
    if (defaultScheme != null) {
        return "$defaultScheme://$trimmed"
    }
    val hostPort = trimmed.substringBefore('/')
    val isLocalOrPort = hostPort.startsWith("localhost", ignoreCase = true) ||
        hostPort.startsWith("127.") ||
        hostPort.startsWith("10.") ||
        hostPort.startsWith("192.168.") ||
        Regex("""^172\.(1[6-9]|2\d|3[01])\.""").containsMatchIn(hostPort) ||
        Regex("""^\d{1,3}(\.\d{1,3}){3}(:\d+)?$""").matches(hostPort) ||
        hostPort.contains(".local", ignoreCase = true) ||
        Regex(""":\d+$""").containsMatchIn(hostPort)
    val scheme = if (isLocalOrPort) "http" else "https"
    return "$scheme://$trimmed"
}
