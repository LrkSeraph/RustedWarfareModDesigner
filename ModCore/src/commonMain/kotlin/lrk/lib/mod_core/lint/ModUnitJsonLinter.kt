package lrk.lib.mod_core.lint

import lrk.lib.mod_core.model.ModUnitSectionKind
import lrk.lib.mod_core.model.UnitProperty
import lrk.lib.mod_core.wire.DecodedUnit
import lrk.lib.mod_core.wire.UnitDecodeResult
import lrk.lib.mod_core.wire.UnitJsonCodec

/**
 * Non-destructive structural linter for unit JSON.
 *
 * It only checks the minimum shape of a standalone unit. Unknown sections,
 * unknown properties, unknown values, duplicate properties and formatting issues
 * that cannot cause data loss are deliberately not reported.
 */
object ModUnitJsonLinter {
    fun lint(jsonText: String): JsonLintResult {
        return when (val decoded = UnitJsonCodec.decode(jsonText)) {
            is UnitDecodeResult.Failure -> JsonLintResult(
                decoded.issues.map { issue ->
                    JsonLintDiagnostic(
                        code = issue.code,
                        severity = JsonLintSeverity.ERROR,
                        path = issue.path,
                        message = issue.message,
                    )
                },
            )

            is UnitDecodeResult.Success -> lint(decoded.unit, decoded.issues.map {
                JsonLintDiagnostic(it.code, JsonLintSeverity.WARNING, it.path, it.message)
            })
        }
    }

    fun lint(unit: DecodedUnit): JsonLintResult = lint(unit, emptyList())

    private fun lint(unit: DecodedUnit, initial: List<JsonLintDiagnostic>): JsonLintResult {
        val diagnostics = initial.toMutableList()

        fun error(code: String, path: String, message: String) {
            diagnostics += JsonLintDiagnostic(code, JsonLintSeverity.ERROR, path, message)
        }

        fun warning(code: String, path: String, message: String) {
            diagnostics += JsonLintDiagnostic(code, JsonLintSeverity.WARNING, path, message)
        }

        if (unit.id.value.isBlank()) {
            error("L003", "/uuid", "uuid must not be empty")
        }
        if (unit.id.value.contains('\r') || unit.id.value.contains('\n')) {
            error("L004", "/uuid", "uuid must not contain CR or LF")
        }

        val document = unit.document
        val singletonCounts = mutableMapOf<ModUnitSectionKind, Int>()
        val classified = mutableListOf<Triple<Int, lrk.lib.mod_core.model.UnitSection, ModUnitSectionKind>>()

        document.sections.forEachIndexed { sectionIndex, section ->
            val sectionPath = "/sections/$sectionIndex"
            val name = section.name
            if (name.isEmpty()) {
                error("L010", "$sectionPath/name", "section name must not be empty")
            }
            if (name != name.trim() || name.contains('[') || name.contains(']') ||
                name.contains('\r') || name.contains('\n')
            ) {
                error("L011", "$sectionPath/name", "section name is not representable in INI: \"$name\"")
            }

            val kind = ModUnitSectionKind.classify(name)
            classified += Triple(sectionIndex, section, kind)
            if (kind == ModUnitSectionKind.COMMENT) {
                error("L014", "$sectionPath/name", "comment sections must not appear in JSON IR")
            }
            if (kind.isRepeatable && kind != ModUnitSectionKind.COMMENT && name == kind.namePrefix) {
                error("L012", "$sectionPath/name", "section \"$name\" is missing its name argument")
            }
            if (kind.isSingleton) {
                val previous = singletonCounts.merge(kind, 1, Int::plus) ?: 1
                if (previous > 1) {
                    error("L013", "$sectionPath/name", "singleton section \"$name\" appears more than once")
                }
            }

            section.properties.forEachIndexed { propertyIndex, property ->
                val propertyPath = "$sectionPath/properties/$propertyIndex"
                validateProperty(property, propertyPath, ::error)
            }
        }

        val inherits = document.sections.any { section ->
            section.properties.any { it.key == "copyFrom" || it.key == "@copyFromSection" }
        }
        val fragment = document.sections
            .firstOrNull { it.name == "core" }
            ?.properties
            ?.any { it.key == "dont_load" && it.value.trim().equals("true", ignoreCase = true) }
            ?: false

        if (!fragment && !inherits) {
            REQUIRED_SECTIONS.forEach { required ->
                if (classified.none { (_, _, kind) -> kind == required }) {
                    error("L020", "/sections", "missing required section [${required.namePrefix}]")
                }
            }
        }

        if (!fragment) {
            classified.forEach { (sectionIndex, section, kind) ->
                if (kind !in CHECKED_KINDS) return@forEach
                if (section.properties.any { it.key == "copyFrom" || it.key == "@copyFromSection" }) {
                    return@forEach
                }

                val sectionPath = "/sections/$sectionIndex"
                val required = REQUIRED_PROPERTIES[kind].orEmpty()
                required.forEach { key ->
                    val values = section.properties.filter { it.key == key }.map { it.value }
                    if (values.isEmpty()) {
                        error("L021", sectionPath, "missing required property \"$key\" in [${section.name}]")
                    } else if (values.all { it.isBlank() }) {
                        warning("L022", sectionPath, "required property \"$key\" in [${section.name}] is empty")
                    }
                }

                if (kind == ModUnitSectionKind.PROJECTILE) {
                    val damageValues = PROJECTILE_DAMAGE_KEYS
                        .flatMap { key -> section.properties.filter { it.key == key }.map { it.value } }
                    if (damageValues.isEmpty()) {
                        error(
                            "L023",
                            sectionPath,
                            "projectile [${section.name}] needs directDamage or areaDamage",
                        )
                    } else if (damageValues.all { it.isBlank() }) {
                        warning("L022", sectionPath, "projectile [${section.name}] damage value is empty")
                    }
                }
            }
        }

        return JsonLintResult(diagnostics)
    }

