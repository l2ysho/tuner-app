# Single entry point for every check. Output is quiet: one line per step, details only on failure.
# Full logs: build/logs/<step>.log.

set shell := ["bash", "-euo", "pipefail", "-c"]
set dotenv-load

q := justfile_directory() / "tools/quiet"
dd := justfile_directory() / "build/xcode"
dsp_build := justfile_directory() / "build/dsp-asan"
project := "apple/Tuner.xcodeproj"
swift_paths := "apple/Tuner apple/AudioUnit apple/SnapshotTests apple/TunerKit/Package.swift apple/TunerKit/Sources/TunerCore apple/TunerKit/Sources/TunerUI apple/TunerKit/Sources/TunerAudio apple/TunerKit/Tests"
cpp_files := "git ls-files 'core/*.cpp' 'core/*.hpp' 'core/*.h' 'android/*.cpp' 'android/*.hpp'"
gradle := justfile_directory() / "android/gradlew --project-dir android --console=plain"
export JAVA_HOME := env("JAVA_HOME", `/usr/libexec/java_home -v 21 2>/dev/null || true`)
export ANDROID_HOME := env("ANDROID_HOME", "/opt/homebrew/share/android-commandlinetools")
clang_tidy := `brew --prefix llvm 2>/dev/null || echo /usr`  / "bin/clang-tidy"

# Core and iOS: lint, then every test layer, stopping at the first failure.
check: lint test-dsp test-core build-app test-app
    @echo "check passed"

# Core and Android. `just test-android-device` adds the tests that need an emulator or a phone.
check-android: test-dsp lint-android test-android build-android
    @echo "check passed"

# Format Swift and C++ in place.
fmt:
    @swift format format -i -r {{swift_paths}}
    @{{cpp_files}} | xargs clang-format -i

fmt-android:
    @{{gradle}} -q spotlessApply

lint: _configure-dsp
    @{{q}} swift-format swift format lint --strict -r {{swift_paths}}
    @{{q}} swiftlint swiftlint lint --strict --quiet
    @{{q}} clang-format bash -o pipefail -c "{{cpp_files}} | xargs clang-format --dry-run --Werror"
    @{{q}} clang-tidy {{clang_tidy}} -p {{dsp_build}} --quiet {{ if os() == "macos" { "--extra-arg=-isysroot$(xcrun --show-sdk-path)" } else { "" } }} core/src/*.cpp core/capi/*.cpp

# C++ core with ASan + UBSan: golden, C API, timing and no-allocation tests.
test-dsp: _configure-dsp
    @{{q}} test-dsp bash -o pipefail -c "cmake --build {{dsp_build}} && ctest --test-dir {{dsp_build}} -j8 --output-on-failure"

# Platform-independent Swift (TunerDSPC + TunerCore). Runs on macOS and Linux.
test-core:
    @{{q}} test-core env TUNERKIT_CORE_ONLY=1 swift test --package-path apple/TunerKit

# Regenerate the Xcode project from apple/project.yml.
gen:
    @xcodegen generate --quiet --spec apple/project.yml

build-app: gen
    @{{q}} build-app bash -o pipefail -c "xcodebuild build -project {{project}} -scheme Tuner -destination id=$(tools/simulator) -derivedDataPath {{dd}} CODE_SIGNING_ALLOWED=NO | xcbeautify --quiet --disable-colored-output"

# Snapshot tests on the simulator. Failure diffs: artifacts/snapshots/.
test-app: gen
    @rm -rf artifacts/snapshots
    @{{q}} test-app bash -o pipefail -c "TEST_RUNNER_SNAPSHOT_ARTIFACTS={{justfile_directory()}}/artifacts/snapshots xcodebuild test -project {{project}} -scheme Tuner -destination id=$(tools/simulator) -derivedDataPath {{dd}} CODE_SIGNING_ALLOWED=NO | xcbeautify --quiet --disable-colored-output" || { ls artifacts/snapshots/*/*.png 2>/dev/null | sed 's/^/diff: /' >&2; exit 1; }

# Re-record every snapshot. Look at each new PNG before committing it.
record-snapshots: gen
    @{{q}} record-snapshots bash -o pipefail -c "TEST_RUNNER_SNAPSHOT_TESTING_RECORD=all xcodebuild test -project {{project}} -scheme Tuner -destination id=$(tools/simulator) -derivedDataPath {{dd}} CODE_SIGNING_ALLOWED=NO | xcbeautify --quiet --disable-colored-output" || true
    @git status --short apple/SnapshotTests

# Launch the app in the simulator and save artifacts/screen.png.
# state: flat | sharp | intune | idle | sweep (synthetic tone) or live (microphone).
screenshot state="flat": build-app
    #!/usr/bin/env bash
    set -euo pipefail
    udid=$(tools/simulator)
    xcrun simctl boot "$udid" 2>/dev/null || true
    xcrun simctl bootstatus "$udid" -b >/dev/null
    xcrun simctl install "$udid" "{{dd}}/Build/Products/Debug-iphonesimulator/Tuner.app"
    args=(); [ "{{state}}" = live ] || args=(-demo "{{state}}")
    xcrun simctl launch --terminate-running-process "$udid" sk.riviatech.freetuner "${args[@]}" >/dev/null
    sleep 3
    mkdir -p artifacts
    xcrun simctl io "$udid" screenshot artifacts/screen.png >/dev/null 2>&1
    echo "artifacts/screen.png ({{state}})"

