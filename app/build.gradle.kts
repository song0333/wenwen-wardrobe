plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("io.github.takahirom.roborazzi")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlinx.kover")
}

// Room schema 导出入仓，迁移时对照旧结构
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

android {
    namespace = "com.wenwen.wardrobe"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.wenwen.wardrobe"
        minSdk = 33
        targetSdk = 34
        versionCode = (System.getenv("VERSION_CODE") ?: "1003").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "0.1.0-test.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("KEYSTORE")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = rootProject.file(keystorePath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // 单元测试覆盖率报告（JaCoCo），只影响 debug 构建
            enableUnitTestCoverage = true
        }
        release {
            // R8 裁剪未用代码（material-icons-extended 只用约 14 个图标，
            // 未裁剪时整包图标进 dex，APK 约 42MB、下载和安装都慢），
            // 并同步裁剪未用资源。debug 不开，截图与单测口径不变。
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (!System.getenv("KEYSTORE").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    lint { abortOnError = true; checkReleaseBuilds = false }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // Ed25519 verification only (#603): lightweight API, no JCA provider.
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    // QR decode only (#645 slice 3): pure Java, no GMS, QR format only.
    implementation("com.google.zxing:core:3.5.4")
    testImplementation("junit:junit:4.13.2")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.test:runner:1.6.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.76.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.76.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-junit-rule:1.76.0")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// 覆盖率门禁（TEST-PLAN 代码层）：行 80、分支 70，只涨不降，降阈值不许。
// 界面层不追行覆盖，靠截图测试和交互测试把关，所以排除 ui 包和入口。
kover {
    reports {
        filters {
            excludes {
                classes(
                    "com.wenwen.wardrobe.ui.*",
                    "com.wenwen.wardrobe.MainActivity*",
                    "com.wenwen.wardrobe.update.UpdateClient*",
                    "com.wenwen.wardrobe.update.UpdateInstaller*",
                    "*ComposableSingletons*",
                )
            }
        }
        verify {
            rule {
                bound {
                    minValue = 80
                    coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.LINE
                }
                bound {
                    minValue = 70
                    coverageUnits = kotlinx.kover.gradle.plugin.dsl.CoverageUnit.BRANCH
                }
            }
        }
    }
}

kotlin { compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 } }

// 全量 JVM 单测口径（Issue #560 B1）：CI 与本地同一命令跑全部单测，
// 只显式排除两个截图类（截图走 Screenshot replay 双遍复录门禁，
// 不在 Test job 渲染）。排除靠 -PexcludeScreenshotTests 属性门控，
// recordRoborazziDebug 不带该属性，复录与长按/字体基准步不受影响。
// 新增排除类须单独审查登记 docs/COVERAGE-BASELINE.md，不许扩大名单消失败。
if (project.hasProperty("excludeScreenshotTests")) {
    tasks.withType<Test>().configureEach {
        filter {
            excludeTestsMatching("com.wenwen.wardrobe.ScreenshotTest")
            excludeTestsMatching("com.wenwen.wardrobe.AsyncPhotoScreenshotTest")
        }
    }
}
