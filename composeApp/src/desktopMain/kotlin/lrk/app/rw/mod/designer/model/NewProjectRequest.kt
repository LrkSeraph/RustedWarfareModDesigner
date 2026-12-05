package lrk.app.rw.mod.designer.model

import lrk.lib.mod_core.ModVersion

/** Input for creating a new project from the Intro stage. */
data class NewProjectRequest(
    val name: String,
    val path: String,
    val description: String = "",
    val minVersion: ModVersion = ModVersion.V_1_16,
)
