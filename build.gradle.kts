import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    jacoco
}

val appVersion = "1.2.4"

group = "net.alexandroid.adbugger"
version = appVersion

repositories {
    mavenCentral()
    google()
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.components:components-resources:${property("compose.version")}")
    implementation(libs.material.icons.core)
    implementation(libs.jnativehook)
    implementation(libs.kotlinx.serialization.json)

    // Koin
    implementation(libs.stately.concurrent.collections)
    implementation(libs.koin.core)
    implementation(libs.koin.compose)

    testImplementation(kotlin("test"))
    testImplementation("io.mockk:mockk:1.14.13")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")

    // Icons Packs
    listOf(
        "simple-icons",
        "feather",
        "tabler-icons",
        "eva-icons",
        "font-awesome",
        "octicons",
        "linea",
        "line-awesome",
        "erikflowers-weather-icons",
        "css-gg"
    ).forEach {
        implementation("br.com.devsrsouza.compose.icons:$it:${libs.versions.composeIcons.get()}")
    }
}

tasks.test {
    useJUnitPlatform { excludeTags("ios-e2e", "ios-e2e-device") }
    // Keeps tests away from the real user preferences
    systemProperty("java.util.prefs.PreferencesFactory", "testsupport.InMemoryPreferencesFactory")
    filter { excludeTestsMatching("docs.*") }
    finalizedBy(tasks.jacocoTestReport)
}

// Simulator end-to-end tests: ./gradlew iosE2eSetup iosE2eTest, then ./gradlew iosE2eTeardown (macOS with Xcode only)
tasks.register<Exec>("iosE2eSetup") {
    group = "verification"
    description = "Creates and boots the \"ADBugger E2E\" simulator and builds the fixture app"
    commandLine("bash", "-c", "testing/ios-fixture/sim-setup.sh && testing/ios-fixture/build.sh")
}

tasks.register<Exec>("iosE2eTeardown") {
    group = "verification"
    description = "Deletes the \"ADBugger E2E\" simulator"
    commandLine("testing/ios-fixture/sim-teardown.sh")
}

tasks.register<Test>("iosE2eTest") {
    group = "verification"
    description = "Runs the ios-e2e tests against the real Simulator, simctl and AXe. Skips when the tools are missing"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("ios-e2e") }
    systemProperty("java.util.prefs.PreferencesFactory", "testsupport.InMemoryPreferencesFactory")
    systemProperty("ios.e2e.out", layout.buildDirectory.dir("ios-e2e").get().asFile.path)
    // Rows run in order and share one simulator
    maxParallelForks = 1
    outputs.upToDateWhen { false }
    testLogging { showStandardStreams = true; events("passed", "skipped", "failed") }
}

// Real device end-to-end tests: IOS_E2E_DEVICE_UDID=<udid> IOS_E2E_FIXTURE_BUNDLE=<bundle> ./gradlew iosE2eDeviceTest
// Setup: testing/ios-fixture/device-setup.sh <udid> <team-id> (device unlocked, trusted, tunneld running on iOS 17+)
tasks.register<Test>("iosE2eDeviceTest") {
    group = "verification"
    description = "Runs the ios-e2e-device tests against a real connected iPhone. Skips without IOS_E2E_DEVICE_UDID"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("ios-e2e-device") }
    systemProperty("java.util.prefs.PreferencesFactory", "testsupport.InMemoryPreferencesFactory")
    systemProperty("ios.e2e.out", layout.buildDirectory.dir("ios-e2e").get().asFile.path)
    maxParallelForks = 1
    outputs.upToDateWhen { false }
    testLogging { showStandardStreams = true; events("passed", "skipped", "failed") }
}

// Renders the documentation website screenshots: ./gradlew docsScreenshots
tasks.register<Test>("docsScreenshots") {
    group = "documentation"
    description = "Renders every page in dark and light themes into website/public/screenshots"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform()
    systemProperty("java.util.prefs.PreferencesFactory", "testsupport.InMemoryPreferencesFactory")
    systemProperty("docs.screenshots.out", layout.projectDirectory.dir("website/public/screenshots").asFile.path)
    filter { includeTestsMatching("docs.*") }
    outputs.upToDateWhen { false }
    testLogging { showStandardStreams = true }
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports.xml.required.set(true)
}

