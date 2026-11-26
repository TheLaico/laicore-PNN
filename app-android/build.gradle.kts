plugins {
    // AGP 8.7: la versión más alta que abre Android Studio 2024.2 (Ladybug).
    id("com.android.application") version "8.7.3" apply false
    // Kotlin 2.4: LiteRT-LM 0.19 trae metadatos de Kotlin 2.4.
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.4.21" apply false
}
