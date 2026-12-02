import org.jetbrains.compose.ExperimentalComposeLibrary
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
    alias(libs.plugins.kover)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.cyclonedx)
}

kotlin {
    // A library since AGP 9: the Kotlin Multiplatform plugin no longer shares a project with
    // `com.android.application`, so the APK — manifest, launcher, widget, signing, version — is
    // built by :androidApp, which depends on this module. Here stays everything the Android and
    // desktop UI have in common.
    android {
        namespace = "de.fampopprol.dhbwhorb.composeapp"
        // Compose 1.13 AARs (material3 1.13 pulls them in) require compileSdk 37.1. The release
        // build runs checkAndroidMainAarMetadata on this module too, not only on :androidApp.
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }

        // Compose Multiplatform resources are packed as Android assets, which the KMP library
        // plugin only produces with Android resources switched on.
        androidResources {
            enable = true
        }

        withHostTest {
            isReturnDefaultValues = true
        }

        // The instrumented suite moved to :androidApp with the code it exercises.
    }

    // No iOS targets since P7: the iOS app is SwiftUI and links `Shared.framework`. Compose
    // here would only be dead weight in a binary nothing imports — and it would quietly re-open
    // the door for a Compose dependency to reach `:presentation`.

    jvm("desktop")

    // Configure source set hierarchy
    applyDefaultHierarchyTemplate()

    sourceSets {
        androidMain.dependencies {
            implementation(compose.preview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.security.crypto)
            implementation(libs.androidx.work.runtime.ktx)
            implementation(libs.ktor.client.okhttp)
            // Ensure OkHttp core is present for DoH
            implementation(libs.okhttp)
            // Use OkHttp DNS-over-HTTPS for fallback
            implementation(libs.okhttp.dnsoverhttps)
            // Foldable device support via WindowInfoTracker and FoldingFeature
            implementation(libs.koin.android)
            implementation(libs.androidx.window)
        }
        commonMain.dependencies {
            api(projects.core.common)
            api(projects.domain)
            api(projects.data)
            api(projects.services)
            api(projects.presentation)
            api(projects.shared)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)

            implementation(compose.runtime)
            implementation(compose.foundation)
            // Pinned to an alpha on purpose, re-checked in P9.
            //
            // The UI is built on Material 3 Expressive: `MaterialExpressiveTheme` in Theme.kt, the
            // expressive type scale in Type.kt, `LoadingIndicator` on the login and documents
            // screens, `ButtonGroupDefaults` in the design settings. On the newest stable release
            // (1.9.0) `ExperimentalMaterial3ExpressiveApi` is internal and `LoadingIndicator` does
            // not exist — tried in P9, 45 compile errors.
            //
            // The old comment here warned against "upgrading to stable (1.10.0)". There is no such
            // release: the artefact goes 1.9.0 → 1.10.0-alphaNN → 1.11.0-alphaNN → 1.12.0-alphaNN.
            // Keep it on the line that matches the Compose Multiplatform runtime: 1.12.0-alpha03 is
            // the last of the 1.12 line and is built against 1.12.0-beta01, for CMP 1.12.2. The 1.13
            // builds run ahead of it, so moving there is a runtime bump, not a version bump. A
            // mismatched pair compiles but fails at run time with AbstractMethodError.
            //
            // Since P7 this only ships to Android and Desktop — the iOS app is SwiftUI and
            // never sees Compose.
            implementation(libs.compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            // androidx.compose.ui.tooling.preview.Preview — the non-deprecated replacement for
            // org.jetbrains.compose.ui.tooling.preview.Preview — ships to Android and Desktop as a
            // side effect of other dependencies, but commonMain code needs it declared explicitly.
            implementation(compose.preview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.androidx.navigation.compose)
            implementation(libs.kotlinx.datetime)
            implementation(libs.material.icons.extended)
            implementation(libs.napier)
            implementation(libs.kotlinx.datetime.v040)
            implementation(libs.kotlinx.serialization.json)
            implementation("com.materialkolor:material-kolor:5.0.1") {
                exclude(group = "org.jetbrains.compose.material3", module = "material3")
            }
        }

        commonTest.dependencies {
            // Only the tests that belong to this module are left: the Compose UI, navigation and
            // the Koin graph as the app assembles it. Everything below the UI moved into its own
            // module's commonTest in P9.
            implementation(projects.core.testing)
            implementation(libs.androidx.sqlite.bundled)
            implementation(libs.ktor.client.core)
            implementation(libs.kotlin.test)
            @OptIn(ExperimentalComposeLibrary::class)
            implementation(compose.uiTest)
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
        }


        val desktopTest by getting {
            dependencies {
                implementation(libs.koin.test)
                // MigrationTestHelper reads the schema exports in data/schemas/ and opens real
                // database files — the migration guard cannot run against an in-memory database.
                implementation(libs.androidx.room.testing)
            }
        }

        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutinesSwing)
                implementation(libs.java.keyring)
                implementation(libs.ktor.client.cio)
                implementation(libs.ktor.client.okhttp)
            }
        }
    }
}

