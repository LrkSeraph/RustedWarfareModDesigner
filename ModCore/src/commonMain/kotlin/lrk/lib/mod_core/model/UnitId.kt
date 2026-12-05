package lrk.lib.mod_core.model

/** Stable unit identity. The UUID is stored in the unit JSON file. */
@JvmInline
value class UnitId(val value: String) {
    init {
        require(value.isNotBlank()) { "UnitId must not be blank" }
    }

    override fun toString(): String = value
}
