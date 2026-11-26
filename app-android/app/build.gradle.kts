plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.guardianaltura.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.guardianaltura.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
        // Solo celulares de 64 bits (casi todos desde 2017). Con las 4 arquitecturas el APK pesaba 234 MB.
        ndk {
            abiFilters += "arm64-v8a"
            // Para el emulador del PC (x86_64): .\gradlew.bat :app:installDebug -Pemulador
            // Sin la bandera, el APK de los celulares queda igual (solo ARM).
            if (project.hasProperty("emulador")) abiFilters += "x86_64"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/triaje-assets"))
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// Las reglas viven en ../../triaje (fuente única). Se copian al APK en cada build.
val copiarTriaje by tasks.registering(Sync::class) {
    from(rootDir.resolve("../triaje")) { include("*.json") }
    into(layout.buildDirectory.dir("generated/triaje-assets/triaje"))
}
// Catálogo de flora y fauna, también con fuente única en ../../especies.
val copiarEspecies by tasks.registering(Sync::class) {
    from(rootDir.resolve("../especies")) { include("*.json", "*.onnx") }
    into(layout.buildDirectory.dir("generated/especies-assets/especies"))
}
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/especies-assets"))
// Voz pregrabada (ElevenLabs, ver ../../voz/generar_voz.py). Si falta, la app usa la voz del sistema.
val copiarVoz by tasks.registering(Sync::class) {
    from(rootDir.resolve("../voz/audios")) { include("*.mp3") }
    into(layout.buildDirectory.dir("generated/voz-assets/voz"))
}
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/voz-assets"))
// Base de conocimiento para preguntas (ver ../../conocimiento/construir.py).
val copiarConocimiento by tasks.registering(Sync::class) {
    from(rootDir.resolve("../conocimiento")) { include("fragmentos.json", "preguntas-frecuentes.json") }
    into(layout.buildDirectory.dir("generated/conocimiento-assets/conocimiento"))
}
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/conocimiento-assets"))
// Mascota 3D (frailejón con rig y animaciones) y su páramo 3D, fuente única en ../../frailejon-3d.
val copiarMascota by tasks.registering(Sync::class) {
    from(rootDir.resolve("../frailejon-3d/exports")) { include("frailejon.glb", "paramo.glb") }
    into(layout.buildDirectory.dir("generated/mascota-assets/modelos"))
}
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/mascota-assets"))
tasks.named("preBuild") { dependsOn(copiarTriaje, copiarEspecies, copiarVoz, copiarConocimiento, copiarMascota) }

dependencies {
    // Modelo de lenguaje en el celular (reemplaza a MediaPipe LLM Inference, que quedó en mantenimiento).
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.1")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    implementation(platform("androidx.compose:compose-bom:2025.01.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // QR de la visita: CameraX + ML Kit con el modelo incluido en el APK (funciona sin conexión;
    // la variante "play-services" descargaría el modelo y no sirve en modo avión).
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    // Clasificador de flora y fauna entrenado (ONNX, sin conexión).
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.31.1")
    // Orientación de las fotos elegidas de la galería (flora y fauna).
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // Visor 3D (Filament) para la mascota. 2.3.0 es la última que acepta AGP 8.7 / compileSdk 35:
    // las 3.x y 4.x traen Compose 2026 y piden compileSdk 36.
    implementation("io.github.sceneview:sceneview:2.3.0")

    testImplementation("junit:junit:4.13.2")
}
