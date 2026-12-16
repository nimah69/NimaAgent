package com.nima.agent

data class AgentCommand(val action: String, val fields: Map<String, String>) {
    operator fun get(name: String): String = fields[name].orEmpty()

    companion object {
        private val allowed = setOf(
            "open_app", "click", "type", "scroll_forward", "scroll_backward", "ask_user", "done"
        )

        fun parse(source: String): AgentCommand? {
            val values = StrictJsonObject.parse(source) ?: return null
            val action = values["action"] ?: return null
            if (action !in allowed) return null
            val required = when (action) {
                "open_app" -> "package"
                "click" -> "target"
                "type" -> "text"
                "ask_user", "done" -> "message"
                else -> null
            }
            if (required != null && values[required].isNullOrBlank()) return null
            val permittedKeys = when (action) {
                "open_app" -> setOf("action", "package")
                "click" -> setOf("action", "target")
                "type" -> setOf("action", "text")
                "scroll_forward", "scroll_backward" -> setOf("action", "target")
                "ask_user", "done" -> setOf("action", "message")
                else -> emptySet()
            }
            if (values.keys.any { it !in permittedKeys }) return null
            return AgentCommand(action, values.filterKeys { it != "action" })
        }
    }
}

object AgentSafety {
    private val sensitive = listOf(
        "ارسال", "فرستادن", "انتشار", "حذف", "پاک کردن", "پرداخت", "خرید",
        "انتقال", "برداشت", "شارژ", "سفارش", "ثبت نهایی", "تأیید نهایی",
        "تایید نهایی", "نصب", "لغو اشتراک", "تغییر رمز", "رمز", "گذرواژه",
        "send", "submit", "publish", "delete", "remove", "pay", "payment",
        "purchase", "buy", "transfer", "withdraw", "checkout", "install",
        "unsubscribe", "password", "passcode", "otp", "cvv", "confirm",
        "airplane mode", "flight mode", "bluetooth", "wi fi", "location",
        "permission", "factory reset", "reset network", "developer options",
        "clear data", "accessibility service", "screen lock", "lock screen",
        "security settings", "allow access", "grant permission", "روشن", "خاموش",
        "فعال", "غیرفعال", "موقعیت مکانی", "بلوتوث", "وای فای", "مجوز", "اجازه", "دسترسی"
    )

    fun requiresConfirmation(command: AgentCommand): Boolean {
        if (command.action == "ask_user" || command.action == "done") return false
        if (command.action == "type") return false
        if (command.action == "click") {
            val target = AppNameMatcher.normalize(command["target"])
            return target.isBlank() || sensitive.any { term -> target.contains(AppNameMatcher.normalize(term)) }
        }
        return false
    }

    fun isSensitiveTarget(target: String): Boolean {
        val normalized = AppNameMatcher.normalize(target)
        return normalized.isBlank() || sensitive.any { normalized.contains(AppNameMatcher.normalize(it)) }
    }
}

private object StrictJsonObject {
    fun parse(source: String): Map<String, String>? = try {
        Parser(source).parse()
    } catch (_: Exception) {
        null
    }

    private class Parser(private val input: String) {
        private var index = 0

        fun parse(): Map<String, String> {
            skipSpace()
            expect('{')
            skipSpace()
            val result = linkedMapOf<String, String>()
            if (peek('}')) {
                index++
                finish()
                return result
            }
            while (true) {
                skipSpace()
                val key = string()
                skipSpace()
                expect(':')
                skipSpace()
                val value = string()
                require(!result.containsKey(key)) { "duplicate key" }
                result[key] = value
                skipSpace()
                if (peek('}')) {
                    index++
                    break
                }
                expect(',')
            }
            finish()
            return result
        }

        private fun finish() {
            skipSpace()
            require(index == input.length) { "trailing content" }
        }

        private fun string(): String {
            expect('"')
            val out = StringBuilder()
            while (index < input.length) {
                val c = input[index++]
                when {
                    c == '"' -> return out.toString()
                    c == '\\' -> {
                        require(index < input.length)
                        when (val escaped = input[index++]) {
                            '"', '\\', '/' -> out.append(escaped)
                            'b' -> out.append('\\b')
                            'f' -> out.append('\\u000c')
                            'n' -> out.append('\\n')
                            'r' -> out.append('\\r')
                            't' -> out.append('\\t')
                            'u' -> {
                                require(index + 4 <= input.length)
                                val code = input.substring(index, index + 4).toInt(16)
                                out.append(code.toChar())
                                index += 4
                            }
                            else -> throw IllegalArgumentException("bad escape")
                        }
                    }
                    c.code < 0x20 -> throw IllegalArgumentException("control character")
                    else -> out.append(c)
                }
            }
            throw IllegalArgumentException("unterminated string")
        }

        private fun skipSpace() {
            while (index < input.length && input[index].isWhitespace()) index++
        }

        private fun expect(char: Char) {
            require(index < input.length && input[index] == char) { "expected $char" }
            index++
        }

        private fun peek(char: Char): Boolean = index < input.length && input[index] == char
    }
}
