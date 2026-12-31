import java.io.StringReader
import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

// 兼容模式检测：-Pmicyou.androidCompat=api21
val compatLevel = providers.gradleProperty("micyou.androidCompat").orNull?.takeIf { it.isNotBlank() }
val androidCompat = compatLevel == "api21"

if (androidCompat) {
    apply(plugin = "org.jetbrains.kotlin.android")
}

val localPropsText = providers.fileContents(layout.projectDirectory.file("../local.properties")).asText.orNull
val localProps = Properties().apply {
    if (!localPropsText.isNullOrEmpty()) {
        load(StringReader(localPropsText))
    }
}
fun escapeBuildConfigString(value: String): String =
    value.replace("\\", "\\\\").replace("\"", "\\\"")

val aifadianApiToken = escapeBuildConfigString(localProps.getProperty("AIFADIAN_API_TOKEN", ""))
val aifadianUserId = escapeBuildConfigString(localProps.getProperty("AIFADIAN_USER_ID", ""))

android {
    namespace = "com.lanrhyme.micyou"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.lanrhyme.micyou"
        minSdk = (if (androidCompat) libs.versions.compat.android.minSdk.get() else libs.versions.android.minSdk.get()).toInt()
        targetSdk = (if (androidCompat) libs.versions.compat.android.targetSdk.get() else libs.versions.android.targetSdk.get()).toInt()
        versionCode = project.property("project.version.code").toString().toInt()
        versionName = project.property("project.version").toString()
        buildConfigField("String", "AIFADIAN_API_TOKEN", "\"$aifadianApiToken\"")
        buildConfigField("String", "AIFADIAN_USER_ID", "\"$aifadianUserId\"")

        if (androidCompat) {
            // 兼容模式：显式启用 MultiDex
            // Android 5.0 (API 21) 虽宣称 ART 原生支持 MultiDex，但部分厂商设备 (如华为 P7 API 22)
            // 存在 DEX 加载 bug：第二个 DEX 中的合成类会抛 NoClassDefFoundError。
            multiDexEnabled = true

            // 32位架构支持
            ndk {
                abiFilters += listOf("armeabi-v7a", "x86")
            }
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    val keystorePath = providers.environmentVariable("ANDROID_KEYSTORE_PATH").orNull
    val keystorePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").orNull
    val keyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").orNull
    val keyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").orNull

    val hasReleaseSigning =
        !keystorePath.isNullOrEmpty() &&
        !keystorePassword.isNullOrEmpty() &&
        !keyAlias.isNullOrEmpty() &&
        !keyPassword.isNullOrEmpty()

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = file(keystorePath!!)
                storePassword = keystorePassword
                this.keyAlias = keyAlias
                this.keyPassword = keyPassword
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = if (androidCompat) false else true
            isShrinkResources = if (androidCompat) false else true
            if (!androidCompat) {
                proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            }

            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = if (androidCompat) JavaVersion.VERSION_1_8 else JavaVersion.VERSION_11
        targetCompatibility = if (androidCompat) JavaVersion.VERSION_1_8 else JavaVersion.VERSION_11
        if (androidCompat) {
            // 兼容模式：启用核心库脱糖 (core library desugaring)
            // 让低版本 Android 设备可用 Java 8+ 标准库 API
            isCoreLibraryDesugaringEnabled = true
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
        disable += listOf("ExpiredTargetSdkVersion")
    }

    if (androidCompat) {
        // 兼容模式：使用 compat 源集的 haze 兼容实现
        sourceSets {
            getByName("main") {
                kotlin.srcDir("src/compat/kotlin")
            }
        }
    } else {
        // 正常模式：使用 normal 源集的 haze 桥接实现
        sourceSets {
            getByName("main") {
                kotlin.srcDir("src/normal/kotlin")
            }
        }
    }
}

// Kotlin 2.3+ 使用 compilerOptions DSL 替代已废弃的 kotlinOptions
// 兼容模式经 apply() 引入 kotlin-android，没有生成 kotlin {} 访问器，按类型配置扩展
extensions.configure<org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension> {
    compilerOptions {
        jvmTarget.set(
            if (androidCompat) org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_1_8
            else org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
        )
    }
}

// 兼容模式：强制降级依赖版本以支持 minSdk 21
if (androidCompat) {
    configurations.all {
        resolutionStrategy {
            val activityCompatVersion = libs.versions.compat.androidx.activity.get()
            force("androidx.activity:activity:$activityCompatVersion")
            force("androidx.activity:activity-compose:$activityCompatVersion")
            force("androidx.activity:activity-ktx:$activityCompatVersion")
            force("androidx.core:core-ktx:${libs.versions.compat.androidx.core.get()}")
            force("androidx.lifecycle:lifecycle-viewmodel-compose:${libs.versions.compat.androidx.lifecycle.get()}")
            force("androidx.lifecycle:lifecycle-runtime-compose:${libs.versions.compat.androidx.lifecycle.get()}")
            force("io.ktor:ktor-network:${libs.versions.compat.ktor.get()}")
            force("io.ktor:ktor-client-core:${libs.versions.compat.ktor.get()}")
            force("io.ktor:ktor-client-okhttp:${libs.versions.compat.ktor.get()}")
            force("io.ktor:ktor-client-content-negotiation:${libs.versions.compat.ktor.get()}")
            force("io.ktor:ktor-serialization-kotlinx-json:${libs.versions.compat.ktor.get()}")
            force("org.jetbrains.kotlinx:kotlinx-coroutines-android:${libs.versions.compat.kotlinx.coroutines.get()}")
            force("org.jetbrains.kotlinx:kotlinx-coroutines-core:${libs.versions.compat.kotlinx.coroutines.get()}")
            force("org.jetbrains.kotlinx:kotlinx-serialization-core:${libs.versions.compat.kotlinx.serialization.get()}")
            force("org.jetbrains.kotlinx:kotlinx-serialization-protobuf:${libs.versions.compat.kotlinx.serialization.get()}")
            force("org.jetbrains.kotlinx:kotlinx-serialization-json:${libs.versions.compat.kotlinx.serialization.get()}")
            force("com.materialkolor:material-kolor:${libs.versions.compat.materialKolor.get()}")
            force("androidx.compose:compose-bom:${libs.versions.compat.compose.bom.get()}")
            val compatM3 = libs.versions.compat.compose.material3.get()
            val compatUi = libs.versions.compat.compose.ui.get()
            eachDependency {
                if (requested.group?.startsWith("androidx.compose") == true) {
                    if (requested.name == "compose-bom") return@eachDependency
                    if (requested.name in setOf("runtime-retain", "runtime-annotation", "runtime-tracing")) return@eachDependency
                    when {
                        requested.group == "androidx.compose.material3" -> useVersion(compatM3)
                        else -> useVersion(compatUi)
                    }
                }
            }
        }
    }
}

dependencies {
    if (androidCompat) {
        // 兼容模式：MultiDex 库 + core library desugaring
        implementation("androidx.multidex:multidex:${libs.versions.compat.multidex.get()}")
        coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:${libs.versions.compat.desugarJdkLibs.get()}")
    }

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.viewmodelCompose)
    implementation(libs.androidx.lifecycle.runtimeCompose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.ktor.network)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.protobuf)
    implementation(libs.kotlinx.serialization.json)
    if (!androidCompat) {
        // RevoUI and Haze require API 23+. The API 21 flavor uses plain Material controls in src/compat.
        implementation(libs.haze)
        implementation(libs.revo.ui)
    }
    implementation(libs.materialKolor) {
        if (androidCompat) {
            exclude(group = "org.jetbrains.compose.ui")
            exclude(group = "org.jetbrains.compose.runtime")
            exclude(group = "org.jetbrains.compose.foundation")
            exclude(group = "org.jetbrains.compose.material")
            exclude(group = "org.jetbrains.compose.animation")
        }
    }
    implementation(libs.concentus)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
