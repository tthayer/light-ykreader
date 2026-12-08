// The Light SDK is consumed as source via the `light-sdk/` git submodule
// (pinned to a specific upstream commit). Neither :sdk:client nor the
// `com.thelightphone.light-sdk` Gradle plugin are published as artifacts, so
// we graft the submodule's projects into this build as real projects and
// pull in its Gradle plugin via an included build. To bump the SDK:
//   git -C light-sdk fetch origin && git -C light-sdk checkout <ref>
//   git add light-sdk && git commit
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
        // The SDK pulls the Light keyboard and tool-manager libraries from JitPack.
        maven {
            name = "JitPack"
            url = uri("https://jitpack.io")
        }
    }
    // Reuse the SDK's own version catalog so this shell never drifts from
    // whatever the pinned submodule expects.
    versionCatalogs {
        create("libs") {
            from(files("light-sdk/gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "yubikey-app"

// The `light.sdk` Gradle plugin lives in the submodule and is contributed as
// an included build (matches the SDK monorepo's own `includeBuild("plugin")`).
includeBuild("light-sdk/plugin")

// SDK library projects, sourced from the submodule. :sdk:client transitively
// needs :sdk:ui, :sdk:shared and :lint-rules; :sdk:server / :sdk:emulator are
// LightOS-side and intentionally omitted.
include(":lint-rules")
project(":lint-rules").projectDir = file("light-sdk/lint-rules")
// :sdk is just a container project (no build logic); point it at the
// submodule so Gradle doesn't look for a ./sdk dir at this repo's root.
include(":sdk")
project(":sdk").projectDir = file("light-sdk/sdk")
include(":sdk:shared")
project(":sdk:shared").projectDir = file("light-sdk/sdk/shared")
include(":sdk:ui")
project(":sdk:ui").projectDir = file("light-sdk/sdk/ui")
include(":sdk:client")
project(":sdk:client").projectDir = file("light-sdk/sdk/client")

// The tool itself — this is the only dev-owned module, and the only thing
// Light's build/review pipeline extracts (tool/build.gradle.kts,
// tool/lighttool.toml, tool/src/main/**).
include(":tool")
