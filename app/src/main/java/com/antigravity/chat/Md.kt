package com.antigravity.chat

import android.graphics.Typeface
import android.text.Spanned
import android.text.SpannableStringBuilder
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.QuoteSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan

/** Renderer Markdown ringan: judul, tebal, miring, kode, daftar, kutipan, tautan, blok kode. */
object Md {
    sealed class Block {
        class Text(val text: SpannableStringBuilder) : Block()
        class Code(val lang: String, val code: String) : Block()
    }

    private const val F = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
    private val BULLET = Regex("^[-*+]\\s+(.*)$")
    private val NUMBERED = Regex("^(\\d+)[.)]\\s+(.*)$")
    private val RULE = Regex("^(-{3,}|\\*{3,}|_{3,})$")

    fun parse(src: String, density: Float): List<Block> {
        val out = ArrayList<Block>()
        val para = ArrayList<String>()
        val code = StringBuilder()
        var inCode = false
        var lang = ""

        fun flushPara() {
            if (para.isNotEmpty()) {
                val sp = renderText(para, density)
                if (sp.isNotEmpty()) out.add(Block.Text(sp))
                para.clear()
            }
        }

        for (line in src.split("\n")) {
            val t = line.trimStart()
            if (t.startsWith("```")) {
                if (inCode) {
                    out.add(Block.Code(lang, code.toString().trimEnd('\n')))
                    code.setLength(0)
                    inCode = false
                } else {
                    flushPara()
                    inCode = true
                    lang = t.removePrefix("```").trim()
                }
            } else if (inCode) {
                code.append(line).append('\n')
            } else {
                para.add(line)
            }
        }
        if (inCode) out.add(Block.Code(lang, code.toString().trimEnd('\n')))
        flushPara()
        return out
    }

    private fun renderText(lines: List<String>, d: Float): SpannableStringBuilder {
        var s = 0
        var e = lines.size
        while (s < e && lines[s].isBlank()) s++
        while (e > s && lines[e - 1].isBlank()) e--
        val sb = SpannableStringBuilder()
        var prevBlank = false
        var first = true

        for (i in s until e) {
            val raw = lines[i].trimEnd()
            val blank = raw.isBlank()
            if (blank && prevBlank) continue
            prevBlank = blank
            if (!first) sb.append('\n')
            first = false
            if (blank) continue

            val trimmed = raw.trimStart()
            val indent = raw.length - trimmed.length
            val start = sb.length
            val h = HEADING.find(trimmed)
            val b = BULLET.find(trimmed)
            val n = NUMBERED.find(trimmed)

            if (h != null) {
                spanInline(h.groupValues[2], sb)
                val size = when (h.groupValues[1].length) {
                    1 -> 1.32f
                    2 -> 1.2f
                    3 -> 1.1f
                    else -> 1.0f
                }
                sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, F)
                sb.setSpan(RelativeSizeSpan(size), start, sb.length, F)
            } else if (b != null) {
                val m = (4 + (indent / 2) * 14) * d
                sb.append("•  ")
                spanInline(b.groupValues[1], sb)
                sb.setSpan(LeadingMarginSpan.Standard(m.toInt(), (m + 15 * d).toInt()), start, sb.length, F)
            } else if (n != null) {
                val m = (4 + (indent / 2) * 14) * d
                sb.append(n.groupValues[1]).append(".  ")
                spanInline(n.groupValues[2], sb)
                sb.setSpan(LeadingMarginSpan.Standard(m.toInt(), (m + 20 * d).toInt()), start, sb.length, F)
            } else if (trimmed.startsWith(">")) {
                spanInline(trimmed.removePrefix(">").trimStart(), sb)
                sb.setSpan(ForegroundColorSpan(C.dim), start, sb.length, F)
                sb.setSpan(StyleSpan(Typeface.ITALIC), start, sb.length, F)
                sb.setSpan(QuoteSpan(C.violet), start, sb.length, F)
            } else if (RULE.matches(trimmed)) {
                sb.append("────────────────")
                sb.setSpan(ForegroundColorSpan(C.faint), start, sb.length, F)
            } else {
                spanInline(trimmed, sb)
            }
        }
        return sb
    }

    private fun spanInline(src: String, sb: SpannableStringBuilder) {
        var i = 0
        val n = src.length
        while (i < n) {
            val c = src[i]
            if (c == '`') {
                val j = src.indexOf('`', i + 1)
                if (j > i) {
                    val st = sb.length
                    sb.append(src, i + 1, j)
                    sb.setSpan(TypefaceSpan("monospace"), st, sb.length, F)
                    sb.setSpan(ForegroundColorSpan(C.codeFg), st, sb.length, F)
                    sb.setSpan(BackgroundColorSpan(C.codeBg), st, sb.length, F)
                    sb.setSpan(RelativeSizeSpan(0.92f), st, sb.length, F)
                    i = j + 1
                    continue
                }
            }
            if (c == '*' && i + 1 < n && src[i + 1] == '*') {
                val j = src.indexOf("**", i + 2)
                if (j > i + 2) {
                    val st = sb.length
                    spanInline(src.substring(i + 2, j), sb)
                    sb.setSpan(StyleSpan(Typeface.BOLD), st, sb.length, F)
                    i = j + 2
                    continue
                }
            }
            if (c == '*' && i + 1 < n && src[i + 1] != ' ' && src[i + 1] != '*') {
                val j = src.indexOf('*', i + 1)
                if (j > i + 1 && src[j - 1] != ' ') {
                    val st = sb.length
                    spanInline(src.substring(i + 1, j), sb)
                    sb.setSpan(StyleSpan(Typeface.ITALIC), st, sb.length, F)
                    i = j + 1
                    continue
                }
            }
            if (c == '[') {
                val close = src.indexOf("](", i + 1)
                if (close > i) {
                    val end = src.indexOf(')', close + 2)
                    val label = src.substring(i + 1, close)
                    if (end > close && !label.contains('[') && !label.contains('\n')) {
                        val st = sb.length
                        sb.append(label)
                        sb.setSpan(ForegroundColorSpan(C.blue), st, sb.length, F)
                        sb.setSpan(UnderlineSpan(), st, sb.length, F)
                        i = end + 1
                        continue
                    }
                }
            }
            sb.append(c)
            i++
        }
    }
}
