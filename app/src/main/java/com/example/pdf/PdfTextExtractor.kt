package com.example.pdf

import com.example.domain.model.PdfSearchHit
import com.example.domain.model.SearchHitSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.Inflater

/**
 * Pure-Kotlin PDF content stream text extractor & search index.
 * Works across all Android API levels (24–36) and Robolectric JVM tests
 * without native/third-party PDF text dependencies.
 */
object PdfTextExtractor {

    suspend fun searchPdf(filePath: String, query: String): List<PdfSearchHit> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return@withContext emptyList()
            val pagesText = extractPagesText(File(filePath))
            val hits = mutableListOf<PdfSearchHit>()
            pagesText.forEachIndexed { pageIndex, text ->
                var startIdx = text.indexOf(trimmed, ignoreCase = true)
                var perPageCount = 0
                while (startIdx >= 0 && perPageCount < 5) {
                    val snippetStart = (startIdx - 32).coerceAtLeast(0)
                    val snippetEnd = (startIdx + trimmed.length + 48).coerceAtMost(text.length)
                    val prefix = if (snippetStart > 0) "…" else ""
                    val suffix = if (snippetEnd < text.length) "…" else ""
                    val snippet = prefix + text.substring(snippetStart, snippetEnd).replace('\n', ' ').trim() + suffix
                    hits.add(PdfSearchHit(pageIndex = pageIndex, snippet = snippet, source = SearchHitSource.PDF_TEXT))
                    perPageCount++
                    startIdx = text.indexOf(trimmed, startIndex = startIdx + trimmed.length, ignoreCase = true)
                }
            }
            hits
        }

    fun extractPagesText(file: File): List<String> {
        if (!file.exists() || file.length() == 0L) return emptyList()
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return emptyList()
        val rawLatin = String(bytes, StandardCharsets.ISO_8859_1)

        // Extract text from each PDF stream block (supports both raw and FlateDecode streams)
        val streamTexts = mutableListOf<String>()
        var cursor = 0
        while (cursor < rawLatin.length) {
            val streamTagIdx = rawLatin.indexOf("stream", cursor)
            if (streamTagIdx < 0) break

            // Look back up to 300 chars for the stream dictionary to check /FlateDecode
            val dictWindowStart = (streamTagIdx - 300).coerceAtLeast(0)
            val dictHeader = rawLatin.substring(dictWindowStart, streamTagIdx)
            val isFlate = dictHeader.contains("/FlateDecode") || dictHeader.contains("/Fl")

            var dataStart = streamTagIdx + 6
            if (dataStart < bytes.size && bytes[dataStart] == '\r'.code.toByte()) dataStart++
            if (dataStart < bytes.size && bytes[dataStart] == '\n'.code.toByte()) dataStart++

            val endStreamIdx = rawLatin.indexOf("endstream", dataStart)
            if (endStreamIdx < 0) break

            var dataEnd = endStreamIdx
            while (dataEnd > dataStart && (bytes[dataEnd - 1] == '\n'.code.toByte() || bytes[dataEnd - 1] == '\r'.code.toByte())) {
                dataEnd--
            }

            if (dataEnd > dataStart) {
                val streamSlice = bytes.copyOfRange(dataStart, dataEnd)
                val decodedStream = if (isFlate) inflateSafely(streamSlice) else streamSlice
                if (decodedStream != null) {
                    val content = String(decodedStream, StandardCharsets.ISO_8859_1)
                    if (content.contains("BT") && (content.contains("Tj") || content.contains("TJ"))) {
                        val extracted = extractTextOperators(content)
                        if (extracted.isNotBlank()) {
                            streamTexts.add(extracted)
                        }
                    }
                }
            }
            cursor = endStreamIdx + 9
        }
        return streamTexts
    }

    private fun inflateSafely(compressed: ByteArray): ByteArray? = runCatching {
        val inflater = Inflater()
        inflater.setInput(compressed)
        val out = ByteArrayOutputStream(compressed.size * 2)
        val buf = ByteArray(4096)
        while (!inflater.finished()) {
            val count = inflater.inflate(buf)
            if (count == 0) {
                if (inflater.needsInput() || inflater.needsDictionary()) break
            } else {
                out.write(buf, 0, count)
            }
        }
        inflater.end()
        out.toByteArray()
    }.getOrNull()

    private fun extractTextOperators(content: String): String {
        val sb = StringBuilder()
        var i = 0
        var inTextBlock = false
        while (i < content.length) {
            if (!inTextBlock) {
                val btIdx = content.indexOf("BT", i)
                if (btIdx < 0) break
                val prevOk = btIdx == 0 || content[btIdx - 1].isWhitespace()
                val nextOk = btIdx + 2 >= content.length || content[btIdx + 2].isWhitespace()
                if (prevOk && nextOk) {
                    inTextBlock = true
                    i = btIdx + 2
                } else {
                    i = btIdx + 2
                }
                continue
            }

            val ch = content[i]
            when {
                ch == 'E' && i + 1 < content.length && content[i + 1] == 'T' &&
                    (i == 0 || content[i - 1].isWhitespace()) &&
                    (i + 2 >= content.length || content[i + 2].isWhitespace()) -> {
                    inTextBlock = false
                    sb.append('\n')
                    i += 2
                }
                ch == '(' -> {
                    val (str, nextIdx) = readLiteralPdfString(content, i)
                    sb.append(str)
                    i = nextIdx
                }
                ch == '[' -> {
                    val (str, nextIdx) = readTjArray(content, i)
                    sb.append(str)
                    i = nextIdx
                }
                ch == '<' && (i + 1 >= content.length || content[i + 1] != '<') -> {
                    val closeIdx = content.indexOf('>', i + 1)
                    if (closeIdx > i) {
                        sb.append(decodeHexString(content.substring(i + 1, closeIdx)))
                        i = closeIdx + 1
                    } else {
                        i++
                    }
                }
                ch == 'T' && i + 1 < content.length && (content[i + 1] == 'd' || content[i + 1] == 'D' || content[i + 1] == '*') -> {
                    if (sb.isNotEmpty() && sb.last() != ' ' && sb.last() != '\n') sb.append(' ')
                    i += 2
                }
                else -> i++
            }
        }
        return sb.toString().replace(Regex(" +"), " ").trim()
    }

    private fun readLiteralPdfString(src: String, openParenIdx: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var depth = 1
        var i = openParenIdx + 1
        while (i < src.length && depth > 0) {
            val c = src[i]
            when {
                c == '\\' && i + 1 < src.length -> {
                    val next = src[i + 1]
                    when (next) {
                        'n' -> { sb.append('\n'); i += 2 }
                        'r' -> { sb.append('\r'); i += 2 }
                        't' -> { sb.append('\t'); i += 2 }
                        '(', ')', '\\' -> { sb.append(next); i += 2 }
                        else -> { sb.append(next); i += 2 }
                    }
                }
                c == '(' -> { depth++; sb.append(c); i++ }
                c == ')' -> {
                    depth--
                    if (depth > 0) sb.append(c)
                    i++
                }
                else -> { sb.append(c); i++ }
            }
        }
        return sb.toString() to i
    }

    private fun readTjArray(src: String, openBracketIdx: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var i = openBracketIdx + 1
        while (i < src.length && src[i] != ']') {
            when (src[i]) {
                '(' -> {
                    val (s, next) = readLiteralPdfString(src, i)
                    sb.append(s)
                    i = next
                }
                '-' -> {
                    // Negative kerning > 120 often represents a word space in PDF TJ arrays
                    var j = i + 1
                    while (j < src.length && (src[j].isDigit() || src[j] == '.')) j++
                    val kern = src.substring(i + 1, j).toFloatOrNull() ?: 0f
                    if (kern >= 120f && sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                    i = j
                }
                else -> i++
            }
        }
        return sb.toString() to (if (i < src.length) i + 1 else i)
    }

    private fun decodeHexString(hexRaw: String): String {
        val clean = hexRaw.filter { !it.isWhitespace() }
        if (clean.length < 2) return ""
        val bytes = ByteArray(clean.length / 2) { idx ->
            clean.substring(idx * 2, idx * 2 + 2).toIntOrNull(16)?.toByte() ?: 0
        }
        return if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        } else {
            String(bytes, StandardCharsets.ISO_8859_1)
        }
    }
}
