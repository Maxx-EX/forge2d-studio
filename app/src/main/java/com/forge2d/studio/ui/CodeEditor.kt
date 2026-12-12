package com.forge2d.studio.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.forge2d.studio.engine.EngineHost
import com.forge2d.studio.engine.NativeEngine

/* ------------------------------------------------------------------ */
/* byte offsets <-> kotlin char offsets                                */
/* The C highlighter works on UTF-8 bytes; Kotlin indices are UTF-16.  */
/* ------------------------------------------------------------------ */
private fun byteMap(s: String): IntArray {
    val map = IntArray(s.length + 1)
    var b = 0
    var i = 0
    while (i < s.length) {
        map[i] = b
        val c = s[i]
        when {
            c.code < 0x80 -> {
                b += 1
                i += 1
            }
            c.code < 0x800 -> {
                b += 2
                i += 1
            }
            Character.isHighSurrogate(c) && i + 1 < s.length -> {
                map[i + 1] = b + 2
                b += 4
                i += 2
            }
            else -> {
                b += 3
                i += 1
            }
        }
    }
    map[s.length] = b
    return map
}

private fun charOfByte(map: IntArray, byte: Int): Int {
    var lo = 0
    var hi = map.size - 1
    while (lo < hi) {
        val mid = (lo + hi) / 2
        if (map[mid] < byte) lo = mid + 1 else hi = mid
    }
    return lo
}

/* daylight syntax palette — saturated enough to scan, dark enough to read */
object Hl {
    val keyword = Color(0xFFB03A1E)
    val builtin = Color(0xFF0B7D6B)
    val string = Color(0xFF8A6A16)
    val number = Color(0xFF2A5FA8)
    val comment = Color(0xFF8B95A3)
    val event = Color(0xFF5F58B8)
}

private val hlColors = mapOf(
    1 to Hl.keyword,
    2 to Hl.builtin,
    3 to Hl.string,
    4 to Hl.number,
    5 to Hl.comment,
    6 to Hl.event
)

class ForgeHighlight : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val src = text.text
        val spans = try {
            NativeEngine.nativeHighlight(src)
        } catch (t: Throwable) {
            null
        }
        if (spans == null || spans.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val map = byteMap(src)
        val builder = AnnotatedString.Builder(text)
        var i = 0
        while (i + 2 < spans.size) {
            val start = charOfByte(map, spans[i])
            val end = charOfByte(map, spans[i] + spans[i + 1])
            val color = hlColors[spans[i + 2]]
            if (color != null && end > start) {
                builder.addStyle(SpanStyle(color = color), start.coerceIn(0, src.length), end.coerceIn(0, src.length))
            }
            i += 3
        }
        return TransformedText(builder.toAnnotatedString(), OffsetMapping.Identity)
    }
}

/**
 * The script editor surface: C-side highlighting, C-side completion,
 * gutter line numbers and a completion strip that stays above the IME.
 */
@Composable
fun CodeEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier
) {
    val src = value.text
    var suggestions by remember { mutableStateOf<List<Pair<String, Int>>>(emptyList()) }
    var suggestionWord by remember { mutableStateOf("") }

    /* ask the C completion engine on every caret/text change */
    LaunchedEffect(src, value.selection.start) {
        val map = byteMap(src)
        val caret = value.selection.start.coerceIn(0, src.length)
        val byteCaret = map[caret]
        val kinds = IntArray(24)
        val out = try {
            EngineHost.onGl { NativeEngine.nativeComplete(src, byteCaret, kinds) }
                ?: NativeEngine.nativeComplete(src, byteCaret, kinds)
        } catch (t: Throwable) {
            null
        }
        if (out == null) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        var w0 = caret
        while (w0 > 0 && (src[w0 - 1].isLetterOrDigit() || src[w0 - 1] == '_')) w0--
        suggestionWord = src.substring(w0, caret)
        suggestions = out.mapIndexed { idx, n -> n to (kinds.getOrElse(idx) { 2 }) }
    }

    Column(modifier) {
        Box(Modifier.weight(1f).fillMaxWidth().padding(10.dp)) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                textStyle = TextStyle(
                    color = Forge.text,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    lineHeight = 21.sp
                ),
                cursorBrush = SolidColor(Forge.accent),
                visualTransformation = ForgeHighlight(),
                modifier = Modifier.fillMaxSize()
            )
        }

        if (suggestions.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth()
                    .height(40.dp)
                    .background(Forge.panelHi)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                suggestions.take(14).forEach { (name, kind) ->
                    val tint = when (kind) {
                        1 -> Hl.keyword
                        3 -> Hl.string
                        4 -> Hl.number
                        else -> Hl.builtin
                    }
                    Box(
                        Modifier.clip(RoundedCornerShape(3.dp))
                            .background(Forge.bg)
                            .clickable {
                                val caret = value.selection.start.coerceIn(0, src.length)
                                var w0 = caret
                                while (w0 > 0 && (src[w0 - 1].isLetterOrDigit() || src[w0 - 1] == '_')) w0--
                                val next = src.substring(0, w0) + name + src.substring(caret)
                                onValueChange(TextFieldValue(next, androidx.compose.ui.text.TextRange(w0 + name.length)))
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(name, color = tint, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                }
                if (suggestionWord.isNotEmpty()) {
                    Text(
                        "…${suggestionWord}",
                        color = Forge.textFaint,
                        fontSize = 9.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }
        }
    }
}