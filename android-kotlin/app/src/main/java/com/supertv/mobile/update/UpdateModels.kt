package com.supertv.mobile.update

import java.io.File
import java.util.Locale

enum class ChangeKind(val symbol: String, val label: String) {
    ADDED("+", "Añadido"),
    IMPROVED("*", "Mejorado"),
    FIXED("~", "Corregido"),
    REMOVED("-", "Eliminado"),
}

data class ChangeEntry(val kind: ChangeKind, val text: String)

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val notes: List<ChangeEntry>,
    val rawNotes: String,
    val apkUrl: String,
    val apkSize: Long,
    val sha256: String?,
    val releaseUrl: String,
    val publishedAt: String? = null,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val versionName: String) : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(
        val info: UpdateInfo,
        val progress: Int,
        val bytes: Long,
        val total: Long,
    ) : UpdateState

    data class ReadyToInstall(val info: UpdateInfo, val file: File) : UpdateState
    data class Installing(val info: UpdateInfo) : UpdateState
    data class NeedsPermission(val info: UpdateInfo, val file: File) : UpdateState
    data class Installed(val versionName: String, val notes: List<ChangeEntry>) : UpdateState
    data class Failed(val message: String, val info: UpdateInfo? = null) : UpdateState
}

fun toVersionCode(name: String): Int {
    val parts = name.trim().removePrefix("v").removePrefix("V").split(".")
    return (parts.getOrNull(0)?.toIntOrNull() ?: 0) * 10000 +
        (parts.getOrNull(1)?.toIntOrNull() ?: 0) * 100 +
        (parts.getOrNull(2)?.toIntOrNull() ?: 0)
}

fun compareVersions(a: String, b: String): Int =
    toVersionCode(a).compareTo(toVersionCode(b))

fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 MB"
    val mb = bytes / 1048576.0
    if (mb >= 1024) return String.format(Locale.US, "%.2f GB", mb / 1024)
    if (mb >= 10) return String.format(Locale.US, "%.0f MB", mb)
    return String.format(Locale.US, "%.1f MB", mb)
}

private fun normalize(value: String): String =
    value.lowercase(Locale.ROOT)
        .replace('á', 'a').replace('é', 'e').replace('í', 'i')
        .replace('ó', 'o').replace('ú', 'u').replace('ü', 'u')
        .replace('ñ', 'n')
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

private fun kindFromSection(raw: String): ChangeKind? {
    val text = normalize(raw)
    if (text.isEmpty()) return null
    return when {
        text.contains("added") || text.contains("anadido") || text.contains("nuevo") ||
            text.contains("nueva") || text.contains("novedad") || text.contains("features") -> ChangeKind.ADDED
        text.contains("improved") || text.contains("mejorado") || text.contains("mejora") ||
            text.contains("optimizado") || text.contains("performance") || text.contains("cambio") -> ChangeKind.IMPROVED
        text.contains("fixed") || text.contains("corregido") || text.contains("arreglado") ||
            text.contains("bug") || text.contains("fix") -> ChangeKind.FIXED
        text.contains("removed") || text.contains("eliminado") || text.contains("borrado") ||
            text.contains("deprecat") -> ChangeKind.REMOVED
        else -> null
    }
}

private val skipLine = Regex(
    "^(full changelog|comparar|compare|what s changed|que ha cambiado|download|descargar|" +
        "gracias|thanks|contributors|colaboradores)\\b",
    RegexOption.IGNORE_CASE,
)

fun parseChangelog(raw: String, maxItems: Int = 80): List<ChangeEntry> {
    val out = mutableListOf<ChangeEntry>()
    var sectionKind: ChangeKind? = null

    for (lineRaw in raw.lineSequence()) {
        val line = lineRaw.trim().replace("**", "").replace("__", "")
        if (line.isEmpty()) continue

        if (line.startsWith("###") || line.startsWith("## ") || line.startsWith("# ")) {
            sectionKind = kindFromSection(line.trimStart('#').trim())
            continue
        }
        if (line.startsWith("<!--") || line.startsWith("|") || line.startsWith(">")) continue
        if (skipLine.containsMatchIn("$line ")) continue

        val bullet = when {
            line.startsWith("- ") || line.startsWith("* ") || line.startsWith("+ ") || line.startsWith("• ") ->
                line.substring(2).trim()
            line.startsWith("-") || line.startsWith("*") || line.startsWith("+") || line.startsWith("~") ->
                line.substring(1).trim()
            else -> null
        } ?: continue

        if (bullet.isEmpty()) continue
        val marker = line.first()
        val kind = sectionKind ?: when (marker) {
            '+' -> ChangeKind.ADDED
            '*' -> ChangeKind.IMPROVED
            '~' -> ChangeKind.FIXED
            else -> ChangeKind.IMPROVED
        }
        val text = bullet.removePrefix("+").removePrefix("*").removePrefix("~").trim().take(280)
        if (text.isEmpty()) continue
        out += ChangeEntry(kind, text)
        if (out.size >= maxItems) break
    }
    return out
}
