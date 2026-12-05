package lrk.app.rw.mod.designer.model

import lrk.lib.mod_core.model.ProjectPath
import lrk.lib.mod_core.model.UnitId

/** Stable identity of an open document. */
sealed interface DocumentKey {
    /** Unit documents are keyed by identity, so renaming a unit keeps the tab. */
    data class Unit(val id: UnitId) : DocumentKey

    /** Every other project file is keyed by its path. */
    data class File(val path: ProjectPath) : DocumentKey
}
