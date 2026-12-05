package lrk.lib.mod_core.importer

import lrk.lib.mod_core.file.ProjectFileClassifier
import lrk.lib.mod_core.wire.DecodedUnit
import java.nio.file.Path
import java.util.UUID

enum class ImportedAssetKind {
    IMAGE,
    AUDIO
}

enum class ImportIssueSeverity {
    ERROR,
    WARNING
}

data class ImportIssue(
    val code: String,
    val severity: ImportIssueSeverity,
    val message: String,
    /** Path inside the source archive, or a filesystem path for directory sources. */
    val source: String? = null,
    val line: Int? = null
)

data class ImportedUnit(
    val source: String,
    val output: String,
    val sha256: String,
    val renamed: Boolean,
    val uuidGenerated: Boolean,
    val unit: DecodedUnit
)

data class ImportedAsset(
    val source: String,
    val output: String,
    val kind: ImportedAssetKind,
    val sha256: String,
    val renamed: Boolean
)

data class ExistingModImportResult(
    val success: Boolean,
    val target: Path,
    val units: List<ImportedUnit>,
    val assets: List<ImportedAsset>,
    val copiedFiles: List<String>,
    val issues: List<ImportIssue>
) {
    val errors: List<ImportIssue>
        get() = issues.filter { it.severity == ImportIssueSeverity.ERROR }

    val warnings: List<ImportIssue>
        get() = issues.filter { it.severity == ImportIssueSeverity.WARNING }
}

/**
 * Options for [ExistingModImporter].
 *
 * [uuidProvider] is called only for unit files that do not contain a usable
 * `[comment_metadata] uuid`. Inject a deterministic provider in tests.
 *
 * A root `README.md` is an attached project document, so it is copied even when
 * [copyOtherFiles] is false. Nested README files remain ordinary other files.
 */
data class ImportOptions(
    val imageExtensions: Set<String> = ProjectFileClassifier.IMAGE_EXTENSIONS,
    val audioExtensions: Set<String> = ProjectFileClassifier.AUDIO_EXTENSIONS,
    val copyOtherFiles: Boolean = true,
    val rewriteResourceReferences: Boolean = true,
    val uuidProvider: () -> String = { UUID.randomUUID().toString() }
) {
    init {
        require(imageExtensions.none { it.startsWith(".") }) { "imageExtensions must not contain dots" }
        require(audioExtensions.none { it.startsWith(".") }) { "audioExtensions must not contain dots" }
    }
}
