package lrk.lib.mod_core.util

import kotlin.random.Random

/** Small dependency-free UUID-like id generator for new units. */
object Uuids {
    fun random(): String {
        val bytes = ByteArray(16) { Random.nextInt(0, 256).toByte() }
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
        return buildString(36) {
            bytes.forEachIndexed { index, byte ->
                if (index == 4 || index == 6 || index == 8 || index == 10) append('-')
                append(HEX[(byte.toInt() ushr 4) and 0x0F])
                append(HEX[byte.toInt() and 0x0F])
            }
        }
    }

    private val HEX = "0123456789abcdef".toCharArray()
}
