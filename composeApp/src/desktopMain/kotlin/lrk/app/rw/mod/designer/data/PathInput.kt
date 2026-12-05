package lrk.app.rw.mod.designer.data

/**
 * Normalizes a path typed or pasted into a dialog.
 *
 * Explorer's "Copy as path" wraps the value in double quotes on Windows. The
 * quotes are not part of the path and would otherwise create a file literally
 * named `"C:\...`, so strip one matching pair before handing it to `Path`.
 */
fun String.normalizePathInput(): String = trim().removeSurrounding("\"").trim()
