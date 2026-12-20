package com.tendaf6.manager.engine

import com.tendaf6.manager.data.SyslogLineEntity
import java.security.MessageDigest

object LogDiffEngine {
    private val LINE_REGEX = Regex("""^(\d{1,5})\s+(\d{4}-\d{2}-\d{2}\s+\d{2}:\d{2}:\d{2})\s+(.*)$""")

    fun classifyCategory(text: String): String {
        val lower = text.lowercase()
        return when {
            lower.contains("pppoe") || lower.contains("pppd") || lower.contains("padi") ||
                lower.contains("pado") || lower.contains("padr") || lower.contains("pads") ||
                lower.contains("wan up") || lower.contains("wan down") -> "PPPoE"
            lower.contains("dhcp") -> "DHCP"
            lower.contains("sntp") || lower.contains("ntp") -> "SNTP"
            else -> "SYSTEM"
        }
    }

    fun parseSyslog(rawText: String, capturedAtMs: Long = System.currentTimeMillis()): List<SyslogLineEntity> {
        return rawText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapIndexed { idx, line ->
                val match = LINE_REGEX.matchEntire(line)
                val lineNum = match?.groupValues?.get(1)?.toIntOrNull() ?: (idx + 1)
                val routerTs = match?.groupValues?.get(2).orEmpty()
                val msg = match?.groupValues?.get(3) ?: line
                val category = classifyCategory(msg)
                val hashKey = sha1("$lineNum|$routerTs|$msg")
                SyslogLineEntity(
                    hashKey = hashKey,
                    lineNumber = lineNum,
                    routerTimestamp = routerTs,
                    category = category,
                    rawLine = line,
                    capturedAtMs = capturedAtMs,
                )
            }
            .toList()
    }

    fun isRebootMarker(line: SyslogLineEntity): Boolean {
        return line.rawLine.contains("System start", ignoreCase = true)
    }

    private fun sha1(input: String): String {
        val md = MessageDigest.getInstance("SHA-1")
        return md.digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
