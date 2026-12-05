package lrk.lib.mod_core.wire

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import lrk.lib.mod_core.model.PropertyId
import lrk.lib.mod_core.model.SectionId
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitId
import lrk.lib.mod_core.model.UnitProperty
import lrk.lib.mod_core.model.UnitSection

/**
 * Strict reader/writer for the v2 unit wire format.
 *
 * The root is a closed schema for known fields, but unknown fields are preserved
 * in [UnitDocument.extras] and reported as `L005` instead of failing the file.
 * Missing required fields, wrong types and unsupported versions are fatal for
 * that unit: the loader turns them into [ProjectEntry.UnloadedUnit].
 *
 * The old v1 format (`format` + `formatVersion: 1`) was never used by real
 * projects; v1 is intentionally not read.
 */
object UnitJsonCodec {
    const val FORMAT_VERSION: Int = 2

    private val prettyJson = Json {
        prettyPrint = true
    }

    fun encode(id: UnitId, document: UnitDocument): String {
        val root = buildJsonObject {
            put("formatVersion", FORMAT_VERSION)
            put("uuid", id.value)
            putJsonArray("sections") {
                document.sections.forEach { section ->
                    addJsonObject {
                        put("name", section.name)
                        putJsonArray("properties") {
                            section.properties.forEach { property ->
                                addJsonObject {
                                    put("key", property.key)
                                    put("value", property.value)
                                    putExtras(property.extras, PROPERTY_FIELDS)
                                }
                            }
                        }
                        putExtras(section.extras, SECTION_FIELDS)
                    }
                }
            }
            putExtras(document.extras, ROOT_FIELDS)
        }
        return prettyJson.encodeToString(JsonElement.serializer(), root) + "\n"
    }

    fun decode(text: String): UnitDecodeResult {
        val element = try {
            Json.parseToJsonElement(text)
        } catch (e: SerializationException) {
            return failure("/", "L000", "invalid JSON: ${e.message}")
        } catch (e: IllegalArgumentException) {
            return failure("/", "L000", "invalid JSON: ${e.message}")
        }

        val issues = mutableListOf<UnitJsonIssue>()
        val root = element as? JsonObject
            ?: return failure("/", "L000", "expected a JSON object")

        val formatVersion = root.requiredInt("formatVersion", "/formatVersion", issues)
            ?: return UnitDecodeResult.Failure(issues)
        if (formatVersion != FORMAT_VERSION) {
            issues += UnitJsonIssue(
                "/formatVersion",
                "L007",
                "unsupported formatVersion: $formatVersion (expected $FORMAT_VERSION)",
            )
            return UnitDecodeResult.Failure(issues)
        }

        val uuid = root.requiredString("uuid", "/uuid", issues)
            ?: return UnitDecodeResult.Failure(issues)
        if (uuid.isBlank()) {
            issues += UnitJsonIssue("/uuid", "L003", "uuid must not be empty")
            return UnitDecodeResult.Failure(issues)
        }

        root.collectUnknown(ROOT_FIELDS, "/", issues)

        val sectionsElement = root["sections"]
            ?: return UnitDecodeResult.Failure(
                issues + UnitJsonIssue("/sections", "L006", "missing required field \"sections\""),
            )
        if (sectionsElement !is JsonArray) {
            issues += UnitJsonIssue("/sections", "L000", "expected an array")
            return UnitDecodeResult.Failure(issues)
        }

        val sections = mutableListOf<UnitSection>()
        var nextPropertyId = 0L
        sectionsElement.forEachIndexed { sectionIndex, sectionElement ->
            val sectionPath = "/sections/$sectionIndex"
            val sectionObject = sectionElement as? JsonObject
            if (sectionObject == null) {
                issues += UnitJsonIssue(sectionPath, "L000", "expected an object")
                return@forEachIndexed
            }
            val name = sectionObject.requiredString("name", "$sectionPath/name", issues)
                ?: return@forEachIndexed
            sectionObject.collectUnknown(SECTION_FIELDS, sectionPath, issues)

            val propertiesElement = sectionObject["properties"]
            if (propertiesElement == null) {
                issues += UnitJsonIssue(
                    "$sectionPath/properties",
                    "L006",
                    "missing required field \"properties\"",
                )
                return@forEachIndexed
            }
            if (propertiesElement !is JsonArray) {
                issues += UnitJsonIssue("$sectionPath/properties", "L000", "expected an array")
                return@forEachIndexed
            }

            val properties = mutableListOf<UnitProperty>()
            propertiesElement.forEachIndexed { propertyIndex, propertyElement ->
                val propertyPath = "$sectionPath/properties/$propertyIndex"
                val propertyObject = propertyElement as? JsonObject
                if (propertyObject == null) {
                    issues += UnitJsonIssue(propertyPath, "L000", "expected an object")
                    return@forEachIndexed
                }
                val key = propertyObject.requiredString("key", "$propertyPath/key", issues)
                    ?: return@forEachIndexed
                val value = propertyObject.requiredString("value", "$propertyPath/value", issues)
                    ?: return@forEachIndexed
                propertyObject.collectUnknown(PROPERTY_FIELDS, propertyPath, issues)
                nextPropertyId++
                properties += UnitProperty(
                    id = PropertyId(nextPropertyId),
                    key = key,
                    value = value,
                    extras = propertyObject.extras(PROPERTY_FIELDS),
                )
            }
            sections += UnitSection(
                id = SectionId(sectionIndex.toLong() + 1L),
                name = name,
                properties = properties,
                extras = sectionObject.extras(SECTION_FIELDS),
            )
        }

        if (issues.any { it.code != "L005" }) {
            return UnitDecodeResult.Failure(issues)
        }
        return UnitDecodeResult.Success(
            unit = DecodedUnit(
                id = UnitId(uuid),
                document = UnitDocument(
                    sections = sections,
                    extras = root.extras(ROOT_FIELDS),
                ),
            ),
            issues = issues,
        )
    }

