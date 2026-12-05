package lrk.lib.mod_core.lint

/**
 * Conservative scalar syntax checks.
 *
 * Any value that looks like an expression, a list, or an arithmetic term is
 * accepted. The goal is to catch obvious typos such as `maxHp: abc`, not to
 * implement the full Rusted Warfare expression grammar.
 */
internal object PropertyValueFormats {
    fun accepts(type: UnitValueType, raw: String): Boolean {
        val value = raw.trim()
        if (value.isEmpty()) return true
        if (value.equals("IGNORE", ignoreCase = true)) return true

        if (type == UnitValueType.PRICE) return acceptsPrice(value)
        if (looksLikeExpression(value)) return true
        if (value.contains('/') || value.contains('*') || value.contains(',')) return true

        return when (type) {
            UnitValueType.INT -> INT.matches(value)
            UnitValueType.NUMBER -> NUMBER.matches(value)
            UnitValueType.BOOL -> value.equals("true", ignoreCase = true) ||
                value.equals("false", ignoreCase = true)

            UnitValueType.COLOR -> COLOR.matches(value)
            UnitValueType.PRICE -> true
        }
    }

    private fun acceptsPrice(value: String): Boolean {
        if (PRICE_EXPRESSION.containsMatchIn(value)) return true
        if (value.contains('/') || value.contains('*')) return true
        val tokens = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return true
        return tokens.all { token ->
            INT.matches(token) || NUMBER.matches(token) || PRICE_AMOUNT.matches(token)
        }
    }

    private fun looksLikeExpression(value: String): Boolean {
        return EXPRESSION.containsMatchIn(value) || ARITHMETIC.containsMatchIn(value)
    }

    private val INT = Regex("""^[+-]?\d+$""")
    private val NUMBER = Regex(
        """^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?(?:ms|s)?$""",
    )
    private val COLOR = Regex(
        """^(?:#[0-9a-fA-F]{3,4}|#[0-9a-fA-F]{6}|#[0-9a-fA-F]{8}|0x[0-9a-fA-F]{8})$""",
    )
    private val PRICE_AMOUNT = Regex(
        """^[A-Za-z_][A-Za-z0-9_]*\s*=\s*[+-]?(?:\d+(?:\.\d*)?|\.\d+)$""",
    )
    private val EXPRESSION = Regex(
        """[$%{}()\[\]<>?=|&!~^]|(?i)\bself\.|^\s*if\s""",
    )
    private val PRICE_EXPRESSION = Regex(
        """[$%{}()\[\]<>?|&!~^]|(?i)\bself\.|^\s*if\s""",
    )
    private val ARITHMETIC = Regex("""\s[+\-*/]\s""")
}
