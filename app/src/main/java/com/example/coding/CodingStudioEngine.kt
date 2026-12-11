package com.example.coding

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class StudioLanguage(
    val id: String,
    val label: String,
    val extension: String,
    val keywords: Set<String>,
    val starterCode: String
) {
    KOTLIN(
        id = "kotlin",
        label = "Kotlin",
        extension = "kt",
        keywords = setOf("package", "import", "fun", "val", "var", "class", "data", "object", "if", "else", "when", "for", "while", "return", "suspend", "private", "override"),
        starterCode = "package com.jarvis.demo\n\nfun greet(name: String): String {\n    return \"Hello, \$name. JARVIS systems ready.\"\n}\n"
    ),
    JAVA(
        id = "java",
        label = "Java",
        extension = "java",
        keywords = setOf("package", "import", "public", "private", "class", "static", "void", "int", "String", "return", "if", "else", "for", "while", "new"),
        starterCode = "public class JarvisHello {\n    public static String status() {\n        return \"JARVIS Java module online\";\n    }\n}\n"
    ),
    XML(
        id = "xml",
        label = "XML",
        extension = "xml",
        keywords = setOf("xml", "version", "encoding", "android", "xmlns"),
        starterCode = "<jarvis_hud version=\"2.0\">\n    <module name=\"core\" status=\"online\" />\n</jarvis_hud>\n"
    ),
    HTML(
        id = "html",
        label = "HTML",
        extension = "html",
        keywords = setOf("html", "head", "body", "div", "h1", "p", "button", "script", "style"),
        starterCode = """<!DOCTYPE html>
<html>
<head>
<style>
  body { background:#060d18; color:#00e5ff; font-family:sans-serif; padding:24px; }
  .card { border:1px solid #00e5ff66; border-radius:14px; padding:18px; background:#0d1c30; }
</style>
</head>
<body>
  <div class="card">
    <h2>JARVIS Live Web Preview</h2>
    <p>Edit HTML, CSS, or JavaScript and tap Preview.</p>
  </div>
</body>
</html>"""
    ),
    CSS(
        id = "css",
        label = "CSS",
        extension = "css",
        keywords = setOf("display", "flex", "grid", "color", "background", "border", "padding", "margin", "font-family"),
        starterCode = ".neon-card {\n  background: rgba(12, 26, 46, 0.8);\n  border: 1px solid #00e5ff;\n  border-radius: 16px;\n}\n"
    ),
    JAVASCRIPT(
        id = "javascript",
        label = "JavaScript",
        extension = "js",
        keywords = setOf("const", "let", "var", "function", "return", "async", "await", "if", "else", "for", "export", "import"),
        starterCode = "function diagnoseCore(powerLevel) {\n  return powerLevel > 80 ? 'OPTIMAL' : 'CHARGING';\n}\nconsole.log(diagnoseCore(96));\n"
    ),
    PYTHON(
        id = "python",
        label = "Python",
        extension = "py",
        keywords = setOf("def", "class", "import", "from", "return", "if", "elif", "else", "for", "while", "with", "as", "async", "await", "True", "False"),
        starterCode = "def summarize_status(modules: list[str]) -> str:\n    return f\"Active modules: {', '.join(modules)}\"\n\nprint(summarize_status(['vision', 'voice', 'core']))\n"
    ),
    JSON(
        id = "json",
        label = "JSON",
        extension = "json",
        keywords = setOf("true", "false", "null"),
        starterCode = "{\n  \"assistant\": \"JARVIS\",\n  \"version\": \"2.0 Ultimate\",\n  \"voice\": \"female\",\n  \"online\": true\n}\n"
    ),
    SQL(
        id = "sql",
        label = "SQL",
        extension = "sql",
        keywords = setOf("SELECT", "FROM", "WHERE", "INSERT", "INTO", "VALUES", "UPDATE", "DELETE", "CREATE", "TABLE", "ORDER", "BY", "LIMIT"),
        starterCode = "SELECT id, command_text, status\nFROM action_logs\nORDER BY timestamp DESC\nLIMIT 20;\n"
    ),
    C(
        id = "c",
        label = "C",
        extension = "c",
        keywords = setOf("int", "float", "double", "char", "void", "return", "if", "else", "for", "while", "struct", "include"),
        starterCode = "#include <stdio.h>\n\nint main(void) {\n    printf(\"JARVIS C telemetry ready\\n\");\n    return 0;\n}\n"
    ),
    CPP(
        id = "cpp",
        label = "C++",
        extension = "cpp",
        keywords = setOf("int", "auto", "class", "struct", "namespace", "return", "if", "else", "for", "while", "const", "std", "vector", "string"),
        starterCode = "#include <iostream>\n#include <string>\n\nint main() {\n    std::string mode = \"JARVIS_CORE\";\n    std::cout << mode << std::endl;\n    return 0;\n}\n"
    );

    companion object {
        fun fromId(id: String): StudioLanguage =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: KOTLIN
    }
}

object CodingStudioEngine {

    private val wordRegex = Regex("""\b[A-Za-z_][A-Za-z0-9_]*\b""")
    private val stringRegex = Regex(""""([^"\\]|\\.)*"|'([^'\\]|\\.)*'""")
    private val commentRegex = Regex("""(//[^\n]*|#[^\n]*|--[^\n]*)""")
    private val numberRegex = Regex("""\b\d+(\.\d+)?\b""")

    fun highlightCode(
        code: String,
        language: StudioLanguage,
        keywordColor: Color,
        stringColor: Color,
        commentColor: Color,
        numberColor: Color
    ): AnnotatedString {
        return buildAnnotatedString {
            append(code)
            wordRegex.findAll(code).forEach { m ->
                if (m.value in language.keywords || m.value.uppercase() in language.keywords) {
                    addStyle(
                        SpanStyle(color = keywordColor, fontWeight = FontWeight.Bold),
                        m.range.first,
                        m.range.last + 1
                    )
                }
            }
            numberRegex.findAll(code).forEach { m ->
                addStyle(SpanStyle(color = numberColor), m.range.first, m.range.last + 1)
            }
            stringRegex.findAll(code).forEach { m ->
                addStyle(SpanStyle(color = stringColor), m.range.first, m.range.last + 1)
            }
            commentRegex.findAll(code).forEach { m ->
                addStyle(SpanStyle(color = commentColor), m.range.first, m.range.last + 1)
            }
        }
    }

    fun createProjectZipBytes(files: List<Pair<String, String>>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            val usedNames = mutableSetOf<String>()
            files.forEach { (rawName, content) ->
                var safeName = rawName.trim().ifEmpty { "untitled.txt" }.replace("..", "_")
                while (!usedNames.add(safeName)) {
                    safeName = "copy_$safeName"
                }
                zos.putNextEntry(ZipEntry(safeName))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
