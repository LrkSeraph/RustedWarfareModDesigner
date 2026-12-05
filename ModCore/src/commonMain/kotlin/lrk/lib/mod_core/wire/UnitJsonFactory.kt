package lrk.lib.mod_core.wire

import lrk.lib.mod_core.model.PropertyId
import lrk.lib.mod_core.model.SectionId
import lrk.lib.mod_core.model.UnitDocument
import lrk.lib.mod_core.model.UnitId
import lrk.lib.mod_core.model.UnitProperty
import lrk.lib.mod_core.model.UnitSection
import lrk.lib.mod_core.util.Uuids
import lrk.lib.mod_core.wire.DecodedUnit

/** Creates new unit documents without going through an INI file. */
object UnitJsonFactory {
    fun minimal(
        name: String,
        mass: String,
        radius: String,
        price: String,
        maxHp: String,
        uuid: String = Uuids.random(),
    ): DecodedUnit {
        var nextPropertyId = 0L
        fun property(key: String, value: String): UnitProperty {
            nextPropertyId++
            return UnitProperty(PropertyId(nextPropertyId), key, value)
        }

        return DecodedUnit(
            id = UnitId(uuid),
            document = UnitDocument(
                sections = listOf(
                    UnitSection(
                        id = SectionId(1),
                        name = "core",
                        properties = listOf(
                            property("name", name),
                            property("mass", mass),
                            property("radius", radius),
                            property("price", price),
                            property("maxHp", maxHp),
                        ),
                    ),
                    UnitSection(
                        id = SectionId(2),
                        name = "graphics",
                        properties = listOf(property("image", "")),
                    ),
                    UnitSection(
                        id = SectionId(3),
                        name = "attack",
                        properties = listOf(
                            property("canAttack", "true"),
                            property("canAttackFlyingUnits", "true"),
                            property("canAttackLandUnits", "true"),
                            property("canAttackUnderwaterUnits", "false"),
                        ),
                    ),
                    UnitSection(
                        id = SectionId(4),
                        name = "movement",
                        properties = listOf(property("movementType", "LAND")),
                    ),
                ),
            ),
        )
    }
}
