package lrk.lib.mod_core

import lrk.lib.mod_core.lint.ProjectResourceIndex
import lrk.lib.mod_core.TargetVersion
import lrk.lib.mod_core.lint.ProjectResourceKind
import lrk.lib.mod_core.lint.ResourceLookup
import lrk.lib.mod_core.lint.UnitLintCode
import lrk.lib.mod_core.lint.UnitPropertyLinter
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.PropertyId
import lrk.lib.mod_core.model.SectionId
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitProperty
import lrk.lib.mod_core.model.UnitSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UnitPropertyLinterTest {
    private val unitPath = ProjectPath.require("units/tank/tank.json")

    @Test
    fun acceptsPlainScalars() {
        val result = lint(
            "maxHp" to "6000",
            "price" to "500, gold=5",
            "canAttack" to "true",
            "shoot_light" to "#fafafa",
        )
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
    }

    @Test
    fun reportsWrongScalarTypes() {
        val result = lint(
            "maxHp" to "abc",
            "shootDelay" to "fast",
            "canAttack" to "yes",
            "shoot_light" to "red",
            "price" to "500 gold",
        )
        assertEquals(
            listOf(
                UnitLintCode.TYPE_INT,
                UnitLintCode.TYPE_NUMBER,
                UnitLintCode.TYPE_BOOL,
                UnitLintCode.TYPE_COLOR,
                UnitLintCode.TYPE_PRICE,
            ),
            result.diagnostics.map { it.code },
        )
    }

    @Test
    fun acceptsExpressionsAndLists() {
        val result = lint(
            "maxHp" to "if self.hp(lessThan=100)",
            "shootDelay" to "1 + 2",
            "canAttack" to "if self.energy(greaterThan=5)",
            "shoot_light" to "#fafafa",
            "mass" to "1,2",
        )
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
    }

    @Test
    fun resolvesImageRelativeToUnitDirectory() {
        val result = lint(
            "image" to "body.png",
            paths = listOf("units/tank/tank.json", "units/tank/body.png"),
        )
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
    }

    @Test
    fun resolvesRootAndRelativeImages() {
        val result = lint(
            "image" to "ROOT:images/body.png",
            "image_turret" to "turret.png",
            paths = listOf(
                "units/tank/tank.json",
                "images/body.png",
                "units/tank/turret.png",
            ),
        )
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
    }

    @Test
    fun rejectsPlainImageOnlyFoundInImagesFolder() {
        val result = lint(
            "image" to "body.png",
            paths = listOf("units/tank/tank.json", "images/body.png"),
        )
        assertEquals(listOf(UnitLintCode.RESOURCE_IMAGE), result.diagnostics.map { it.code })
        assertEquals("body.png", result.diagnostics.single().value)
    }

    @Test
    fun rejectsRootImageWithoutImagesSegment() {
        val result = lint(
            "image" to "ROOT:body.png",
            paths = listOf("units/tank/tank.json", "images/body.png"),
        )
        assertEquals(listOf(UnitLintCode.RESOURCE_IMAGE), result.diagnostics.map { it.code })
        assertEquals("ROOT:body.png", result.diagnostics.single().value)
    }

    @Test
    fun rejectsImageReachableOnlyByUniqueBasename() {
        val result = lint(
            "image" to "body.png",
            paths = listOf("units/tank/tank.json", "units/other/body.png"),
        )
        assertEquals(listOf(UnitLintCode.RESOURCE_IMAGE), result.diagnostics.map { it.code })
    }

    @Test
    fun reportsMissingImage() {
        val result = lint(
            "image" to "ROOT:images/missing.png",
            paths = listOf("units/tank/tank.json", "images/body.png"),
        )
        assertEquals(listOf(UnitLintCode.RESOURCE_IMAGE), result.diagnostics.map { it.code })
        assertEquals("ROOT:images/missing.png", result.diagnostics.single().value)
    }

    @Test
    fun skipsBuiltInAudioAndAcceptsProjectAudio() {
        val ok = lint(
            "shoot_sound" to "large_gun_fire1",
            paths = listOf("units/tank/tank.json"),
        )
        assertTrue(ok.diagnostics.isEmpty(), ok.diagnostics.toString())

        val path = lint(
            "shoot_sound" to "ROOT:audio/boom.ogg:0.5",
            paths = listOf("units/tank/tank.json", "audio/boom.ogg"),
        )
        assertTrue(path.diagnostics.isEmpty(), path.diagnostics.toString())
    }

    @Test
    fun reportsMissingAudioFile() {
        val result = lint(
            "shoot_sound" to "audio/missing.ogg",
            paths = listOf("units/tank/tank.json"),
        )
        assertEquals(listOf(UnitLintCode.RESOURCE_AUDIO), result.diagnostics.map { it.code })
    }

    @Test
    fun scalarImageOffsetIsNotTreatedAsResource() {
        val result = lint("image_offsetX" to "abc")
        assertEquals(listOf(UnitLintCode.TYPE_INT), result.diagnostics.map { it.code })
    }

    @Test
    fun ignoresBooleanImageSwitchAndIgnoreKeyword() {
        val result = lint(
            "image_back_always_use_full_image" to "true",
            "resourceAmount_setValue" to "IGNORE",
        )
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
    }

    @Test
    fun matchesPathsCaseInsensitively() {
        val result = lint(
            "image" to "ROOT:images/body.png",
            paths = listOf("units/tank/tank.json", "Images/Body.PNG"),
        )
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
    }

    @Test
    fun reportsKnownPropertyNewerThanTarget() {
        val result = lint(
            "allowCaptureWhenNeutralByAI" to "true",
            targetVersion = TargetVersion.V1_14,
        )
        val diagnostic = result.diagnostics.single()
        assertEquals(UnitLintCode.PROPERTY_VERSION, diagnostic.code)
        assertEquals("allowCaptureWhenNeutralByAI", diagnostic.key)
        assertEquals("1.15p9", diagnostic.requiredVersion)
    }

    @Test
    fun acceptsPatchVersionOnItsMainlineTarget() {
        val result = lint(
            "allowCaptureWhenNeutralByAI" to "true",
            targetVersion = TargetVersion.V1_15,
        )
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
    }

    @Test
    fun versionAndTypeDiagnosticsCanCoexist() {
        val result = lint(
            "allowCaptureWhenNeutralByAI" to "yes",
            targetVersion = TargetVersion.V1_13,
        )
        assertEquals(
            listOf(UnitLintCode.PROPERTY_VERSION, UnitLintCode.TYPE_BOOL),
            result.diagnostics.map { it.code },
        )
    }

    @Test
    fun unknownKeysStaySilent() {
        val result = lint("experimentalTag" to "yes", "myCustomKey" to "anything")
        assertTrue(result.diagnostics.isEmpty(), result.diagnostics.toString())
    }

    @Test
    fun resourceIndexSkipsEngineNamespaces() {
        val index = ProjectResourceIndex(listOf(ProjectPath.require("units/tank/tank.json")))
        assertEquals(ResourceLookup.SKIPPED, index.resolve("CUSTOM:dustL", unitPath, ProjectResourceKind.IMAGE))
        assertEquals(ResourceLookup.SKIPPED, index.resolve("AUTO", unitPath, ProjectResourceKind.IMAGE))
        assertEquals(ResourceLookup.SKIPPED, index.resolve("NONE", unitPath, ProjectResourceKind.IMAGE))
    }

    private fun lint(
        vararg properties: Pair<String, String>,
        paths: List<String> = listOf("units/tank/tank.json"),
        targetVersion: TargetVersion = TargetVersion.DEFAULT,
    ) = UnitPropertyLinter.lint(
        document = UnitDocument(
            sections = listOf(
                UnitSection(
                    id = SectionId(1),
                    name = "core",
                    properties = properties.mapIndexed { index, (key, value) ->
                        UnitProperty(PropertyId((index + 1).toLong()), key, value)
                    },
                ),
            ),
        ),
        unitPath = unitPath,
        resources = ProjectResourceIndex(paths.map(ProjectPath::require)),
        targetVersion = targetVersion,
    )
}