# Signed App Store build uploaded to TestFlight. Bump CURRENT_PROJECT_VERSION in project.yml first.
# Needs ASC_KEY_ID and ASC_ISSUER_ID (App Store Connect API key), e.g. in an untracked .env.
upload: gen
    @[ -n "${ASC_KEY_ID:-}" ] && [ -n "${ASC_ISSUER_ID:-}" ] || { echo "set ASC_KEY_ID and ASC_ISSUER_ID in .env"; exit 1; }
    @rm -rf build/release
    @{{q}} archive xcodebuild archive -project {{project}} -scheme Tuner -configuration Release -destination generic/platform=iOS -archivePath build/release/Tuner.xcarchive CODE_SIGNING_ALLOWED=NO
    @{{q}} upload xcodebuild -exportArchive -archivePath build/release/Tuner.xcarchive -exportPath build/release/upload -exportOptionsPlist apple/ExportOptions.plist -allowProvisioningUpdates -authenticationKeyID "$ASC_KEY_ID" -authenticationKeyIssuerID "$ASC_ISSUER_ID" -authenticationKeyPath "${ASC_KEY_PATH:-$HOME/.appstoreconnect/private_keys/AuthKey_$ASC_KEY_ID.p8}"

lint-android:
    @{{q}} clang-format bash -o pipefail -c "{{cpp_files}} | xargs clang-format --dry-run --Werror"
    @{{q}} lint-android {{gradle}} spotlessCheck lintDebug

build-android:
    @{{q}} build-android {{gradle}} assembleDebug
    @{{q}} release-android {{gradle}} :app:bundleRelease :app:assembleRelease

# Sign the release for Google Play (.aab) and for phones without it (.apk) -> build/release-android/.
# Asks for the key password; nothing stores it.
sign-android keystore alias="upload": build-android
    #!/usr/bin/env bash
    set -euo pipefail
    out=build/release-android
    apk=android/app/build/outputs/apk/release/app-release-unsigned.apk
    aab=android/app/build/outputs/bundle/release/app-release.aab
    rm -rf "$out" && mkdir -p "$out"
    tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
    jarsigner -keystore "{{keystore}}" -signedjar "$out/freetuner.aab" "$aab" "{{alias}}"
    "$tools/apksigner" sign --ks "{{keystore}}" --ks-key-alias "{{alias}}" --out "$out/freetuner.apk" "$apk"
    "$tools/apksigner" verify "$out/freetuner.apk"
    ls -lh "$out"

# JVM tests of every Android module, snapshots included.
# A snapshot that differs leaves *_compare.png in artifacts/android-snapshots.
test-android:
    #!/usr/bin/env bash
    set -euo pipefail
    rm -rf artifacts/android-snapshots android/ui/build/outputs/roborazzi
    {{q}} test-android {{gradle}} :core:test :ui:verifyRoborazziDebug && exit
    mkdir -p artifacts/android-snapshots
    find android/ui/build/outputs/roborazzi -name '*_compare.png' -exec cp {} artifacts/android-snapshots/ \; 2>/dev/null || true
    exit 1

# Re-record every Android snapshot. Look at each new PNG before committing it.
record-android-snapshots:
    @rm -rf android/ui/src/test/snapshots
    @{{q}} record-android-snapshots {{gradle}} :ui:recordRoborazziDebug
    @git status --short android/ui/src/test/snapshots

# Launch the app on a running emulator or phone and save artifacts/android.png.
# state: flat | sharp | intune | idle | sweep (synthetic tone) or live (microphone).
screenshot-android state="flat": build-android
    #!/usr/bin/env bash
    set -euo pipefail
    adb="$ANDROID_HOME/platform-tools/adb"
    "$adb" install -r android/app/build/outputs/apk/debug/app-debug.apk >/dev/null
    "$adb" shell am force-stop sk.riviatech.tuner
    "$adb" shell am start -W -n sk.riviatech.tuner/.MainActivity --es state "{{state}}" >/dev/null
    sleep 2
    mkdir -p artifacts
    "$adb" exec-out screencap -p > artifacts/android.png
    echo "artifacts/android.png ({{state}})"

# JNI, engine and microphone tests on a running emulator or phone.
test-android-device:
    @{{q}} test-device {{gradle}} connectedDebugAndroidTest

_configure-dsp:
    @[ -f {{dsp_build}}/build.ninja ] || {{q}} configure-dsp cmake -S core -B {{dsp_build}} -G Ninja -DCMAKE_BUILD_TYPE=Debug -DTUNER_SANITIZE=ON -DTUNER_BUILD_TOOLS=OFF
