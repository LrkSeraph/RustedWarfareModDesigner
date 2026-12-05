package lrk.app.rw.mod.designer.ui.preview

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import lrk.lib.mod_core.convert.ConversionResult
import lrk.lib.mod_core.convert.UnitsIniToJsonConverter
import lrk.lib.mod_core.model.ProjectEntry
import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.UnitAtPath
import lrk.lib.mod_core.model.UnitId

/**
 * Integration smoke test for the real kit: every representative field added in
 * this pass must survive ini parsing, `copyFrom` merging and asset resolution.
 */
class UnitKitSmokeTest {
    @Test
    fun `representative kit units build with the new render fields`() = runBlocking {
        val kit = UnitKit.root()
        val expectations = listOf(
            "units/tanks/tank.ini" to { visual: UnitVisual -> visual.body.width > 0 },
            "units/helicopter/helicopter.ini" to { visual: UnitVisual -> visual.parts.isNotEmpty() },
            "units/nukes/nuke_launcher.ini" to { visual: UnitVisual -> visual.back != null },
            "units/classic_bugs/bug_fly/bug_fly.ini" to { visual: UnitVisual -> visual.fixedFiring },
            "units/heavy_sub/heavy_sub.ini" to { visual: UnitVisual -> visual.underwater },
        )
        expectations.forEach { (relative, check) ->
            val text = Files.readString(kit.resolve(relative), StandardCharsets.UTF_8)
            val document = when (val converted = UnitsIniToJsonConverter.convert(text)) {
                is ConversionResult.Success -> converted.value.document
                is ConversionResult.Failure -> error("$relative does not parse: ${converted.issues}")
            }
            val path = ProjectPath.require(relative)
            val unit = UnitAtPath(
                path = path,
                unit = ProjectEntry.Unit(UnitId(relative), document),
            )
            val visual = UnitPreviewRepository.load(kit, unit)
            assertNotNull(visual.body)
            assertTrue(check(visual), "unexpected render model for $relative")
        }
    }
}