// Compose UI tests render real UI and need an Android runtime (Build.FINGERPRINT); they work on
// the desktop JVM and are covered by desktopTest instead. Same rule as before the split.
tasks.withType<Test>().matching { it.name == "testAndroidHostTest" }.configureEach {
    exclude(
        "**/AppTest.class",
        "**/AppRoutingTest.class",
        "**/LoginFormTest.class",
        "**/ui/**/*Test.class",
        "**/Phase8StabilityTest.class"
    )
}

dependencies {
    // Aggregate the library modules into this project's coverage report — after the module split
    // the report would otherwise only cover the UI layer.
    kover(projects.core.common)
    kover(projects.domain)
    kover(projects.data)
    kover(projects.services)
    kover(projects.presentation)
}

val javaToolchains = extensions.getByType<JavaToolchainService>()

// The Compose Desktop tasks that end up calling jpackage.  Named by format rather than by matching
// "package", so that an Android task of that name could never resolve a desktop JDK.
val desktopPackagingTask = Regex(
    "package(Release)?(Deb|Msi|Dmg|Exe|Rpm|Pkg|DistributionForCurrentOS)" +
        "|(create|run)(Release)?Distributable" +
        "|checkRuntime|createRuntimeImage|suggestRuntimeModules|notarize.*"
)
val isDesktopPackagingBuild = gradle.startParameter.taskNames.any {
    desktopPackagingTask.matches(it.substringAfterLast(':'))
}

compose.desktop {
    application {
        mainClass = "de.fampopprol.dhbwhorb.MainKt"

        // jpackage ships only with a full JDK, and by default the packaging tasks inherit
        // whatever JVM the Gradle daemon happens to run on.  That is not dependable:
        // gradle/gradle-daemon-jvm.properties accepts any JDK 21, and the JBR bundled inside
        // Android Studio satisfies that while shipping no jpackage — checkRuntime then fails
        // with "'jpackage' is missing".
        //
        // Azul is requested instead: Android Studio's JBR cannot satisfy that vendor
        // constraint, every Zulu JDK carries jpackage, the CI runners already install it via
        // setup-java, and the foojay resolver in settings.gradle.kts provisions it anywhere
        // else.  That makes the packaging JDK, and so the runtime inside the Deb and Msi, the
        // same everywhere, whatever JVM the daemon ended up on.
        //
        // Only packaging resolves it.  Doing this for every build made an Android APK depend
        // on a desktop JDK it never uses, which breaks builders that ship a single OpenJDK,
        // such as IzzyOnDroid's.  An abbreviated task name falls back to the daemon's JVM.
        if (isDesktopPackagingBuild) {
            javaHome = javaToolchains.launcherFor {
                languageVersion.set(JavaLanguageVersion.of(21))
                vendor.set(JvmVendorSpec.AZUL)
            }.get().metadata.installationPath.asFile.absolutePath
        }

        buildTypes.release.proguard {
            isEnabled.set(false)
        }

        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb)
            // The name users install: `apt install horb-studenten-app`, the MSI's install folder and
            // the launcher. Up to 3.0.7 it was dhbw-horb-student-app; the apt repository publishes a
            // transitional package under the old name (deploy-pages.yml) so existing installs move.
            packageName = "horb-studenten-app"
            packageVersion = "3.0.7"
            // Avoid SSL trust chain issues in packaged apps caused by missing JDK modules.
            includeAllModules = true
            modules(
                "java.base",
                "java.datatransfer",
                "java.desktop",
                "java.instrument",
                "java.logging",
                "java.management",
                "java.prefs",
                "java.xml",
                "jdk.crypto.ec",
                "jdk.security.auth",
                "jdk.unsupported"
            )

            windows {
                iconFile.set(project.file("icon.ico"))
                // Pinned to what jpackage derived from the old package name
                // (UUID.nameUUIDFromBytes("UpgradeCode/Unknown/dhbw-horb-student-app")), so the
                // renamed MSI upgrades an installed dhbw-horb-student-app instead of sitting next
                // to it. Never change it: a new value means Windows sees a different product.
                upgradeUuid = "b819702f-ffb2-3218-9b81-f241f8f4683d"
            }
            linux {
                iconFile.set(project.file("icon.png"))
            }
        }
    }
}