    private fun failure(path: String, code: String, message: String): UnitDecodeResult {
        return UnitDecodeResult.Failure(listOf(UnitJsonIssue(path, code, message)))
    }

    private fun JsonObject.requiredString(
        field: String,
        path: String,
        issues: MutableList<UnitJsonIssue>,
    ): String? {
        val element = this[field]
        if (element == null) {
            issues += UnitJsonIssue(path, "L006", "missing required field \"$field\"")
            return null
        }
        val primitive = element as? JsonPrimitive
        if (primitive == null || !primitive.isString) {
            issues += UnitJsonIssue(path, "L000", "expected a string")
            return null
        }
        return primitive.content
    }

    private fun JsonObject.requiredInt(
        field: String,
        path: String,
        issues: MutableList<UnitJsonIssue>,
    ): Int? {
        val element = this[field]
        if (element == null) {
            issues += UnitJsonIssue(path, "L006", "missing required field \"$field\"")
            return null
        }
        val primitive = element as? JsonPrimitive
        if (primitive == null || primitive.isString) {
            issues += UnitJsonIssue(path, "L000", "expected an integer")
            return null
        }
        val value = primitive.intOrNull
        if (value == null) {
            issues += UnitJsonIssue(path, "L000", "expected an integer")
            return null
        }
        return value
    }

    private fun JsonObject.collectUnknown(
        known: Set<String>,
        parentPath: String,
        issues: MutableList<UnitJsonIssue>,
    ) {
        keys.filter { it !in known }.sorted().forEach { field ->
            issues += UnitJsonIssue(
                pointer(parentPath, field),
                "L005",
                "unknown field \"$field\" (preserved)",
            )
        }
    }

    private fun JsonObject.extras(known: Set<String>): Map<String, JsonElement> {
        val result = LinkedHashMap<String, JsonElement>()
        keys.filter { it !in known }.sorted().forEach { field ->
            this[field]?.let { result[field] = it }
        }
        return result
    }

    private fun kotlinx.serialization.json.JsonObjectBuilder.putExtras(
        extras: Map<String, JsonElement>,
        known: Set<String>,
    ) {
        extras.forEach { (key, value) ->
            if (key !in known) put(key, value)
        }
    }

    private fun pointer(parent: String, field: String): String {
        val escaped = field.replace("~", "~0").replace("/", "~1")
        return if (parent == "/") "/$escaped" else "$parent/$escaped"
    }

    private val ROOT_FIELDS = setOf("formatVersion", "uuid", "sections")
    private val SECTION_FIELDS = setOf("name", "properties")
    private val PROPERTY_FIELDS = setOf("key", "value")
}
