// Bouncy Castle 1.81 (pulled in by Robolectric's test classpath) and 1.79 (AGP) carry known
// vulnerabilities. Nothing here declares Bouncy Castle itself, so pin every module that resolves it.
buildscript {
    configurations.classpath {
        resolutionStrategy.eachDependency {
            if (requested.group == "org.bouncycastle") useVersion("1.86")
        }
    }
}

plugins {
    // this is necessary to avoid the plugins to be loaded multiple times
    // in each subproject's classloader
    alias(libs.plugins.androidApplication) apply false
    alias(libs.plugins.androidKotlinMultiplatformLibrary) apply false
    alias(libs.plugins.composeHotReload) apply false
    alias(libs.plugins.composeMultiplatform) apply false
    alias(libs.plugins.composeCompiler) apply false
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kover) apply false
    alias(libs.plugins.cyclonedx) apply false
    alias(libs.plugins.sonarqube)
}

// Replaces sonar-project.properties: the Gradle plugin reads source sets and compiled-class
// locations straight from the Gradle model instead of hand-maintained paths that silently drift
// out of sync with the real Kotlin/AGP output layout (see CI history around 2026-08-29).
sonar {
    properties {
        property("sonar.projectKey", "Joinsider_dhbw")
        property("sonar.organization", "joinsider")
        property("sonar.projectName", "DHBW Horb Student App")

        // No manual sonar.sources/sonar.tests here: the Gradle plugin auto-detects each module's
        // main/test source sets from the real Kotlin Multiplatform + Android model. Listing them
        // by hand collided with that auto-detection (same file registered as both main and test —
        // "can't be indexed twice", see SCANGRADLE-429 and the wider class of Sonar/KMP duplicate-
        // registration bugs hit while wiring this up on 2026-08-29/30) and defeats the whole point
        // of moving off sonar-project.properties in the first place.

        property("sonar.sourceEncoding", "UTF-8")

        property(
            "sonar.exclusions", listOf(
                "**/build/**",
                "**/*.generated/**",
                "**/generated/**",
                "composeApp/build/generated/**",
                "**/resources/**",
                "**/*_Impl.kt",
                "**/*_Impl.java",
                "**/BuildConfig.kt",
                "**/*.pb.kt"
            ).joinToString(",")
        )

        property(
            "sonar.coverage.exclusions", listOf(
                "**/test/**",
                "**/*Test*.kt",
                "**/*Test*.java",
                "**/build/**",
                "**/generated/**",
                // composeApp excludes "**/ui/**/*Test.class" from its Android host test run
                // ("these tests work on iOS and JVM but require instrumented tests on Android") — so a Compose composable whose only platform
                // branch is Android-specific, like the Activity Result / permission flow here, has
                // no test task that can ever reach it: not desktopTest (wrong target), not
                // testAndroidHostTest (Compose UI tests excluded there by policy), and instrumented
                // tests aren't part of the CI gate. Not a gap to close with more tests — it would
                // mean reversing that policy.
                "composeApp/src/androidMain/kotlin/de/fampopprol/dhbwhorb/ui/settings/NotificationPermission.android.kt",
                // Same Android-only Compose UI test exclusion policy applies to the Android NFC
                // scanner and Android chips wrapper (no instrumented UI tests in the CI gate;
                // shared protocol/rendering logic is measured in :domain, :presentation, and commonMain).
                "composeApp/src/androidMain/kotlin/de/fampopprol/dhbwhorb/ui/mensa/MensaCardScanner.android.kt",
                "composeApp/src/androidMain/kotlin/de/fampopprol/dhbwhorb/ui/mensa/MensaDayChipsContainer.android.kt",
                // The Android app's framework entry points: the Activity, the Application, the Koin
                // module that needs an Android Context, and the Glance widget (its receiver, layouts,
                // theme and WorkManager sync). Each runs only inside an Android runtime — Glance
                // composition, WorkManager, an Activity — so the only tests that reach them are the
                // instrumented ones in androidApp/src/androidTest, which are not part of the CI gate.
                // The widget's state and codec (widget/state) are plain logic and stay measured by
                // WidgetStateCodecTest. This code moved here from composeApp with the AGP 9 split,
                // which made Sonar count it as new; it had no coverage before either.
                "androidApp/src/main/kotlin/de/fampopprol/dhbwhorb/MainActivity.kt",
                "androidApp/src/main/kotlin/de/fampopprol/dhbwhorb/DualisApplication.kt",
                "androidApp/src/main/kotlin/de/fampopprol/dhbwhorb/di/**",
                "androidApp/src/main/kotlin/de/fampopprol/dhbwhorb/widget/TimetableGlanceWidget.kt",
                "androidApp/src/main/kotlin/de/fampopprol/dhbwhorb/widget/layouts/**",
                "androidApp/src/main/kotlin/de/fampopprol/dhbwhorb/widget/theme/**",
                "androidApp/src/main/kotlin/de/fampopprol/dhbwhorb/widget/sync/**",
                // Apple (Kotlin/Native) source sets. The kmpCoverage Kover variant only
                // includes "android" and "desktop" (see composeApp/build.gradle.kts), so no
                // coverage run instruments iosMain, macosMain or appleMain, regardless of tests:
                // every line there would be permanently 0% by construction, not by neglect.
                // The Kotlin/Native code is exercised by the Xcode build (iosApp/, macOS), not
                // by Kover. Excluding the source sets outright keeps the metric meaningful.
                "**/src/iosMain/**",
                "**/src/macosMain/**",
                "**/src/appleMain/**",
                // The SwiftUI app (iosApp/, Swift). Nothing in the JVM coverage run compiles or
                // executes it, and no Swift coverage report is imported, so each of its lines would
                // count as uncovered new code by construction. Its logic that matters lives in the
                // shared Kotlin modules, which are measured above.
                "iosApp/**",
                // CI tooling (.github/scripts/, run by the workflows, not shipped in any app). No
                // Python coverage report is imported, so its lines would be 0% by construction.
                ".github/**",
                // The fakes every module's tests build on. Deliberately without a Kover variant
                // (see core/testing/build.gradle.kts), so the same reasoning applies: every line in
                // it is 0% by construction, and a new line in a fake counted against the change.
                "core/testing/**"
            ).joinToString(",")
        )

        // LectureNotificationTexts.kt is a parallel DE/EN translation table: the two objects mirror
        // each other's shape by necessity (one entry per LectureChange case), but the strings
        // themselves differ — including grammatical case in German that English has no equivalent
        // for — so templating them into one shared implementation would make the translations more
        // fragile, not less duplicated in any way that matters. This is content, not copy-pasted
        // logic, so it's excluded from duplication detection rather than "fixed".
        property(
            "sonar.cpd.exclusions", listOf(
                "**/services/src/commonMain/kotlin/de/fampopprol/dhbwhorb/services/notifications/LectureNotificationTexts.kt"
            ).joinToString(",")
        )
    }
}

// sonar.coverage.jacoco.xmlReportPaths must be set per module, relative to that module's own
// directory — Sonar resolves it that way, not relative to the root. Setting one root-relative
// list (as before) made Sonar look for e.g. "domain/build/..." *inside* domain/, i.e.
// "domain/domain/build/...", which never exists: every module silently got 0% coverage.
// Every module defines its own kmpCoverage Kover variant (see each module's build.gradle.kts);
// composeApp renames its XML output to report.xml, the rest use Kover's default name for a named
// variant, reportKmpCoverage.xml.
subprojects {
    sonar {
        properties {
            property("sonar.coverage.jacoco.xmlReportPaths", "build/reports/kover/reportKmpCoverage.xml")
        }
    }
}

project(":composeApp") {
    sonar {
        properties {
            property("sonar.coverage.jacoco.xmlReportPaths", "build/reports/kover/report.xml")
        }
    }
}

allprojects {
    configurations.configureEach {
        resolutionStrategy.eachDependency {
            if (requested.group == "org.bouncycastle") useVersion("1.86")
        }
    }
}