compose.resources {
    packageOfResClass = "de.fampopprol.dhbwhorb.resources"
    publicResClass = true
    generateResClass = always
}

// ─── Kover — KMP-unified coverage ────────────────────────────────────────────
kover {
    currentProject {
        // Instrument both Android (host tests) and Desktop (JVM) compilations.
        // Native targets (iOS, which is SwiftUI and not part of this module) are skipped
        // because they cannot produce JVM bytecode for instrumentation.
        createVariant("kmpCoverage") {
            // The KMP Android library plugin has no build types: Kover names the Android variant
            // after the target, "android", and it covers the host tests.
            addWithDependencies("android")
            addWithDependencies("desktop")      // Desktop / JVM tests
        }
    }

    reports {
        variant("kmpCoverage") {
            // XML consumed by SonarCloud
            xml {
                onCheck = false
                xmlFile = layout.buildDirectory.file("reports/kover/report.xml")
            }
            // Human-readable HTML report uploaded as a CI artefact
            html {
                onCheck = false
                htmlDir = layout.buildDirectory.dir("reports/kover/html")
            }
        }

        filters {
            excludes {
                // Room-generated DAOs / databases
                packages(
                    "*.generated.*",
                    "*.BuildConfig",
                    "de.fampopprol.dhbwhorb.resources",           // Compose-generated resources
                    "de.fampopprol.dhbwhorb.*_Impl",              // Room _Impl classes
                )
                annotatedBy(
                    "androidx.room.Database",
                    "androidx.room.Dao",
                )
                // Build-config and generated source trees
                classes(
                    "*_Factory",
                    "*_MembersInjector",
                    "*.BuildConfig",
                    "Manifest*",
                    "*.ComposableSingletons*",
                )
            }
        }
    }
}

// Custom fat JAR task - simple and reliable
val packageFatJar by tasks.registering(Jar::class) {
    archiveBaseName.set("horb-studenten-app")
    archiveVersion.set("3.0.7")
    archiveClassifier.set("all")

    duplicatesStrategy = DuplicatesStrategy.EXCLUDE

    manifest {
        attributes["Main-Class"] = "de.fampopprol.dhbwhorb.MainKt"
    }

    // Get desktop compilation
    val desktopCompilation = kotlin.targets["desktop"].compilations["main"]

    // Include compiled classes and resources
    from(desktopCompilation.output.classesDirs)
    from(desktopCompilation.output.resourcesDir)

    // Include all runtime dependencies
    dependsOn(desktopCompilation.compileAllTaskName)
    from({
        desktopCompilation.runtimeDependencyFiles?.files?.map {
            if (it.isDirectory) it else zipTree(it)
        }
    })
}

// SBOM of the desktop app (DEB and MSI), attached to every release next to the package it
// describes and attested to it (see the release workflow). Only the configuration that
// ends up in the package is scanned, not tests or build tooling.
tasks.named<org.cyclonedx.gradle.CyclonedxDirectTask>("cyclonedxDirectBom") {
    includeConfigs = listOf("desktopRuntimeClasspath")
    projectType = org.cyclonedx.model.Component.Type.APPLICATION
    componentName = "horb-studenten-app-desktop"
    componentVersion = provider { compose.desktop.application.nativeDistributions.packageVersion!! }
    failOnUnresolvedDependencies = true
    jsonOutput = layout.buildDirectory.file("reports/sbom/desktop.cdx.json")
    xmlOutput.convention(null as RegularFile?)
}
