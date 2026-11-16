package com.shopbill.erp.util

import java.util.zip.ZipInputStream

/** Reads the first sheet of an .xlsx into rows of text. Small on purpose: no styles, no formulas. */
object XlsxRead {

    fun rows(bytes: ByteArray): List<List<String>> {
        var shared = listOf<String>()
        var sheet = ""
        ZipInputStream(bytes.inputStream()).use { zip ->
            var e = zip.nextEntry
            while (e != null) {
                val name = e.name
                val text = zip.readBytes().toString(Charsets.UTF_8)
                if (name == "xl/sharedStrings.xml") shared = readShared(text)
                if (name == "xl/worksheets/sheet1.xml") sheet = text
                e = zip.nextEntry
            }
        }
        if (sheet.isBlank()) return emptyList()
        val out = ArrayList<List<String>>()
        val rowRe = Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
        val cellRe = Regex("<c r=\"([A-Z]+)(\\d+)\"([^>]*)>(.*?)</c>", RegexOption.DOT_MATCHES_ALL)
        for (rm in rowRe.findAll(sheet)) {
            val cells = sortedMapOf<Int, String>()
            for (cm in cellRe.findAll(rm.groupValues[1])) {
                val col = colIndex(cm.groupValues[1])
                val attrs = cm.groupValues[3]
                val body = cm.groupValues[4]
                val v = Regex("<v>(.*?)</v>", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1) ?: ""
                val inline = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).find(body)?.groupValues?.get(1) ?: ""
                val value = when {
                    attrs.contains("t=\"s\"") -> shared.getOrNull(v.toIntOrNull() ?: -1) ?: ""
                    attrs.contains("t=\"inlineStr\"") -> unescape(inline)
                    else -> v
                }
                cells[col] = unescape(value)
            }
            if (cells.isEmpty()) continue
            val max = cells.keys.max()
            out.add((0..max).map { cells[it] ?: "" })
        }
        return out
    }

    private fun readShared(xml: String): List<String> =
        Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { m ->
            Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).find(m.groupValues[1])?.groupValues?.get(1)
                ?.let { unescape(it) } ?: ""
        }.toList()

    private fun colIndex(letters: String): Int {
        var n = 0
        for (ch in letters) n = n * 26 + (ch - 'A' + 1)
        return n - 1
    }

    private fun unescape(s: String): String = s
        .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
        .replace("&apos;", "'").replace("&amp;", "&")
}
