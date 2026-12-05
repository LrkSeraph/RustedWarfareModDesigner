package lrk.lib.mod_core.preview

import lrk.lib.mod_core.convert.ConversionResult
import lrk.lib.mod_core.convert.UnitsIniToJsonConverter
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.wire.UnitDecodeResult
import lrk.lib.mod_core.wire.UnitJsonCodec
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.name

/**
 * CLI companion to [UnitRenderInspector].
 *
 * Run through Gradle:
 *
 * ```
 * ./gradlew :ModCore:unitVisualReport -Punit=path/to/unit.json
 * ./gradlew :ModCore:unitVisualReport -Punit=path/to/units --args="--json"
 * ```
 */
object UnitRenderReportMain {
    @JvmStatic
    fun main(args: Array<String>) {
        val json = args.contains("--json")
        val paths = args.filterNot { it.startsWith("--") }
        if (paths.isEmpty()) {
            System.err.println("usage: unitVisualReport <unit.json|unit.ini|directory> [--json]")
            return
        }
        val files = paths.flatMap { path ->
            val file = Path.of(path)
            when {
                !Files.exists(file) -> {
                    System.err.println("missing: $path")
                    emptyList()
                }
                file.isDirectory() -> Files.walk(file).use { stream ->
                    stream.filter { it.name.endsWith(".json", true) || it.name.endsWith(".ini", true) }
                        .toList()
                }
                else -> listOf(file)
            }
        }.sortedBy { it.toString() }

        val reports = files.mapNotNull { file ->
            val document = readDocument(file, 0, mutableSetOf())
            if (document == null) {
                System.err.println("cannot parse: $file")
                null
            } else {
                file to UnitRenderInspector.inspect(document)
            }
        }
        if (json) {
            println(reports.joinToString(",\n", "[\n", "\n]") { (file, report) -> toJson(file, report) })
        } else {
            printTable(reports)
        }
    }

    private fun readDocument(file: Path, depth: Int, visited: MutableSet<String>): UnitDocument? {
        if (depth > 8) return null
        val key = file.toAbsolutePath().normalize().toString()
        if (!visited.add(key)) return null
        val text = runCatching { Files.readString(file, StandardCharsets.UTF_8) }.getOrNull() ?: return null
        val document = if (file.extension.equals("json", true)) {
            (UnitJsonCodec.decode(text) as? UnitDecodeResult.Success)?.unit?.document
        } else {
            when (val converted = UnitsIniToJsonConverter.convert(text)) {
                is ConversionResult.Success -> converted.value.document
                is ConversionResult.Failure -> null
            }
        } ?: return null
        val copyFrom = document.section("core")?.property("copyFrom")?.value ?: return document
        val tokens = copyFrom.split(',').map { it.trim() }.filter {
            it.endsWith(".ini", true) || it.endsWith(".template", true)
        }
        var merged = document
        tokens.forEach { token ->
            val relative = token
                .removePrefix("ROOT:").removePrefix("CORE:")
                .replace('\\', '/')
            val base = file.toAbsolutePath().normalize().parent ?: return@forEach
            val parent = base.resolve(relative).normalize()
            if (!parent.startsWith(base)) return@forEach
            if (!Files.isRegularFile(parent)) return@forEach
            val parentDocument = readDocument(parent, depth + 1, visited) ?: return@forEach
            merged = UnitDocumentMerger.merge(parentDocument, merged)
        }
        return merged
    }

    private fun printTable(reports: List<Pair<Path, UnitRenderCapabilities>>) {
        if (reports.isEmpty()) {
            println("no units")
            return
        }
        val header = listOf("unit", "body", "frames", "move", "attack", "tur", "fx")
        val rows = reports.map { (file, report) ->
            listOf(
                file.toString(),
                if (report.renderable) "yes" else "NO",
                report.bodyFrameCount.toString(),
                if (report.movable) report.movementType ?: "yes" else "-",
                if (report.canAttack) "yes" else "-",
                "${report.visibleTurretCount}/${report.turretCount}",
                if (report.effectTriggers.isEmpty()) "-" else report.effectTriggers.joinToString(",") { it.key },
            )
        }
        val widths = header.indices.map { index ->
            (rows.map { it[index].length } + header[index].length).max()
        }
        fun line(values: List<String>) = values.mapIndexed { index, value ->
            value.padEnd(widths[index])
        }.joinToString("  ")
        println(line(header))
        println(widths.joinToString("  ") { "-".repeat(it) })
        rows.forEach { println(line(it)) }
        println()
        println("${reports.count { it.second.renderable }}/${reports.size} renderable")
        reports.filterNot { it.second.renderable }.forEach { (file, report) ->
            println("  skipped ${file.name}: ${report.issues.joinToString("; ")}")
        }
    }

    private fun toJson(file: Path, report: UnitRenderCapabilities): String {
        fun esc(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"")
        return buildString {
            append("  {")
            append("\"file\":\"").append(esc(file.toString())).append("\",")
            append("\"renderable\":").append(report.renderable).append(',')
            append("\"body\":").append(report.bodyImage?.let { "\"${esc(it)}\"" } ?: "null").append(',')
            append("\"frames\":").append(report.bodyFrameCount).append(',')
            append("\"turretCount\":").append(report.turretCount).append(',')
            append("\"visibleTurretCount\":").append(report.visibleTurretCount).append(',')
            append("\"movable\":").append(report.movable).append(',')
            append("\"movementType\":").append(report.movementType?.let { "\"${esc(it)}\"" } ?: "null").append(',')
            append("\"canAttack\":").append(report.canAttack).append(',')
            append("\"projectileCount\":").append(report.projectileCount).append(',')
            append("\"attackAnimation\":").append(report.attackAnimation).append(',')
            append("\"effects\":[")
            append(report.effects.joinToString(",") { effect -> "\"${esc(effect.name)}\"" })
            append("],")
            append("\"renderProperties\":").append(report.renderPropertyCount).append(',')
            append("\"renderFingerprint\":\"").append(esc(report.renderFingerprint)).append("\",")
            append("\"triggers\":[")
            append(report.effectTriggers.joinToString(",") { trigger -> "\"${esc(trigger.key)}\"" })
            append("],")
            append("\"issues\":[")
            append(report.issues.joinToString(",") { "\"${esc(it)}\"" })
            append("]}")
        }
    }
}