compose.desktop {
    application {
        mainClass = "MainKt"

        buildTypes.release.proguard {
            obfuscate.set(false)
            optimize.set(false)
            configurationFiles.from(project.file("rules.pro"))
            // joinOutputJars.set(true)
        }

        nativeDistributions {
            outputBaseDir.set(getLayout().buildDirectory.dir("output"))
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            // Required by java.util.prefs and process handling in the packaged runtime
            modules("java.prefs", "java.logging", "java.net.http")
            packageName = "ADBugger"
            packageVersion = appVersion
            description = "ADBugger is a tool for Android Developers to debug their apps on real devices and emulators."
            copyright = "© 2026 Alexey Korolev. All rights reserved."
            vendor = "Alexey Korolev"
            // licenseFile.set(project.file("LICENSE.txt"))

            val iconsRoot = project.file("src/main/resources")

            macOS {
                bundleID = "net.alexandroid.adbugger"
                // a version for all macOS distributables
                packageVersion = appVersion
                // a version only for the dmg package
                dmgPackageVersion = appVersion
                // a version only for the pkg package
                pkgPackageVersion = appVersion

                // a build version for all macOS distributables
                packageBuildVersion = appVersion
                // a build version only for the dmg package
                dmgPackageBuildVersion = appVersion
                // a build version only for the pkg package
                pkgPackageBuildVersion = appVersion

                //Icon
                iconFile.set(iconsRoot.resolve("macos.icns"))

                appCategory = "public.app-category.developer-tools"
                minimumSystemVersion = "12.0"
                entitlementsFile.set(project.file("src/main/resources/entitlements.plist"))
                runtimeEntitlementsFile.set(project.file("src/main/resources/entitlements.plist"))

                // Signing and notarization are enabled only when credentials are provided, for example:
                // MACOS_SIGN_IDENTITY="Developer ID Application: Name (TEAMID)"
                // MACOS_NOTARIZATION_APPLE_ID, MACOS_NOTARIZATION_PASSWORD (app-specific), MACOS_NOTARIZATION_TEAM_ID
                val signIdentity = System.getenv("MACOS_SIGN_IDENTITY")
                if (!signIdentity.isNullOrBlank()) {
                    signing {
                        sign.set(true)
                        identity.set(signIdentity)
                    }
                    notarization {
                        appleID.set(System.getenv("MACOS_NOTARIZATION_APPLE_ID"))
                        password.set(System.getenv("MACOS_NOTARIZATION_PASSWORD"))
                        teamID.set(System.getenv("MACOS_NOTARIZATION_TEAM_ID"))
                    }
                }

                // Extra keys for Info.plist
                // infoPlist {
                //    extraKeysRawXml = macExtraPlistKeysExample
                //}
            }
            windows {
                // a version for all Windows distributables
                packageVersion = appVersion
                // a version only for the msi package
                msiPackageVersion = appVersion
                // a version only for the exe package
                exePackageVersion = appVersion

                menuGroup = "Developer Tools"

                upgradeUuid = "8bd82a41-a268-418f-ad36-6e3a16a85f74"

                // Icon
                iconFile.set(iconsRoot.resolve("adbugger.ico"))
            }
            linux {
                // a version only for the deb package
                debPackageVersion = appVersion
                packageName = "adbugger"
                menuGroup = "Development"
                appCategory = "Development"
                iconFile.set(iconsRoot.resolve("icon.png"))
            }
        }
    }
}

val macExtraPlistKeysExample: String
    get() = """
      <key>CFBundleURLTypes</key>
      <array>
        <dict>
          <key>CFBundleURLName</key>
          <string>Example deep link</string>
          <key>CFBundleURLSchemes</key>
          <array>
            <string>compose</string>
          </array>
        </dict>
      </array>
    """
