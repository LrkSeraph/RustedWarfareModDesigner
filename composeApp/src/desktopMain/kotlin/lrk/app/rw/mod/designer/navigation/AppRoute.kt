package lrk.app.rw.mod.designer.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Stage-level routes. Document tabs are not routes.
 *
 * [path] is a human-readable/debug representation; it is intentionally not part
 * of the serialized payload.
 */
@Serializable
sealed interface AppRoute : NavKey {
    val path: String
}

@Serializable
data object IntroRoute : AppRoute {
    override val path: String get() = "/intro"
}

@Serializable
data class WorkspaceRoute(val projectPath: String) : AppRoute {
    override val path: String
        get() = "/workspace?project=${encode(projectPath)}"
}

private fun encode(value: String): String =
    URLEncoder.encode(value, Charsets.UTF_8.name()).replace("+", "%20")

private fun decode(value: String): String = URLDecoder.decode(value, Charsets.UTF_8.name())

/** Parses the debug path form back into a route; useful for logs/tests. */
fun appRouteFromPath(path: String): AppRoute? {
    if (path == IntroRoute.path) return IntroRoute
    val prefix = "/workspace?project="
    if (!path.startsWith(prefix)) return null
    val project = decode(path.removePrefix(prefix))
    return if (project.isBlank()) null else WorkspaceRoute(project)
}
