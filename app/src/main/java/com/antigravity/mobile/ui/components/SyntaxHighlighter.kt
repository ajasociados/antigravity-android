package com.antigravity.mobile.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

object SyntaxHighlighter {

    private val ColorKeyword = Color(0xFFFF7B72)
    private val ColorString = Color(0xFFA5D6FF)
    private val ColorComment = Color(0xFF8B949E)
    private val ColorNumber = Color(0xFF79C0FF)
    private val ColorTypeOrAnnotation = Color(0xFFD2A8FF)
    private val ColorDefault = Color(0xFFE6EDF3)

    private val keywords = setOf(
        "fun", "val", "var", "class", "object", "interface", "enum", "sealed", "data",
        "if", "else", "when", "for", "while", "do", "return", "break", "continue",
        "try", "catch", "finally", "throw", "import", "package", "private", "public",
        "internal", "protected", "override", "open", "abstract", "suspend", "inline",
        "companion", "init", "this", "super", "null", "true", "false", "is", "in", "as",
        "def", "async", "await", "from", "elif", "pass", "lambda", "with", "yield",
        "function", "const", "let", "export", "default", "new", "switch", "case",
        "void", "int", "float", "double", "boolean", "char", "struct", "typedef",
        "SELECT", "FROM", "WHERE", "INSERT", "UPDATE", "DELETE", "JOIN", "LIMIT"
    )

    fun highlight(code: String): AnnotatedString {
        return buildAnnotatedString {
            var i = 0
            val n = code.length
            while (i < n) {
                val c = code[i]
                when {
                    // Comentarios // o #
                    (c == '/' && i + 1 < n && code[i + 1] == '/') ||
                        (c == '#' && (i == 0 || code[i - 1] == '\n' || code[i - 1] == ' ')) -> {
                        val end = code.indexOf('\n', i).let { if (it == -1) n else it }
                        withStyle(SpanStyle(color = ColorComment)) {
                            append(code.substring(i, end))
                        }
                        i = end
                    }

                    // Comentario multilínea /* ... */
                    c == '/' && i + 1 < n && code[i + 1] == '*' -> {
                        val end = code.indexOf("*/", i + 2).let { if (it == -1) n else it + 2 }
                        withStyle(SpanStyle(color = ColorComment)) {
                            append(code.substring(i, end))
                        }
                        i = end
                    }

                    // Cadenas "..." o '...'
                    c == '"' || c == '\'' -> {
                        var j = i + 1
                        while (j < n) {
                            if (code[j] == '\\' && j + 1 < n) {
                                j += 2
                            } else if (code[j] == c || code[j] == '\n') {
                                if (code[j] == c) j++
                                break
                            } else {
                                j++
                            }
                        }
                        withStyle(SpanStyle(color = ColorString)) {
                            append(code.substring(i, j))
                        }
                        i = j
                    }

                    // Anotaciones @Composable, @Override, etc.
                    c == '@' -> {
                        var j = i + 1
                        while (j < n && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                        withStyle(SpanStyle(color = ColorTypeOrAnnotation)) {
                            append(code.substring(i, j))
                        }
                        i = j
                    }

                    // Números
                    c.isDigit() && (i == 0 || !code[i - 1].isLetterOrDigit()) -> {
                        var j = i + 1
                        while (j < n && (code[j].isLetterOrDigit() || code[j] == '.' || code[j] == '_')) j++
                        withStyle(SpanStyle(color = ColorNumber)) {
                            append(code.substring(i, j))
                        }
                        i = j
                    }

                    // Identificadores y palabras clave
                    c.isLetter() || c == '_' -> {
                        var j = i + 1
                        while (j < n && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                        val token = code.substring(i, j)
                        val color = when {
                            token in keywords -> ColorKeyword
                            token.first().isUpperCase() && token.any { it.isLowerCase() } -> ColorTypeOrAnnotation
                            else -> ColorDefault
                        }
                        withStyle(SpanStyle(color = color)) {
                            append(token)
                        }
                        i = j
                    }

                    else -> {
                        append(c)
                        i++
                    }
                }
            }
        }
    }
}