    private fun validateProperty(
        property: UnitProperty,
        path: String,
        error: (String, String, String) -> Unit,
    ) {
        val key = property.key
        if (key.isEmpty()) {
            error("L030", "$path/key", "property key must not be empty")
        }
        if (key != key.trim() || key.contains(':') || key.contains('=') ||
            key.contains('\r') || key.contains('\n') ||
            key.startsWith("#") || key.startsWith(";") || key.startsWith("[")
        ) {
            error("L031", "$path/key", "property key is not representable in INI: \"$key\"")
        }
        if (property.value.contains('\r') || property.value.contains('\n')) {
            error("L032", "$path/value", "property value must not contain CR or LF")
        }
    }

    private val REQUIRED_SECTIONS = listOf(
        ModUnitSectionKind.CORE,
        ModUnitSectionKind.GRAPHICS,
        ModUnitSectionKind.ATTACK,
        ModUnitSectionKind.MOVEMENT,
    )

    private val CHECKED_KINDS = setOf(
        ModUnitSectionKind.CORE,
        ModUnitSectionKind.GRAPHICS,
        ModUnitSectionKind.ATTACK,
        ModUnitSectionKind.MOVEMENT,
        ModUnitSectionKind.TURRET,
        ModUnitSectionKind.PROJECTILE,
    )

    private val REQUIRED_PROPERTIES: Map<ModUnitSectionKind, List<String>> = mapOf(
        ModUnitSectionKind.CORE to listOf("name", "maxHp", "price", "mass", "radius"),
        ModUnitSectionKind.GRAPHICS to listOf("image"),
        ModUnitSectionKind.ATTACK to listOf(
            "canAttack",
            "canAttackFlyingUnits",
            "canAttackLandUnits",
            "canAttackUnderwaterUnits",
        ),
        ModUnitSectionKind.MOVEMENT to listOf("movementType"),
        ModUnitSectionKind.TURRET to listOf("x", "y"),
        ModUnitSectionKind.PROJECTILE to listOf("life"),
    )

    private val PROJECTILE_DAMAGE_KEYS = listOf("directDamage", "areaDamage")
}
