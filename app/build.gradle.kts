plugins {
    id("com.android.application") version "8.13.1"
    id("org.jetbrains.kotlin.android") version "2.2.20"
}

val apkGroup = providers.gradleProperty("apkGroup").orNull
require(apkGroup == null || apkGroup in setOf("A", "B")) { "Use -PapkGroup=A or -PapkGroup=B" }

val selectedAssets = apkGroup?.let { group ->
    val strategyTwo = listOf(
        "rgb_opaque.webp",
        "rgba_opaque.png",
        "rgba_semitransparent.webp",
        "rgba_transparent.webp"
    )
    val files = if (group == "B") strategyTwo else strategyTwo.map { it.substringBeforeLast('.') + ".png" }
    layout.buildDirectory.dir("selected-assets/$group").also { directory ->
        val selectAssets = tasks.register<Sync>("selectApkAssets") {
            from(rootProject.file("fixtures")) {
                include(files)
            }
            into(directory)
        }
        tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(selectAssets) }
    }
}

android {
    namespace = "org.example.webplosslesslab"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.example.webplosslesslab"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets.getByName("main").apply {
        if (selectedAssets == null) {
            assets.setSrcDirs(listOf(rootProject.file("fixtures"), rootProject.file("counterexamples")))
        } else {
            java.setSrcDirs(listOf("src/apkComparison/java"))
            assets.setSrcDirs(listOf(selectedAssets))
        }
    }
    androidResources.noCompress += listOf("png", "webp")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
