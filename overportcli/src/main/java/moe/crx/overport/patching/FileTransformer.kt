package moe.crx.overport.patching

import com.reandroid.json.JSONObject
import java.io.File

class FileTransformer(val file: File) {
    fun replace(input: String, output: String) {
        replace(Regex(input, RegexOption.DOT_MATCHES_ALL), output)
    }

    fun replace(regex: Regex, output: String) {
        val original = file.readText()
        val replaced = regex.replace(original, output)
        if (replaced != original) {
            file.writeText(replaced)
        }
    }

    fun delete(): Boolean {
        return file.deleteRecursively()
    }

    fun readText(): String {
        return file.readText()
    }

    fun append(line: String) {
        file.appendText(line)
    }

    fun appendLine(line: String) {
        append(line)
        append("\n")
    }

    fun readJson(): JSONObject? {
        return runCatching { JSONObject(file.readText()) }.getOrNull()
    }

    fun writeText(text: String) {
        file.writeText(text)
    }

    fun writeBytes(bytes: ByteArray) {
        file.writeBytes(bytes)
    }

    fun writeJson(json: JSONObject) {
        writeText(json.toString())
    }

    fun replaceHex(input: String, output: String) {
        val bytes = file.readBytes()
        val inputTokens = input.trim().split(' ').filter { it.isNotEmpty() }
        val outputTokens = output.trim().split(' ').filter { it.isNotEmpty() }
        check(inputTokens.size == outputTokens.size)
        if (inputTokens.isEmpty() || bytes.size < inputTokens.size) {
            return
        }

        val patternLen = inputTokens.size
        val inputPattern = IntArray(patternLen) { index ->
            val token = inputTokens[index]
            if (token == "??") -1 else token.toInt(16)
        }
        val outputPattern = IntArray(patternLen) { index ->
            val token = outputTokens[index]
            if (token == "??") -1 else token.toInt(16)
        }

        var startIndex = -1
        val maxStart = bytes.size - patternLen
        for (i in 0..maxStart) {
            var matches = true
            for (k in 0 until patternLen) {
                val expected = inputPattern[k]
                if (expected != -1 && (bytes[i + k].toInt() and 0xFF) != expected) {
                    matches = false
                    break
                }
            }
            if (matches) {
                startIndex = i
            }
        }

        if (startIndex == -1) {
            return
        }

        for (k in 0 until patternLen) {
            val replacement = outputPattern[k]
            if (replacement != -1) {
                bytes[startIndex + k] = replacement.toByte()
            } else if (inputPattern[k] != -1) {
                bytes[startIndex + k] = inputPattern[k].toByte()
            }
        }

        file.writeBytes(bytes)
    }
}