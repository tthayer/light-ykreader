# yubikey-app

A standalone [Light Phone III](https://www.thelightphone.com/) tool that reads
TOTP codes from a hardware security key's OATH applet over NFC. It is a thin,
self-contained repo built against the upstream **Light SDK**, and it is laid
out to drop straight into Light's tool build / review pipeline.

> **USB:** the upstream SDK exposes NFC ISO-DEP APDUs but not USB CCID yet
> ([lightphone/light-sdk#349](https://github.com/lightphone/light-sdk/issues/349)).
> This tool is NFC-only until that lands. The previous fork-based version also
> supported USB through a custom SDK class.

## Tool Library compliance

This repo is set up for submission to the Light community Tool Library:

- **Open source:** MIT licensed, see [`LICENSE`](LICENSE).
- **Public and reproducible:** all source is public; the SDK is pinned by the
  `light-sdk/` submodule at upstream `lightphone/light-sdk`.
- **Latest SDK:** built against SDK `0.4.2` / upstream `main`.
- **Build-server files:** keeps the required root `gradle.properties` and
  `tool/lighttool.toml`, `tool/build.gradle.kts`, and `tool/src/main/**`.
  There is no hand-written `AndroidManifest.xml`, `applicationId`, `namespace`,
  `versionCode`, or `versionName` in the tool build.
- **Tool identity:** globally unique id `com.tthayer.yubikey`; `versionCode`
  and semver `versionName` are maintained by the release workflow.
- **Permissions:** only `android.permission.NFC`; no other allowlisted or
  custom permissions are requested.
- **No ads, analytics, or tracking.**

## Privacy

The tool makes no network requests, has no analytics or tracking, and stores no
codes or credentials. It only talks to the security key over NFC; the key keeps
its OATH secrets and computes each code locally. TOTP codes are displayed in
memory and disappear when the screen closes.

<p align="center">
  <img src="docs/demo.gif" alt="YubiKey tool on a Light Phone III: hold the key to the phone and see live TOTP codes counting down" width="300">
</p>

<sub>Animated mockup of the NFC flow — hold your key to the phone and watch the
codes count down. Regenerate with <a href="docs/make_demo.py"><code>docs/make_demo.py</code></a>.</sub>

## Layout

```
yubikey-app/
├── light-sdk/            # git submodule → upstream Light SDK (pinned commit)
├── tool/                 # the ONLY dev-owned module
│   ├── lighttool.toml    # tool id, label, version, declared permissions
│   ├── build.gradle.kts  # dependencies (project(":sdk:client") + light.sdk plugin)
│   └── src/main/kotlin/com/tthayer/yubikey/
│       ├── YubiKey*.kt   # screen + view model
│       └── oath/         # YKOATH APDU codec/session (tool-local)
├── settings.gradle.kts   # grafts the submodule's SDK projects into this build
├── build.gradle.kts      # thin root: plugin classpath + ext build knobs
├── gradle.properties
└── gradlew, gradle/       # wrapper (matches the pinned SDK)
```

### Why a submodule?

Neither `:sdk:client` (the tool-facing SDK library) nor the
`com.thelightphone.light-sdk` Gradle plugin are published as artifacts — only
the keyboard and tool-manager libraries go to JitPack. So the SDK must be
consumed **as source**. This repo pins upstream
[`lightphone/light-sdk`](https://github.com/lightphone/light-sdk) as the
`light-sdk/` submodule and, in `settings.gradle.kts`, includes its
`:sdk:client` / `:sdk:ui` / `:sdk:shared` / `:lint-rules` projects as real
projects and its `plugin` as an included build. It also reuses the submodule's
own version catalog (`light-sdk/gradle/libs.versions.toml`) so this shell never
drifts from what the pinned SDK expects.

The YKOATH protocol code lives in `tool/`, not the SDK. Upstream keeps the SDK
generic: it provides the NFC ISO-DEP transport (`LightNfcReader.withIsoDep`) and
each tool owns its smart-card application logic.

## Building locally

Requires JDK 17 and an Android SDK. Point Gradle at the SDK in
`local.properties`:

```properties
sdk.dir=/path/to/android-sdk
```

No GitHub token is needed; the SDK's keyboard and tool-manager dependencies
resolve from JitPack. Then:

```bash
./gradlew :tool:assembleDebug
# → tool/build/outputs/apk/debug/tool-debug.apk
```

The APK is signed with the shared Light dev keystore (from the submodule) for
local sideloading. Light's build service re-signs with its own key.

Unit tests cover the YKOATH codec and session against an in-memory card:

```bash
./gradlew :tool:testDebugUnitTest
```

## Bumping the SDK

```bash
git -C light-sdk fetch origin
git -C light-sdk checkout <commit-or-tag>
git add light-sdk && git commit -m "bump light-sdk to <ref>"
```

> Keep `build.gradle.kts` (`compileSdk` / `minSdk` / `targetSdk` / `jvmTarget`)
> and `gradle.properties` (`sdkVersion`) in sync with the pinned SDK's root
> build scripts and `gradle.properties`.

## Releases (CI)

`.github/workflows/release.yml` cuts a GitHub Release on every merge to `main`:

1. Derives the next version from conventional-commit messages since the last
   tag — `feat:` → minor, `fix:` → patch, `feat!:` / `BREAKING CHANGE` → major
   — seeded at **v0.1.0** for the first release.
2. Syncs `tool/lighttool.toml` (`versionName` = the tag, `versionCode` = release
   count) and commits it back to `main` with `[skip ci]`.
3. Builds a signed release APK (`:tool:assembleRelease`, dev keystore) and
   attaches it to a GitHub Release tagged `vX.Y.Z` with auto-generated notes.

The APK is signed with the shared Light **dev** key — fine for sideloading, but
distinct from a Light-service-signed build.

## Light's build & review pipeline

Light's containerized builder clones this repo and extracts **only**
`tool/build.gradle.kts`, `tool/lighttool.toml`, and `tool/src/main/**`, then
compiles them against its own pinned, sandboxed copy of the SDK (the submodule
and gradle shell here are ignored by the builder — they exist for local
builds). It generates `AndroidManifest.xml` from `lighttool.toml`, so this repo
intentionally contains no hand-written manifest and never sets `applicationId`,
`versionCode`, `versionName`, or `namespace`.
