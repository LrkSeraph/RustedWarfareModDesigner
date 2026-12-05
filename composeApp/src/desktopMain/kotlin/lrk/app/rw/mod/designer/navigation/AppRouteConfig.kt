package lrk.app.rw.mod.designer.navigation

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclass

/**
 * Non-Android platforms have no reflection-based serialization. Every NavKey
 * subtype used by the app must be registered explicitly.
 */
val AppNavConfiguration: SavedStateConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(IntroRoute::class, IntroRoute.serializer())
            subclass(WorkspaceRoute::class, WorkspaceRoute.serializer())
        }
    }
}
