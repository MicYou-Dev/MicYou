rootProject.name = "MicYou"

// 兼容模式检测：-Pmicyou.androidCompat=api21
// PowerShell 中需用引号包裹参数："-Pmicyou.androidCompat=api21"
val compatLevel = gradle.startParameter.projectProperties["micyou.androidCompat"]?.takeIf { it.isNotBlank() }
require(compatLevel == null || compatLevel == "api21") {
    "Unsupported micyou.androidCompat value '$compatLevel'. Supported value: api21."
}
val isApi21Compat = compatLevel == "api21"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven {
            url = uri("https://jitpack.io")
        }
    }

    versionCatalogs {
        create("libs") {
            if (isApi21Compat) {
                version("agp", "8.9.1")
                version("kotlin", "2.1.20")
                version("android-compileSdk", "36")
                version("android-minSdk", "21")
                version("android-targetSdk", "29")
                version("androidx-activity", "1.8.2")
                version("androidx-core", "1.12.0")
                version("androidx-lifecycle", "2.8.0")
                version("compose-bom", "2024.09.00")
                version("ktor", "3.0.3")
                version("kotlinx-serialization", "1.7.3")
                version("materialKolor", "1.7.1")
            }
        }
    }
}

include(":composeApp")
