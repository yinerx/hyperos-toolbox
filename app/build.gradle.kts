import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProps = Properties().apply {
    val file = rootProject.file("gradle.properties-local")
    if (file.exists()) {
        file.reader(Charsets.UTF_8).use { load(it) }
    }
}

fun secret(property: String, env: String): String =
    localProps.getProperty(property)?.takeIf { it.isNotBlank() }
        ?: System.getenv(env)?.takeIf { it.isNotBlank() }
        ?: ""

val releaseStoreFile = secret("RELEASE_STORE_FILE", "HYPEROS_TOOLBOX_STORE_FILE")
    .ifBlank { "keystore/hyperos-toolbox.jks" }
    .let { rootProject.file(it) }
val releaseStorePassword = secret("RELEASE_STORE_PASSWORD", "HYPEROS_TOOLBOX_STORE_PASSWORD")
val releaseKeyAlias = secret("RELEASE_KEY_ALIAS", "HYPEROS_TOOLBOX_KEY_ALIAS")
val releaseKeyPassword = secret("RELEASE_KEY_PASSWORD", "HYPEROS_TOOLBOX_KEY_PASSWORD")
val hasReleaseSigning = releaseStoreFile.isFile &&
    releaseStorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty()

android {
    namespace = "com.yiner.hyperostoolbox"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.yiner.hyperostoolbox"
        minSdk = 31
        targetSdk = 36
        versionCode = 6
        versionName = "1.2.1"
        buildConfigField("String", "GITHUB_REPO", "\"yinerx/hyperos-toolbox\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("sideload") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("sideload")
            }
        }
        debug {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("sideload")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            // 截图测试：./gradlew :app:testDebugUnitTest -Pscreenshots=<输出目录>
            it.systemProperty("screenshots.dir", (project.findProperty("screenshots") as String?) ?: "")
            it.maxHeapSize = "2g"
        }
    }

    buildFeatures {
        buildConfig = true
        compose = true
        aidl = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.2")
    implementation(platform("androidx.compose:compose-bom:2026.11.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
