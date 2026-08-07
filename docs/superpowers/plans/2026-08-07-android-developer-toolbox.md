# Android Developer Toolbox Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build "Android Developer" — an on-device Android app that gives Android developers a single toolbox for device/app info, network+QR tools, encoding/conversion utilities, and USB/wireless debugging toggles.

**Architecture:** Single-module Jetpack Compose (Material 3) app with feature-package boundaries (`feature/encoding`, `feature/deviceinfo`, `feature/network`, `feature/devoptions`, `core/ui`, `core/di`). Navigation 3 (`NavDisplay` + a `List<NavKey>` backstack, no string routes) for screen routing, Koin for DI. Screens touching system APIs use a `Provider`/`Repository` interface + ViewModel(StateFlow) so business logic is unit-testable with MockK; pure conversion logic has zero Android dependency and is tested directly on the JVM.

**Tech Stack:** Kotlin 2.0.21 (K2), Jetpack Compose (BOM 2024.09.00) + Material 3, Navigation 3 (`androidx.navigation3-runtime`/`-ui` + `lifecycle-viewmodel-navigation3`) with kotlinx-serialization-backed `NavKey`s, Koin 3.5.6, kotlinx-serialization-json 1.7.1, ZXing core 3.5.3 (QR generation), CameraX 1.3.4 + ML Kit Barcode Scanning 17.3.0 (QR scan), JUnit 5 (via `de.mannodermaus.android-junit5` plugin) + MockK 1.13.12 + kotlinx-coroutines-test 1.8.1.

> **Navigation 3 caveat:** `androidx.navigation3` is a young, fast-moving library. The artifact version pinned below (`1.0.0-alpha08`) is this plan author's best knowledge as of the plan's writing date and may already be superseded — when Task 1 is executed, check the current `androidx.navigation3:navigation3-runtime` / `navigation3-ui` / `androidx.lifecycle:lifecycle-viewmodel-navigation3` versions (and that the package paths below still match) before pinning.

## Global Constraints

- Package / applicationId: `com.touktw.devtool`
- App display name: `Android Developer`
- `minSdk 26`, `targetSdk 35`, `compileSdk 35`
- Single Gradle module (`app`), feature-package structure — no multi-module split
- UI: Jetpack Compose, Material 3 only (per user's global Android standard)
- DI: Koin (per user's global Android standard)
- Testing: JUnit 5 + MockK for all unit-testable logic (per user's global Android standard)
- `WRITE_SECURE_SETTINGS` **must be declared in the manifest** (`<uses-permission>`) — this does not grant it automatically (it's a signature-level permission, no install-time or runtime dialog), but `adb shell pm grant` fails with "package has not requested permission" if the app hasn't requested it. It can only actually be *granted* via `adb shell pm grant`, and the app must degrade gracefully (not crash) when it's absent. (Corrected after real-device testing — the original version of this constraint said the opposite, "never declared in the manifest," which was wrong and caused the USB/wireless debugging toggles to not work at all until fixed.)
- HTTP request tester, SharedPreferences editor, Gradle dependency search, and theming are explicitly out of scope for this plan (see spec's "스코프 밖" section)

---

## File Structure

```
AndroidDeveloper/
  settings.gradle.kts
  build.gradle.kts
  app/
    build.gradle.kts
    src/main/
      AndroidManifest.xml
      res/values/strings.xml
      java/com/touktw/devtool/
        DevToolApp.kt
        MainActivity.kt
        core/ui/Theme.kt
        core/ui/Navigation.kt
        core/di/AppModule.kt
        feature/home/HomeScreen.kt
        feature/encoding/EncodingTools.kt
        feature/encoding/EncodingListScreen.kt
        feature/encoding/EncodingDetailScreen.kt
        feature/deviceinfo/DeviceInfoModels.kt
        feature/deviceinfo/DeviceInfoProvider.kt
        feature/deviceinfo/DeviceInfoViewModel.kt
        feature/deviceinfo/DeviceInfoScreen.kt
        feature/deviceinfo/InstalledAppsModels.kt
        feature/deviceinfo/InstalledAppsProvider.kt
        feature/deviceinfo/InstalledAppsViewModel.kt
        feature/deviceinfo/InstalledAppsScreen.kt
        feature/deviceinfo/AppDetailScreen.kt
        feature/network/NetworkStatusModels.kt
        feature/network/NetworkStatusProvider.kt
        feature/network/NetworkStatusViewModel.kt
        feature/network/NetworkStatusScreen.kt
        feature/network/QrCodeGenerator.kt
        feature/network/QrGenerateScreen.kt
        feature/network/QrScanScreen.kt
        feature/devoptions/SecureSettingsPermission.kt
        feature/devoptions/AdbSettingsRepository.kt
        feature/devoptions/UsbDebuggingViewModel.kt
        feature/devoptions/UsbDebuggingScreen.kt
        feature/devoptions/WirelessDebuggingViewModel.kt
        feature/devoptions/WirelessDebuggingScreen.kt
        feature/devoptions/DevOptionsScreen.kt
    src/test/java/com/touktw/devtool/
      feature/encoding/EncodingToolsTest.kt
      feature/deviceinfo/DeviceInfoViewModelTest.kt
      feature/deviceinfo/InstalledAppsProviderTest.kt
      feature/network/NetworkStatusProviderTest.kt
      feature/devoptions/AdbSettingsRepositoryTest.kt
      feature/devoptions/UsbDebuggingViewModelTest.kt
      feature/devoptions/WirelessDebuggingViewModelTest.kt
```

---

### Task 1: Project scaffolding

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `app/build.gradle.kts`
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/res/values/strings.xml`
- Create: `app/src/main/java/com/touktw/devtool/DevToolApp.kt`
- Create: `app/src/main/java/com/touktw/devtool/MainActivity.kt`
- Create: `app/src/main/java/com/touktw/devtool/core/ui/Theme.kt`
- Create: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`
- Create: `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt`

**Interfaces:**
- Produces: `HomeKey : NavKey` and `DevToolNavDisplay()` composable (in `Navigation.kt`) — every later task adds its own `NavKey` type(s) and `entry<...>` block here
- Produces: `appModule: org.koin.core.module.Module` (in `AppModule.kt`) — every later task adds Koin bindings here
- Produces: `DevToolTheme(content: @Composable () -> Unit)` — wraps every screen

- [ ] **Step 1: Generate the Gradle wrapper**

Gradle must be available locally first (`brew install gradle` if `gradle -v` fails). From `/Users/tae/repo/AndroidDeveloper`:

```bash
gradle wrapper --gradle-version 8.9 --distribution-type bin
```

Expected: `gradlew`, `gradlew.bat`, and `gradle/wrapper/` are created.

- [ ] **Step 2: Write `settings.gradle.kts`**

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "AndroidDeveloper"
include(":app")
```

- [ ] **Step 3: Write root `build.gradle.kts`**

```kotlin
plugins {
    id("com.android.application") version "8.6.0" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.0.21" apply false
    id("de.mannodermaus.android-junit5") version "1.10.0.0" apply false
}
```

- [ ] **Step 4: Write `app/build.gradle.kts`**

```kotlin
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("de.mannodermaus.android-junit5")
}

android {
    namespace = "com.touktw.devtool"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.touktw.devtool"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.navigation3:navigation3-runtime:1.0.0-alpha08")
    implementation("androidx.navigation3:navigation3-ui:1.0.0-alpha08")
    implementation("androidx.lifecycle:lifecycle-viewmodel-navigation3:1.0.0-alpha08")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    implementation("io.insert-koin:koin-android:3.5.6")
    implementation("io.insert-koin:koin-androidx-compose:3.5.6")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.1")

    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.3")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:5.10.3")
    testImplementation("io.mockk:mockk:1.13.12")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
```

`isReturnDefaultValues = true` lets any accidental Android-stub call in a unit test return a default instead of throwing, but every task below is written to avoid depending on that — real behavior is always obtained through Kotlin-only or mocked code.

- [ ] **Step 5: Write the manifest**

`app/src/main/AndroidManifest.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <uses-permission android:name="android.permission.CAMERA" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
    <uses-permission
        android:name="android.permission.QUERY_ALL_PACKAGES"
        tools:ignore="QueryAllPackagesPermission" />

    <application
        android:name=".DevToolApp"
        android:allowBackup="true"
        android:icon="@mipmap/ic_launcher"
        android:label="@string/app_name"
        android:theme="@android:style/Theme.Material.Light.NoActionBar">

        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
```

- [ ] **Step 6: Write `app/src/main/res/values/strings.xml`**

```xml
<resources>
    <string name="app_name">Android Developer</string>
</resources>
```

- [ ] **Step 7: Write `DevToolApp.kt`**

```kotlin
package com.touktw.devtool

import android.app.Application
import com.touktw.devtool.core.di.appModule
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class DevToolApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@DevToolApp)
            modules(appModule)
        }
    }
}
```

- [ ] **Step 8: Write `core/di/AppModule.kt`**

```kotlin
package com.touktw.devtool.core.di

import org.koin.dsl.module

val appModule = module {
    // Each feature task appends its own bindings here.
}
```

- [ ] **Step 9: Write `core/ui/Theme.kt`**

```kotlin
package com.touktw.devtool.core.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

@Composable
fun DevToolTheme(content: @Composable () -> Unit) {
    val colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = colorScheme, content = content)
}
```

- [ ] **Step 10: Write `feature/home/HomeScreen.kt`**

```kotlin
package com.touktw.devtool.feature.home

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun HomeScreen() {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Android Developer") }) }
    ) { padding ->
        Text("Loading tools...", modifier = Modifier.padding(padding))
    }
}
```

- [ ] **Step 11: Write `core/ui/Navigation.kt`**

```kotlin
package com.touktw.devtool.core.ui

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entry
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSavedStateNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.navigation3.ui.rememberSceneSetupNavEntryDecorator
import com.touktw.devtool.feature.home.HomeScreen
import kotlinx.serialization.Serializable

@Serializable
data object HomeKey : NavKey

@Composable
fun DevToolNavDisplay() {
    val backStack = rememberNavBackStack(HomeKey)

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryDecorators = listOf(
            rememberSceneSetupNavEntryDecorator(),
            rememberSavedStateNavEntryDecorator(),
            rememberViewModelStoreNavEntryDecorator(),
        ),
        entryProvider = entryProvider {
            entry<HomeKey> { HomeScreen() }
            // Each feature task appends its own NavKey declaration(s) above,
            // and its own entry<...> { ... } line inside this block.
        }
    )
}
```

- [ ] **Step 12: Write `MainActivity.kt`**

```kotlin
package com.touktw.devtool

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.touktw.devtool.core.ui.DevToolNavDisplay
import com.touktw.devtool.core.ui.DevToolTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DevToolTheme {
                DevToolNavDisplay()
            }
        }
    }
}
```

- [ ] **Step 13: Build and install**

```bash
./gradlew assembleDebug
```

Expected: `BUILD SUCCESSFUL`. Install on a device/emulator with `./gradlew installDebug` and confirm the app launches showing the "Android Developer" top bar and "Loading tools..." text.

- [ ] **Step 14: Commit**

```bash
git add settings.gradle.kts build.gradle.kts gradlew gradlew.bat gradle app
git commit -m "Scaffold Android Developer app (Compose + Koin + JUnit5/MockK)"
```

---

### Task 2: Home tool grid + NavKey registry wiring

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`

**Interfaces:**
- Consumes: `HomeKey`, `DevToolNavDisplay` scaffolding from Task 1
- Produces: `EncodingListKey`, `DeviceSpecKey`, `InstalledAppsKey`, `NetworkStatusKey`, `QrGenerateKey`, `QrScanKey`, `DevOptionsKey` — all `@Serializable data object ... : NavKey` — that later tasks' `entry<...>` blocks attach screens to (`EncodingDetailKey` and `AppDetailKey`, which carry data, are declared later in Tasks 4 and 6 alongside the screens that use them)
- Produces: `HomeTool(title: String, key: NavKey)` data class and the grid's navigation callback `onToolClick: (NavKey) -> Unit`

This task only wires *navigation targets* — the destinations themselves are added to `Navigation.kt` in the tasks that build each screen (Tasks 4, 5, 6, 7, 8, 9, 12). Keys that don't have a screen yet are declared now so `HomeScreen` compiles against the full tool list from the start; pushing one onto the backstack before its `entry<...>` exists will throw at runtime, which is fine since nothing taps those cards until their task lands.

- [ ] **Step 1: Add the remaining `NavKey` declarations to `Navigation.kt`**

Add these above `DevToolNavDisplay`, alongside `HomeKey`:

```kotlin
@Serializable
data object EncodingListKey : NavKey

@Serializable
data object DeviceSpecKey : NavKey

@Serializable
data object InstalledAppsKey : NavKey

@Serializable
data object NetworkStatusKey : NavKey

@Serializable
data object QrGenerateKey : NavKey

@Serializable
data object QrScanKey : NavKey

@Serializable
data object DevOptionsKey : NavKey
```

- [ ] **Step 2: Update the `HomeKey` entry to wire navigation**

In `DevToolNavDisplay`'s `entryProvider { }`, change:

```kotlin
            entry<HomeKey> {
                HomeScreen(onToolClick = { key -> backStack.add(key) })
            }
```

- [ ] **Step 3: Rewrite `HomeScreen.kt` as a tool grid**

```kotlin
package com.touktw.devtool.feature.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import com.touktw.devtool.core.ui.DeviceSpecKey
import com.touktw.devtool.core.ui.DevOptionsKey
import com.touktw.devtool.core.ui.EncodingListKey
import com.touktw.devtool.core.ui.InstalledAppsKey
import com.touktw.devtool.core.ui.NetworkStatusKey
import com.touktw.devtool.core.ui.QrGenerateKey
import com.touktw.devtool.core.ui.QrScanKey

data class HomeTool(val title: String, val key: NavKey)

private val homeTools = listOf(
    HomeTool("인코딩/변환 도구", EncodingListKey),
    HomeTool("기기 정보", DeviceSpecKey),
    // NOTE: after Task 4 shipped this feature, the "인코딩/변환 도구" entry was
    // removed from the home grid by product decision (feature code kept, just
    // not surfaced). See Task 12's Step 3 checklist for the updated card count.
    HomeTool("설치된 앱", InstalledAppsKey),
    HomeTool("네트워크 상태", NetworkStatusKey),
    HomeTool("QR 생성", QrGenerateKey),
    HomeTool("QR 스캔", QrScanKey),
    HomeTool("개발자 옵션", DevOptionsKey),
)

@Composable
fun HomeScreen(onToolClick: (NavKey) -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Android Developer") }) }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.padding(padding)
        ) {
            items(homeTools) { tool ->
                Card(
                    modifier = Modifier
                        .padding(8.dp)
                        .clickable { onToolClick(tool.key) }
                ) {
                    Text(text = tool.title, modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}
```

- [ ] **Step 4: Build and manually verify**

```bash
./gradlew assembleDebug
```

Run the app: confirm a 2-column grid of 7 tool cards renders. Tapping a card whose `entry<...>` doesn't exist yet will crash — that's expected until Tasks 4–9/12 add them; just confirm the grid renders and don't tap cards yet.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/home/HomeScreen.kt app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt
git commit -m "Add home tool grid and full NavKey registry"
```

---

### Task 3: Encoding/conversion pure utilities (TDD)

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/encoding/EncodingTools.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/encoding/EncodingToolsTest.kt`

**Interfaces:**
- Produces: `object EncodingTools` with functions `base64Encode(String): String`, `base64Decode(String): Result<String>`, `urlEncode(String): String`, `urlDecode(String): Result<String>`, `hexEncode(String): String`, `hexDecode(String): Result<String>`, `jsonPrettyPrint(String): Result<String>`, `jsonMinify(String): Result<String>`, `epochSecondsToIso(Long, java.time.ZoneId = ZoneId.systemDefault()): String`, `isoToEpochSeconds(String, java.time.ZoneId = ZoneId.systemDefault()): Result<Long>`, `generateUuid(): String` — Task 4's UI calls these directly

All functions are pure Kotlin/JVM (no Android SDK types), so they run as plain JUnit 5 tests with no mocking.

- [ ] **Step 1: Write the failing tests**

`app/src/test/java/com/touktw/devtool/feature/encoding/EncodingToolsTest.kt`:

```kotlin
package com.touktw.devtool.feature.encoding

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.ZoneOffset

class EncodingToolsTest {

    @Test
    fun `base64 encode then decode round-trips`() {
        val encoded = EncodingTools.base64Encode("hello world")
        assertEquals("aGVsbG8gd29ybGQ=", encoded)
        assertEquals("hello world", EncodingTools.base64Decode(encoded).getOrThrow())
    }

    @Test
    fun `base64 decode invalid input fails`() {
        assertTrue(EncodingTools.base64Decode("not valid base64!!").isFailure)
    }

    @Test
    fun `url encode then decode round-trips`() {
        val encoded = EncodingTools.urlEncode("a b&c=d")
        assertEquals("a+b%26c%3Dd", encoded)
        assertEquals("a b&c=d", EncodingTools.urlDecode(encoded).getOrThrow())
    }

    @Test
    fun `hex encode then decode round-trips`() {
        val encoded = EncodingTools.hexEncode("AB")
        assertEquals("4142", encoded)
        assertEquals("AB", EncodingTools.hexDecode(encoded).getOrThrow())
    }

    @Test
    fun `hex decode odd length fails`() {
        assertTrue(EncodingTools.hexDecode("abc").isFailure)
    }

    @Test
    fun `json pretty print formats compact object`() {
        val result = EncodingTools.jsonPrettyPrint("""{"a":1,"b":[1,2]}""").getOrThrow()
        assertTrue(result.contains("\n"))
        assertEquals(
            EncodingTools.jsonMinify(result).getOrThrow(),
            EncodingTools.jsonMinify("""{"a":1,"b":[1,2]}""").getOrThrow()
        )
    }

    @Test
    fun `json pretty print rejects invalid json`() {
        assertTrue(EncodingTools.jsonPrettyPrint("not json").isFailure)
    }

    @Test
    fun `epoch seconds to iso and back round-trips`() {
        val iso = EncodingTools.epochSecondsToIso(0L, ZoneOffset.UTC)
        assertEquals("1970-01-01T00:00:00", iso)
        assertEquals(0L, EncodingTools.isoToEpochSeconds(iso, ZoneOffset.UTC).getOrThrow())
    }

    @Test
    fun `generateUuid produces unique valid uuids`() {
        val first = EncodingTools.generateUuid()
        val second = EncodingTools.generateUuid()
        assertTrue(first != second)
        assertTrue(Regex("[0-9a-f-]{36}").matches(first))
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.encoding.EncodingToolsTest"
```

Expected: FAIL — `EncodingTools` is unresolved.

- [ ] **Step 3: Implement `EncodingTools.kt`**

```kotlin
package com.touktw.devtool.feature.encoding

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.net.URLDecoder
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID

object EncodingTools {

    private val prettyJson = Json { prettyPrint = true; prettyPrintIndent = "  " }
    private val compactJson = Json { prettyPrint = false }

    fun base64Encode(input: String): String =
        Base64.getEncoder().encodeToString(input.toByteArray(Charsets.UTF_8))

    fun base64Decode(input: String): Result<String> = runCatching {
        String(Base64.getDecoder().decode(input), Charsets.UTF_8)
    }

    fun urlEncode(input: String): String = URLEncoder.encode(input, "UTF-8")

    fun urlDecode(input: String): Result<String> = runCatching {
        URLDecoder.decode(input, "UTF-8")
    }

    fun hexEncode(input: String): String =
        input.toByteArray(Charsets.UTF_8).joinToString("") { "%02x".format(it) }

    fun hexDecode(input: String): Result<String> = runCatching {
        require(input.length % 2 == 0) { "Hex string must have an even length" }
        val bytes = ByteArray(input.length / 2) { i ->
            ((Character.digit(input[i * 2], 16) shl 4) + Character.digit(input[i * 2 + 1], 16)).toByte()
        }
        String(bytes, Charsets.UTF_8)
    }

    fun jsonPrettyPrint(input: String): Result<String> = runCatching {
        prettyJson.encodeToString(JsonElement.serializer(), Json.parseToJsonElement(input.trim()))
    }

    fun jsonMinify(input: String): Result<String> = runCatching {
        compactJson.encodeToString(JsonElement.serializer(), Json.parseToJsonElement(input.trim()))
    }

    fun epochSecondsToIso(epochSeconds: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochSecond(epochSeconds).atZone(zoneId).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)

    fun isoToEpochSeconds(isoDateTime: String, zoneId: ZoneId = ZoneId.systemDefault()): Result<Long> = runCatching {
        LocalDateTime.parse(isoDateTime).atZone(zoneId).toEpochSecond()
    }

    fun generateUuid(): String = UUID.randomUUID().toString()
}
```

- [ ] **Step 4: Run tests to verify they pass**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.encoding.EncodingToolsTest"
```

Expected: PASS, all 9 tests green.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/encoding/EncodingTools.kt app/src/test/java/com/touktw/devtool/feature/encoding/EncodingToolsTest.kt
git commit -m "Add pure encoding/conversion utilities with unit tests"
```

---

### Task 4: Encoding feature screens

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/encoding/EncodingListScreen.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/encoding/EncodingDetailScreen.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`

**Interfaces:**
- Consumes: `EncodingTools` functions from Task 3; `EncodingListKey` from Task 2's `Navigation.kt`
- Produces: `EncodingToolId` enum (`BASE64`, `URL`, `HEX`, `JSON`, `TIMESTAMP`, `UUID`) that `EncodingListScreen` navigates with and `EncodingDetailScreen` switches on; `EncodingDetailKey(toolId: EncodingToolId) : NavKey` (declared in `Navigation.kt`) that the `entry<EncodingDetailKey>` block switches on

- [ ] **Step 1: Write `EncodingListScreen.kt`**

```kotlin
package com.touktw.devtool.feature.encoding

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import kotlinx.serialization.Serializable

@Serializable
enum class EncodingToolId(val title: String) {
    BASE64("Base64"),
    URL("URL Encode/Decode"),
    HEX("Hex"),
    JSON("JSON Pretty/Minify"),
    TIMESTAMP("Timestamp ↔ Date"),
    UUID("UUID Generator"),
}

@Composable
fun EncodingListScreen(onToolClick: (EncodingToolId) -> Unit) {
    Scaffold(
        topBar = { TopAppBar(title = { Text("인코딩/변환 도구") }) }
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding)) {
            items(EncodingToolId.entries.toList()) { tool ->
                ListItem(
                    headlineContent = { Text(tool.title) },
                    modifier = Modifier.clickable { onToolClick(tool) }
                )
            }
        }
    }
}
```

- [ ] **Step 2: Write `EncodingDetailScreen.kt`**

```kotlin
package com.touktw.devtool.feature.encoding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun EncodingDetailScreen(toolId: EncodingToolId) {
    var input by remember { mutableStateOf("") }
    var output by remember { mutableStateOf("") }

    Scaffold(
        topBar = { TopAppBar(title = { Text(toolId.title) }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (toolId != EncodingToolId.UUID) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("입력") },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            when (toolId) {
                EncodingToolId.BASE64 -> {
                    Button(onClick = { output = EncodingTools.base64Encode(input) }) { Text("Encode") }
                    Button(onClick = { output = EncodingTools.base64Decode(input).getOrElse { "에러: ${it.message}" } }) { Text("Decode") }
                }
                EncodingToolId.URL -> {
                    Button(onClick = { output = EncodingTools.urlEncode(input) }) { Text("Encode") }
                    Button(onClick = { output = EncodingTools.urlDecode(input).getOrElse { "에러: ${it.message}" } }) { Text("Decode") }
                }
                EncodingToolId.HEX -> {
                    Button(onClick = { output = EncodingTools.hexEncode(input) }) { Text("Encode") }
                    Button(onClick = { output = EncodingTools.hexDecode(input).getOrElse { "에러: ${it.message}" } }) { Text("Decode") }
                }
                EncodingToolId.JSON -> {
                    Button(onClick = { output = EncodingTools.jsonPrettyPrint(input).getOrElse { "에러: ${it.message}" } }) { Text("Pretty") }
                    Button(onClick = { output = EncodingTools.jsonMinify(input).getOrElse { "에러: ${it.message}" } }) { Text("Minify") }
                }
                EncodingToolId.TIMESTAMP -> {
                    Button(onClick = {
                        output = input.toLongOrNull()?.let { EncodingTools.epochSecondsToIso(it) }
                            ?: "에러: 숫자(epoch seconds)를 입력하세요"
                    }) { Text("→ 날짜") }
                    Button(onClick = { output = EncodingTools.isoToEpochSeconds(input).getOrElse { "에러: ${it.message}" }.toString() }) { Text("→ Timestamp") }
                }
                EncodingToolId.UUID -> {
                    Button(onClick = { output = EncodingTools.generateUuid() }) { Text("생성") }
                }
            }

            Text("결과: $output", modifier = Modifier.padding(top = 16.dp))
        }
    }
}
```

- [ ] **Step 3: Add `EncodingDetailKey` and wire both destinations in `Navigation.kt`**

Add above `DevToolNavDisplay`, alongside the other `NavKey` declarations:

```kotlin
@Serializable
data class EncodingDetailKey(val toolId: EncodingToolId) : NavKey
```

Add imports `com.touktw.devtool.feature.encoding.EncodingDetailScreen`, `com.touktw.devtool.feature.encoding.EncodingListScreen`, `com.touktw.devtool.feature.encoding.EncodingToolId`, and add these lines inside `entryProvider { }`:

```kotlin
            entry<EncodingListKey> {
                EncodingListScreen(onToolClick = { tool -> backStack.add(EncodingDetailKey(tool)) })
            }
            entry<EncodingDetailKey> { key ->
                EncodingDetailScreen(key.toolId)
            }
```

- [ ] **Step 4: Build and manually verify**

```bash
./gradlew assembleDebug
```

Run the app: tap "인코딩/변환 도구" from home, tap each tool, confirm Base64/URL/Hex/JSON round-trip correctly and UUID generates a new value each tap.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/encoding app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt
git commit -m "Add encoding tools list and detail screens"
```

---

### Task 5: Device spec info (provider + ViewModel + tests) + screen

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/deviceinfo/DeviceInfoModels.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/deviceinfo/DeviceInfoProvider.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/deviceinfo/DeviceInfoViewModel.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/deviceinfo/DeviceInfoScreen.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/deviceinfo/DeviceInfoViewModelTest.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`

**Interfaces:**
- Produces: `DeviceSpec` data class, `ScreenInfo` data class (`DeviceInfoModels.kt`)
- Produces: `interface DeviceInfoProvider { fun getDeviceSpec(): DeviceSpec; fun getScreenInfo(): ScreenInfo }` and `class AndroidDeviceInfoProvider(context: Context) : DeviceInfoProvider`
- Produces: `class DeviceInfoViewModel(provider: DeviceInfoProvider) : ViewModel()` exposing `state: StateFlow<DeviceInfoUiState>`
- Consumes: `DeviceSpecKey` from Task 2's `Navigation.kt`

- [ ] **Step 1: Write `DeviceInfoModels.kt`**

```kotlin
package com.touktw.devtool.feature.deviceinfo

data class DeviceSpec(
    val model: String,
    val manufacturer: String,
    val osVersion: String,
    val apiLevel: Int,
    val cpuAbi: String,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val totalStorageBytes: Long,
    val availableStorageBytes: Long,
)

data class ScreenInfo(
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val density: Float,
    val refreshRateHz: Float,
)
```

- [ ] **Step 2: Write the failing ViewModel test**

`app/src/test/java/com/touktw/devtool/feature/deviceinfo/DeviceInfoViewModelTest.kt`:

```kotlin
package com.touktw.devtool.feature.deviceinfo

import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@ExperimentalCoroutinesApi
class DeviceInfoViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loads device spec and screen info from provider`() = runTest {
        val spec = DeviceSpec(
            model = "Pixel 8", manufacturer = "Google", osVersion = "15", apiLevel = 35,
            cpuAbi = "arm64-v8a", totalRamBytes = 8_000_000_000, availableRamBytes = 3_000_000_000,
            totalStorageBytes = 128_000_000_000, availableStorageBytes = 64_000_000_000,
        )
        val screen = ScreenInfo(widthPx = 1080, heightPx = 2400, densityDpi = 420, density = 2.625f, refreshRateHz = 120f)
        val provider = mockk<DeviceInfoProvider> {
            every { getDeviceSpec() } returns spec
            every { getScreenInfo() } returns screen
        }

        val viewModel = DeviceInfoViewModel(provider)
        dispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(spec, state.deviceSpec)
        assertEquals(screen, state.screenInfo)
    }
}
```

- [ ] **Step 3: Run tests to verify they fail**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.deviceinfo.DeviceInfoViewModelTest"
```

Expected: FAIL — `DeviceInfoProvider`/`DeviceInfoViewModel` unresolved.

- [ ] **Step 4: Write `DeviceInfoProvider.kt`**

```kotlin
package com.touktw.devtool.feature.deviceinfo

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import android.view.WindowManager

interface DeviceInfoProvider {
    fun getDeviceSpec(): DeviceSpec
    fun getScreenInfo(): ScreenInfo
}

class AndroidDeviceInfoProvider(private val context: Context) : DeviceInfoProvider {

    override fun getDeviceSpec(): DeviceSpec {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo().also { activityManager.getMemoryInfo(it) }
        val dataStat = StatFs(context.filesDir.path)

        return DeviceSpec(
            model = Build.MODEL,
            manufacturer = Build.MANUFACTURER,
            osVersion = Build.VERSION.RELEASE,
            apiLevel = Build.VERSION.SDK_INT,
            cpuAbi = Build.SUPPORTED_ABIS.firstOrNull() ?: "unknown",
            totalRamBytes = memoryInfo.totalMem,
            availableRamBytes = memoryInfo.availMem,
            totalStorageBytes = dataStat.totalBytes,
            availableStorageBytes = dataStat.availableBytes,
        )
    }

    override fun getScreenInfo(): ScreenInfo {
        val metrics = context.resources.displayMetrics
        val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val refreshRate = windowManager.defaultDisplay.refreshRate

        return ScreenInfo(
            widthPx = metrics.widthPixels,
            heightPx = metrics.heightPixels,
            densityDpi = metrics.densityDpi,
            density = metrics.density,
            refreshRateHz = refreshRate,
        )
    }
}
```

- [ ] **Step 5: Write `DeviceInfoViewModel.kt`**

```kotlin
package com.touktw.devtool.feature.deviceinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class DeviceInfoUiState(
    val isLoading: Boolean = true,
    val deviceSpec: DeviceSpec? = null,
    val screenInfo: ScreenInfo? = null,
)

class DeviceInfoViewModel(private val provider: DeviceInfoProvider) : ViewModel() {

    private val _state = MutableStateFlow(DeviceInfoUiState())
    val state: StateFlow<DeviceInfoUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            val (spec, screen) = withContext(Dispatchers.IO) {
                provider.getDeviceSpec() to provider.getScreenInfo()
            }
            _state.value = DeviceInfoUiState(isLoading = false, deviceSpec = spec, screenInfo = screen)
        }
    }
}
```

`getDeviceSpec()`/`getScreenInfo()` call into `ActivityManager.getMemoryInfo()` (binder IPC) and `StatFs` (blocking `statvfs()` syscalls) — both must run off the main thread, hence `withContext(Dispatchers.IO)`.

- [ ] **Step 6: Run tests to verify they pass**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.deviceinfo.DeviceInfoViewModelTest"
```

Expected: PASS.

- [ ] **Step 7: Write `DeviceInfoScreen.kt`**

```kotlin
package com.touktw.devtool.feature.deviceinfo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel

@Composable
fun DeviceInfoScreen(viewModel: DeviceInfoViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()

    Scaffold(
        topBar = { TopAppBar(title = { Text("기기 정보") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            if (state.isLoading) {
                CircularProgressIndicator()
                return@Column
            }
            val spec = state.deviceSpec!!
            val screen = state.screenInfo!!
            Text("모델: ${spec.manufacturer} ${spec.model}")
            Text("OS: Android ${spec.osVersion} (API ${spec.apiLevel})")
            Text("CPU ABI: ${spec.cpuAbi}")
            Text("RAM: ${spec.availableRamBytes / 1_000_000}MB / ${spec.totalRamBytes / 1_000_000}MB")
            Text("저장공간: ${spec.availableStorageBytes / 1_000_000_000}GB / ${spec.totalStorageBytes / 1_000_000_000}GB")
            Text("화면: ${screen.widthPx}x${screen.heightPx}px, ${screen.densityDpi}dpi, density=${screen.density}")
            Text("Refresh rate: ${screen.refreshRateHz}Hz")
        }
    }
}
```

- [ ] **Step 8: Register Koin binding**

In `AppModule.kt`, add inside `module { ... }`:

```kotlin
    single<DeviceInfoProvider> { AndroidDeviceInfoProvider(androidContext()) }
    viewModel { DeviceInfoViewModel(get()) }
```

Add imports `com.touktw.devtool.feature.deviceinfo.AndroidDeviceInfoProvider`, `com.touktw.devtool.feature.deviceinfo.DeviceInfoProvider`, `com.touktw.devtool.feature.deviceinfo.DeviceInfoViewModel`, `org.koin.android.ext.koin.androidContext`, `org.koin.androidx.viewmodel.dsl.viewModel`.

- [ ] **Step 9: Wire the entry**

In `Navigation.kt`, add import `com.touktw.devtool.feature.deviceinfo.DeviceInfoScreen` and inside `entryProvider { }`:

```kotlin
            entry<DeviceSpecKey> { DeviceInfoScreen() }
```

- [ ] **Step 10: Build and manually verify**

```bash
./gradlew assembleDebug
```

Run the app, tap "기기 정보", confirm real device values render (not zeros/placeholders).

- [ ] **Step 11: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/deviceinfo/DeviceInfoModels.kt app/src/main/java/com/touktw/devtool/feature/deviceinfo/DeviceInfoProvider.kt app/src/main/java/com/touktw/devtool/feature/deviceinfo/DeviceInfoViewModel.kt app/src/main/java/com/touktw/devtool/feature/deviceinfo/DeviceInfoScreen.kt app/src/test/java/com/touktw/devtool/feature/deviceinfo/DeviceInfoViewModelTest.kt app/src/main/java/com/touktw/devtool/core/di/AppModule.kt app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt
git commit -m "Add device spec info feature with tested ViewModel"
```

---

### Task 6: Installed apps list & detail (provider + ViewModel + tests) + screens

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/deviceinfo/InstalledAppsModels.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/deviceinfo/InstalledAppsProvider.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/deviceinfo/InstalledAppsViewModel.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/deviceinfo/InstalledAppsScreen.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/deviceinfo/AppDetailScreen.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/deviceinfo/InstalledAppsProviderTest.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`

**Interfaces:**
- Produces: `InstalledAppSummary`, `AppDetail` data classes
- Produces: `interface InstalledAppsProvider { fun listInstalledApps(): List<InstalledAppSummary>; fun getAppDetail(packageName: String): AppDetail }` and `class AndroidInstalledAppsProvider(packageManager: PackageManager) : InstalledAppsProvider`
- Produces: `class InstalledAppsViewModel(provider: InstalledAppsProvider) : ViewModel()` exposing `state: StateFlow<InstalledAppsUiState>`
- Produces: `AppDetailKey(packageName: String) : NavKey` (declared in `Navigation.kt`) that the `entry<AppDetailKey>` block switches on
- Consumes: `InstalledAppsKey` from Task 2's `Navigation.kt`

- [ ] **Step 1: Write `InstalledAppsModels.kt`**

```kotlin
package com.touktw.devtool.feature.deviceinfo

data class InstalledAppSummary(
    val packageName: String,
    val appName: String,
    val versionName: String?,
    val isSystemApp: Boolean,
)

data class AppDetail(
    val packageName: String,
    val appName: String,
    val versionName: String?,
    val versionCode: Long,
    val permissions: List<String>,
    val signatureSha256: String?,
)
```

- [ ] **Step 2: Write the failing provider test**

The mapping logic (`ApplicationInfo` → `InstalledAppSummary`, `isSystemApp` flag check) is what's worth testing; mock `PackageManager` and `ApplicationInfo`/`PackageInfo` with MockK.

`app/src/test/java/com/touktw/devtool/feature/deviceinfo/InstalledAppsProviderTest.kt`:

```kotlin
package com.touktw.devtool.feature.deviceinfo

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class InstalledAppsProviderTest {

    @Test
    fun `flags system apps based on FLAG_SYSTEM`() {
        val userAppInfo = ApplicationInfo().apply {
            packageName = "com.example.user"
            flags = 0
        }
        val systemAppInfo = ApplicationInfo().apply {
            packageName = "com.example.system"
            flags = ApplicationInfo.FLAG_SYSTEM
        }
        val packageManager = mockk<PackageManager> {
            every { getInstalledApplications(any<Int>()) } returns listOf(userAppInfo, systemAppInfo)
            every { getApplicationLabel(userAppInfo) } returns "User App"
            every { getApplicationLabel(systemAppInfo) } returns "System App"
            every { getPackageInfo("com.example.user", 0) } returns android.content.pm.PackageInfo().apply { versionName = "1.0" }
            every { getPackageInfo("com.example.system", 0) } returns android.content.pm.PackageInfo().apply { versionName = "2.0" }
        }

        val provider = AndroidInstalledAppsProvider(packageManager)
        val apps = provider.listInstalledApps()

        val userApp = apps.first { it.packageName == "com.example.user" }
        val systemApp = apps.first { it.packageName == "com.example.system" }
        assertEquals("User App", userApp.appName)
        assertFalse(userApp.isSystemApp)
        assertEquals("1.0", userApp.versionName)
        assertTrue(systemApp.isSystemApp)
    }
}
```

- [ ] **Step 3: Run tests to verify they fail**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.deviceinfo.InstalledAppsProviderTest"
```

Expected: FAIL — `AndroidInstalledAppsProvider` unresolved.

- [ ] **Step 4: Write `InstalledAppsProvider.kt`**

Uses the pre-API-33 `PackageManager` overloads throughout (`@Suppress("DEPRECATION")`) so the same code path works uniformly from `minSdk 26` up — the newer `ApplicationInfoFlags`/`PackageInfoFlags` overloads only exist from API 33.

```kotlin
package com.touktw.devtool.feature.deviceinfo

import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import java.security.MessageDigest

interface InstalledAppsProvider {
    fun listInstalledApps(): List<InstalledAppSummary>
    fun getAppDetail(packageName: String): AppDetail
}

class AndroidInstalledAppsProvider(private val packageManager: PackageManager) : InstalledAppsProvider {

    @Suppress("DEPRECATION")
    override fun listInstalledApps(): List<InstalledAppSummary> {
        return packageManager.getInstalledApplications(0).map { appInfo ->
            InstalledAppSummary(
                packageName = appInfo.packageName,
                appName = packageManager.getApplicationLabel(appInfo).toString(),
                versionName = runCatching { packageManager.getPackageInfo(appInfo.packageName, 0).versionName }.getOrNull(),
                isSystemApp = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
            )
        }
    }

    @Suppress("DEPRECATION")
    override fun getAppDetail(packageName: String): AppDetail {
        val permissionsFlags = PackageManager.GET_PERMISSIONS
        val signatureFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val packageInfo = packageManager.getPackageInfo(packageName, permissionsFlags or signatureFlags)
        val appInfo = packageInfo.applicationInfo!!

        val signatureBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            packageInfo.signatures?.firstOrNull()?.toByteArray()
        }
        val signatureSha256 = signatureBytes?.let {
            MessageDigest.getInstance("SHA-256").digest(it).joinToString(":") { b -> "%02X".format(b) }
        }

        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            packageInfo.longVersionCode
        } else {
            packageInfo.versionCode.toLong()
        }

        return AppDetail(
            packageName = packageName,
            appName = packageManager.getApplicationLabel(appInfo).toString(),
            versionName = packageInfo.versionName,
            versionCode = versionCode,
            permissions = packageInfo.requestedPermissions?.toList() ?: emptyList(),
            signatureSha256 = signatureSha256,
        )
    }
}
```

- [ ] **Step 5: Run tests to verify they pass**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.deviceinfo.InstalledAppsProviderTest"
```

Expected: PASS.

- [ ] **Step 6: Write `InstalledAppsViewModel.kt`**

```kotlin
package com.touktw.devtool.feature.deviceinfo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledAppsUiState(
    val isLoading: Boolean = true,
    val apps: List<InstalledAppSummary> = emptyList(),
)

class InstalledAppsViewModel(private val provider: InstalledAppsProvider) : ViewModel() {

    private val _state = MutableStateFlow(InstalledAppsUiState())
    val state: StateFlow<InstalledAppsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val apps = withContext(Dispatchers.IO) {
                provider.listInstalledApps().sortedBy { it.appName.lowercase() }
            }
            _state.value = InstalledAppsUiState(isLoading = false, apps = apps)
        }
    }
}
```

- [ ] **Step 7: Write `InstalledAppsScreen.kt`**

```kotlin
package com.touktw.devtool.feature.deviceinfo

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import org.koin.androidx.compose.koinViewModel

@Composable
fun InstalledAppsScreen(
    onAppClick: (String) -> Unit,
    viewModel: InstalledAppsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsState()

    Scaffold(
        topBar = { TopAppBar(title = { Text("설치된 앱") }) }
    ) { padding ->
        if (state.isLoading) {
            CircularProgressIndicator(modifier = Modifier.padding(padding))
            return@Scaffold
        }
        LazyColumn(modifier = Modifier.padding(padding)) {
            items(state.apps) { app ->
                ListItem(
                    headlineContent = { Text(app.appName) },
                    supportingContent = { Text("${app.packageName}${if (app.isSystemApp) " (system)" else ""}") },
                    modifier = Modifier.clickable { onAppClick(app.packageName) }
                )
            }
        }
    }
}
```

- [ ] **Step 8: Write `AppDetailScreen.kt`**

Fetches detail directly from the injected `InstalledAppsProvider` (no dedicated ViewModel needed — a single lookup keyed by a nav argument). `getAppDetail` calls `PackageManager.getPackageInfo` (binder IPC) and hashes the signature with `MessageDigest` — both off-main work — so the fetch runs inside `produceState` on `Dispatchers.IO`, not synchronously during composition:

```kotlin
package com.touktw.devtool.feature.deviceinfo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@Composable
fun AppDetailScreen(packageName: String, provider: InstalledAppsProvider = koinInject()) {
    val detail by produceState<AppDetail?>(initialValue = null, packageName) {
        value = withContext(Dispatchers.IO) { provider.getAppDetail(packageName) }
    }
    val current = detail

    Scaffold(
        topBar = { TopAppBar(title = { Text(current?.appName ?: "") }) }
    ) { padding ->
        if (current == null) {
            CircularProgressIndicator(modifier = Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("패키지: ${current.packageName}")
            Text("버전: ${current.versionName ?: "unknown"} (${current.versionCode})")
            Text("서명 SHA-256: ${current.signatureSha256 ?: "unknown"}")
            Text("권한 (${current.permissions.size}):")
            current.permissions.forEach { Text("- $it") }
        }
    }
}
```

- [ ] **Step 9: Register Koin bindings**

In `AppModule.kt`, add:

```kotlin
    single<InstalledAppsProvider> { AndroidInstalledAppsProvider(androidContext().packageManager) }
    viewModel { InstalledAppsViewModel(get()) }
```

- [ ] **Step 10: Add `AppDetailKey` and wire both entries**

Add above `DevToolNavDisplay`, alongside the other `NavKey` declarations:

```kotlin
@Serializable
data class AppDetailKey(val packageName: String) : NavKey
```

Add imports for `AppDetailScreen`, `InstalledAppsScreen`, and inside `entryProvider { }`:

```kotlin
            entry<InstalledAppsKey> {
                InstalledAppsScreen(onAppClick = { pkg -> backStack.add(AppDetailKey(pkg)) })
            }
            entry<AppDetailKey> { key ->
                AppDetailScreen(key.packageName)
            }
```

- [ ] **Step 11: Build and manually verify**

```bash
./gradlew assembleDebug
```

Run the app, tap "설치된 앱", confirm the real installed-app list renders, tap an app, confirm its detail (version, permissions, signature) renders.

- [ ] **Step 12: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/deviceinfo app/src/test/java/com/touktw/devtool/feature/deviceinfo/InstalledAppsProviderTest.kt app/src/main/java/com/touktw/devtool/core/di/AppModule.kt app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt
git commit -m "Add installed apps list and detail feature with tested provider"
```

---

### Task 7: Network status (provider + ViewModel + tests) + screen

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/network/NetworkStatusModels.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/network/NetworkStatusProvider.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/network/NetworkStatusViewModel.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/network/NetworkStatusScreen.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/network/NetworkStatusProviderTest.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`

**Interfaces:**
- Produces: `NetworkStatusInfo` data class, `enum class NetworkTransport { WIFI, CELLULAR, ETHERNET, OTHER, NONE }`
- Produces: `interface NetworkStatusProvider { fun getStatus(): NetworkStatusInfo }` and `class AndroidNetworkStatusProvider(connectivityManager: ConnectivityManager) : NetworkStatusProvider`
- Produces: `class NetworkStatusViewModel(provider: NetworkStatusProvider) : ViewModel()` exposing `state: StateFlow<NetworkStatusUiState>`
- Consumes: `NetworkStatusKey` from Task 2's `Navigation.kt`

- [ ] **Step 1: Write `NetworkStatusModels.kt`**

```kotlin
package com.touktw.devtool.feature.network

enum class NetworkTransport { WIFI, CELLULAR, ETHERNET, OTHER, NONE }

data class NetworkStatusInfo(
    val isConnected: Boolean,
    val transport: NetworkTransport,
    val ipAddress: String?,
)
```

- [ ] **Step 2: Write the failing provider test**

Only the transport-classification branch is meaningfully mockable (the IP lookup uses static `NetworkInterface` and isn't worth mocking); the test covers `getStatus()`'s decision logic given mocked `ConnectivityManager`/`Network`/`NetworkCapabilities`.

`app/src/test/java/com/touktw/devtool/feature/network/NetworkStatusProviderTest.kt`:

```kotlin
package com.touktw.devtool.feature.network

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class NetworkStatusProviderTest {

    @Test
    fun `reports disconnected when there is no active network`() {
        val connectivityManager = mockk<ConnectivityManager> {
            every { activeNetwork } returns null
        }

        val status = AndroidNetworkStatusProvider(connectivityManager).getStatus()

        assertFalse(status.isConnected)
        assertEquals(NetworkTransport.NONE, status.transport)
    }

    @Test
    fun `classifies wifi transport when active network has wifi capability`() {
        val network = mockk<Network>()
        val capabilities = mockk<NetworkCapabilities> {
            every { hasTransport(NetworkCapabilities.TRANSPORT_WIFI) } returns true
            every { hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) } returns false
            every { hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) } returns false
        }
        val connectivityManager = mockk<ConnectivityManager> {
            every { activeNetwork } returns network
            every { getNetworkCapabilities(network) } returns capabilities
        }

        val status = AndroidNetworkStatusProvider(connectivityManager).getStatus()

        assertEquals(NetworkTransport.WIFI, status.transport)
    }
}
```

- [ ] **Step 3: Run tests to verify they fail**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.network.NetworkStatusProviderTest"
```

Expected: FAIL — `AndroidNetworkStatusProvider` unresolved.

- [ ] **Step 4: Write `NetworkStatusProvider.kt`**

```kotlin
package com.touktw.devtool.feature.network

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException

interface NetworkStatusProvider {
    fun getStatus(): NetworkStatusInfo
}

class AndroidNetworkStatusProvider(private val connectivityManager: ConnectivityManager) : NetworkStatusProvider {

    override fun getStatus(): NetworkStatusInfo {
        val network = connectivityManager.activeNetwork
            ?: return NetworkStatusInfo(isConnected = false, transport = NetworkTransport.NONE, ipAddress = null)
        val capabilities = connectivityManager.getNetworkCapabilities(network)
            ?: return NetworkStatusInfo(isConnected = false, transport = NetworkTransport.NONE, ipAddress = null)

        val transport = when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransport.WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransport.CELLULAR
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransport.ETHERNET
            else -> NetworkTransport.OTHER
        }

        return NetworkStatusInfo(isConnected = true, transport = transport, ipAddress = findDeviceIpAddress())
    }

    private fun findDeviceIpAddress(): String? = try {
        NetworkInterface.getNetworkInterfaces().asSequence()
            .flatMap { it.inetAddresses.asSequence() }
            .firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
            ?.hostAddress
    } catch (e: SocketException) {
        null
    }
}
```

- [ ] **Step 5: Run tests to verify they pass**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.network.NetworkStatusProviderTest"
```

Expected: PASS.

- [ ] **Step 6: Write `NetworkStatusViewModel.kt`**

```kotlin
package com.touktw.devtool.feature.network

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class NetworkStatusUiState(
    val isLoading: Boolean = true,
    val status: NetworkStatusInfo? = null,
)

class NetworkStatusViewModel(private val provider: NetworkStatusProvider) : ViewModel() {

    private val _state = MutableStateFlow(NetworkStatusUiState())
    val state: StateFlow<NetworkStatusUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val status = withContext(Dispatchers.IO) { provider.getStatus() }
            _state.value = NetworkStatusUiState(isLoading = false, status = status)
        }
    }
}
```

- [ ] **Step 7: Write `NetworkStatusScreen.kt`**

```kotlin
package com.touktw.devtool.feature.network

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel

@Composable
fun NetworkStatusScreen(viewModel: NetworkStatusViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()

    Scaffold(
        topBar = { TopAppBar(title = { Text("네트워크 상태") }) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            if (state.isLoading) {
                CircularProgressIndicator()
            } else {
                val status = state.status!!
                Text("연결됨: ${status.isConnected}")
                Text("전송 방식: ${status.transport}")
                Text("IP: ${status.ipAddress ?: "unknown"}")
            }
            Button(onClick = { viewModel.refresh() }, modifier = Modifier.padding(top = 16.dp)) {
                Text("새로고침")
            }
        }
    }
}
```

- [ ] **Step 8: Register Koin bindings**

In `AppModule.kt`, add import `android.net.ConnectivityManager` and:

```kotlin
    single<NetworkStatusProvider> {
        AndroidNetworkStatusProvider(androidContext().getSystemService(ConnectivityManager::class.java))
    }
    viewModel { NetworkStatusViewModel(get()) }
```

- [ ] **Step 9: Wire the entry**

In `Navigation.kt`, add import `com.touktw.devtool.feature.network.NetworkStatusScreen` and inside `entryProvider { }`:

```kotlin
            entry<NetworkStatusKey> { NetworkStatusScreen() }
```

- [ ] **Step 10: Build and manually verify**

```bash
./gradlew assembleDebug
```

Run the app, tap "네트워크 상태", confirm it reflects real Wi-Fi/cellular state and IP.

- [ ] **Step 11: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/network/NetworkStatusModels.kt app/src/main/java/com/touktw/devtool/feature/network/NetworkStatusProvider.kt app/src/main/java/com/touktw/devtool/feature/network/NetworkStatusViewModel.kt app/src/main/java/com/touktw/devtool/feature/network/NetworkStatusScreen.kt app/src/test/java/com/touktw/devtool/feature/network/NetworkStatusProviderTest.kt app/src/main/java/com/touktw/devtool/core/di/AppModule.kt app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt
git commit -m "Add network status feature with tested provider"
```

---

### Task 8: QR code generation screen

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/network/QrCodeGenerator.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/network/QrGenerateScreen.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`

**Interfaces:**
- Produces: `object QrCodeGenerator { fun generate(content: String, sizePx: Int = 512): android.graphics.Bitmap? }`
- Consumes: `QrGenerateKey` from Task 2's `Navigation.kt`

`QrCodeGenerator.generate` calls into `android.graphics.Bitmap`, which is a stub on the JVM unit-test classpath — this task is implementation + manual verification only, no unit test (consistent with the spec excluding graphics/UI rendering from the unit-test scope).

- [ ] **Step 1: Write `QrCodeGenerator.kt`**

```kotlin
package com.touktw.devtool.feature.network

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter

object QrCodeGenerator {
    fun generate(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        val bitMatrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bitmap.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bitmap
    }
}
```

- [ ] **Step 2: Write `QrGenerateScreen.kt`**

```kotlin
package com.touktw.devtool.feature.network

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp

@Composable
fun QrGenerateScreen() {
    var text by remember { mutableStateOf("") }
    val bitmap by remember { derivedStateOf { QrCodeGenerator.generate(text) } }

    Scaffold(
        topBar = { TopAppBar(title = { Text("QR 생성") }) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).padding(16.dp)) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("텍스트 또는 URL") },
                modifier = Modifier.fillMaxWidth()
            )
            bitmap?.let { bmp ->
                Image(bitmap = bmp.asImageBitmap(), contentDescription = "생성된 QR 코드", modifier = Modifier.padding(top = 16.dp))
            }
        }
    }
}
```

- [ ] **Step 3: Wire the entry**

In `Navigation.kt`, add import `com.touktw.devtool.feature.network.QrGenerateScreen` and inside `entryProvider { }`:

```kotlin
            entry<QrGenerateKey> { QrGenerateScreen() }
```

- [ ] **Step 4: Build and manually verify**

```bash
./gradlew assembleDebug
```

Run the app, tap "QR 생성", type a URL, confirm a scannable QR image renders (verify by scanning it with another device's camera app).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/network/QrCodeGenerator.kt app/src/main/java/com/touktw/devtool/feature/network/QrGenerateScreen.kt app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt
git commit -m "Add QR code generation screen"
```

---

### Task 9: QR code scan screen

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/network/QrScanScreen.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`

**Interfaces:**
- Consumes: `QrScanKey` from Task 2's `Navigation.kt`; `CAMERA` permission declared in Task 1's manifest

CameraX preview + ML Kit barcode analysis is framework glue with no meaningful pure-logic seam — implementation + manual verification only, same rationale as Task 8.

- [ ] **Step 1: Write `QrScanScreen.kt`**

```kotlin
package com.touktw.devtool.feature.network

import android.Manifest
import android.content.pm.PackageManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun QrScanScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var scannedValue by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }

    // Requesting inside LaunchedEffect (keyed on the permission flag) means this
    // fires once on entry, not on every recomposition while permission is denied —
    // calling permissionLauncher.launch() directly in the composable body would
    // re-trigger the system dialog on unrelated recompositions.
    LaunchedEffect(hasCameraPermission) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("QR 스캔") }) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            if (!hasCameraPermission) {
                Text("카메라 권한이 필요합니다.")
                return@Column
            }

            scannedValue?.let { Text("스캔 결과: $it") }

            // Created via remember (not inside AndroidView's factory) so onRelease
            // below can also reach them to shut down/close on teardown.
            val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
            val scanner = remember { BarcodeScanning.getClient() }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val previewView = PreviewView(ctx)
                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

                    cameraProviderFuture.addListener({
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.setSurfaceProvider(previewView.surfaceProvider)
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { analysisUseCase ->
                                analysisUseCase.setAnalyzer(analysisExecutor) { imageProxy: ImageProxy ->
                                    val mediaImage = imageProxy.image
                                    if (mediaImage != null) {
                                        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                                        scanner.process(image)
                                            .addOnSuccessListener { barcodes: List<Barcode> ->
                                                barcodes.firstOrNull()?.rawValue?.let { scannedValue = it }
                                            }
                                            .addOnCompleteListener { imageProxy.close() }
                                    } else {
                                        imageProxy.close()
                                    }
                                }
                            }

                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis
                        )
                    }, ContextCompat.getMainExecutor(ctx))

                    previewView
                },
                onRelease = {
                    analysisExecutor.shutdown()
                    scanner.close()
                }
            )
        }
    }
}
```

- [ ] **Step 2: Wire the entry**

In `Navigation.kt`, add import `com.touktw.devtool.feature.network.QrScanScreen` and inside `entryProvider { }`:

```kotlin
            entry<QrScanKey> { QrScanScreen() }
```

- [ ] **Step 3: Build and manually verify**

```bash
./gradlew assembleDebug
```

Run on a physical device (camera doesn't work reliably on most emulators), tap "QR 스캔", grant camera permission, point at the QR code generated in Task 8, confirm "스캔 결과: ..." shows the original text.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/network/QrScanScreen.kt app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt
git commit -m "Add QR code scan screen"
```

---

### Task 10: USB debugging toggle (permission helper + repository + ViewModel + tests) + screen

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/SecureSettingsPermission.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/AdbSettingsRepository.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/UsbDebuggingViewModel.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/UsbDebuggingScreen.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/devoptions/AdbSettingsRepositoryTest.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/devoptions/UsbDebuggingViewModelTest.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt`

**Interfaces:**
- Produces: `object SecureSettingsPermission { fun isGranted(context: Context): Boolean; fun grantCommand(context: Context): String }`
- Produces: `interface AdbSettingsRepository { fun isUsbDebuggingEnabled(): Boolean; fun setUsbDebuggingEnabled(enabled: Boolean): Boolean; fun isWirelessDebuggingSupported(): Boolean; fun isWirelessDebuggingEnabled(): Boolean; fun setWirelessDebuggingEnabled(enabled: Boolean): Boolean }` and `class AndroidAdbSettingsRepository(contentResolver: ContentResolver) : AdbSettingsRepository` — Task 11 also consumes this repository's wireless members
- Produces: `class UsbDebuggingViewModel(repository: AdbSettingsRepository, hasPermission: () -> Boolean) : ViewModel()` exposing `state: StateFlow<UsbDebuggingUiState>`

- [ ] **Step 1: Write `SecureSettingsPermission.kt`**

```kotlin
package com.touktw.devtool.feature.devoptions

import android.content.Context
import android.content.pm.PackageManager

object SecureSettingsPermission {
    private const val PERMISSION = "android.permission.WRITE_SECURE_SETTINGS"

    fun isGranted(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun grantCommand(context: Context): String =
        "adb shell pm grant ${context.packageName} $PERMISSION"
}
```

- [ ] **Step 2: Write the failing repository test**

`Settings.Global` exposes only static methods, so MockK's static mocking (`mockkStatic`) is used to intercept them.

`app/src/test/java/com/touktw/devtool/feature/devoptions/AdbSettingsRepositoryTest.kt`:

```kotlin
package com.touktw.devtool.feature.devoptions

import android.content.ContentResolver
import android.provider.Settings
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class AdbSettingsRepositoryTest {

    private val contentResolver = mockk<ContentResolver>()

    @BeforeEach
    fun setUp() {
        mockkStatic(Settings.Global::class)
    }

    @AfterEach
    fun tearDown() {
        unmockkStatic(Settings.Global::class)
    }

    @Test
    fun `reports usb debugging enabled when ADB_ENABLED is 1`() {
        every { Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) } returns 1

        assertTrue(AndroidAdbSettingsRepository(contentResolver).isUsbDebuggingEnabled())
    }

    @Test
    fun `setUsbDebuggingEnabled writes through Settings Global`() {
        every { Settings.Global.putInt(contentResolver, Settings.Global.ADB_ENABLED, 1) } returns true

        assertTrue(AndroidAdbSettingsRepository(contentResolver).setUsbDebuggingEnabled(true))
    }

    @Test
    fun `setUsbDebuggingEnabled returns false when the write throws`() {
        every { Settings.Global.putInt(contentResolver, Settings.Global.ADB_ENABLED, 1) } throws SecurityException()

        assertTrue(!AndroidAdbSettingsRepository(contentResolver).setUsbDebuggingEnabled(true))
    }
}
```

- [ ] **Step 3: Run tests to verify they fail**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.devoptions.AdbSettingsRepositoryTest"
```

Expected: FAIL — `AndroidAdbSettingsRepository` unresolved.

- [ ] **Step 4: Write `AdbSettingsRepository.kt`**

```kotlin
package com.touktw.devtool.feature.devoptions

import android.content.ContentResolver
import android.os.Build
import android.provider.Settings

private const val WIRELESS_DEBUGGING_KEY = "adb_wifi_enabled"

interface AdbSettingsRepository {
    fun isUsbDebuggingEnabled(): Boolean
    fun setUsbDebuggingEnabled(enabled: Boolean): Boolean
    fun isWirelessDebuggingSupported(): Boolean
    fun isWirelessDebuggingEnabled(): Boolean
    fun setWirelessDebuggingEnabled(enabled: Boolean): Boolean
}

class AndroidAdbSettingsRepository(private val contentResolver: ContentResolver) : AdbSettingsRepository {

    override fun isUsbDebuggingEnabled(): Boolean =
        Settings.Global.getInt(contentResolver, Settings.Global.ADB_ENABLED, 0) == 1

    override fun setUsbDebuggingEnabled(enabled: Boolean): Boolean = runCatching {
        Settings.Global.putInt(contentResolver, Settings.Global.ADB_ENABLED, if (enabled) 1 else 0)
    }.getOrDefault(false)

    override fun isWirelessDebuggingSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    override fun isWirelessDebuggingEnabled(): Boolean =
        Settings.Global.getInt(contentResolver, WIRELESS_DEBUGGING_KEY, 0) == 1

    override fun setWirelessDebuggingEnabled(enabled: Boolean): Boolean = runCatching {
        Settings.Global.putInt(contentResolver, WIRELESS_DEBUGGING_KEY, if (enabled) 1 else 0)
    }.getOrDefault(false)
}
```

`Settings.Global.putInt` returns `Boolean` on current Android SDK stubs; wrapping in `runCatching { }.getOrDefault(false)` additionally protects against `SecurityException` if permission was revoked between the check and the write.

- [ ] **Step 5: Run repository tests to verify they pass**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.devoptions.AdbSettingsRepositoryTest"
```

Expected: PASS.

- [ ] **Step 6: Write the failing ViewModel test**

`app/src/test/java/com/touktw/devtool/feature/devoptions/UsbDebuggingViewModelTest.kt`:

```kotlin
package com.touktw.devtool.feature.devoptions

import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UsbDebuggingViewModelTest {

    @Test
    fun `reflects disabled toggle and no permission when permission is not granted`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        val viewModel = UsbDebuggingViewModel(repository, hasPermission = { false })

        assertFalse(viewModel.state.value.hasPermission)
        assertFalse(viewModel.state.value.isEnabled)
    }

    @Test
    fun `loads current enabled state when permission is granted`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isUsbDebuggingEnabled() } returns true
        }

        val viewModel = UsbDebuggingViewModel(repository, hasPermission = { true })

        assertTrue(viewModel.state.value.hasPermission)
        assertTrue(viewModel.state.value.isEnabled)
    }

    @Test
    fun `toggle is a no-op without permission`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)
        val viewModel = UsbDebuggingViewModel(repository, hasPermission = { false })

        viewModel.toggle(true)

        verify(exactly = 0) { repository.setUsbDebuggingEnabled(any()) }
    }

    @Test
    fun `toggle writes through repository and updates state when permission is granted`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isUsbDebuggingEnabled() } returns false
            every { setUsbDebuggingEnabled(true) } returns true
        }
        val viewModel = UsbDebuggingViewModel(repository, hasPermission = { true })

        viewModel.toggle(true)

        assertTrue(viewModel.state.value.isEnabled)
        verify { repository.setUsbDebuggingEnabled(true) }
    }
}
```

- [ ] **Step 7: Run tests to verify they fail**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.devoptions.UsbDebuggingViewModelTest"
```

Expected: FAIL — `UsbDebuggingViewModel` unresolved.

- [ ] **Step 8: Write `UsbDebuggingViewModel.kt`**

```kotlin
package com.touktw.devtool.feature.devoptions

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UsbDebuggingUiState(
    val hasPermission: Boolean = false,
    val isEnabled: Boolean = false,
)

class UsbDebuggingViewModel(
    private val repository: AdbSettingsRepository,
    private val hasPermission: () -> Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(UsbDebuggingUiState())
    val state: StateFlow<UsbDebuggingUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val granted = hasPermission()
        _state.value = UsbDebuggingUiState(
            hasPermission = granted,
            isEnabled = if (granted) repository.isUsbDebuggingEnabled() else false,
        )
    }

    fun toggle(enabled: Boolean) {
        if (!_state.value.hasPermission) return
        if (repository.setUsbDebuggingEnabled(enabled)) {
            _state.value = _state.value.copy(isEnabled = enabled)
        }
    }
}
```

- [ ] **Step 9: Run tests to verify they pass**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.devoptions.UsbDebuggingViewModelTest"
```

Expected: PASS, all 4 tests green.

- [ ] **Step 10: Write `UsbDebuggingScreen.kt`**

```kotlin
package com.touktw.devtool.feature.devoptions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Row
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel

@Composable
fun UsbDebuggingScreen(viewModel: UsbDebuggingViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    Column(modifier = Modifier.padding(16.dp)) {
        Text("USB 디버깅")
        if (state.hasPermission) {
            Row {
                Text("활성화")
                Switch(checked = state.isEnabled, onCheckedChange = { viewModel.toggle(it) })
            }
        } else {
            val command = SecureSettingsPermission.grantCommand(context)
            Text("권한이 없습니다. PC에서 아래 명령어를 실행한 뒤 새로고침하세요:")
            Text(command)
            Button(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("adb grant command", command))
            }) { Text("명령어 복사") }
            Button(onClick = { viewModel.refresh() }) { Text("새로고침") }
        }
    }
}
```

- [ ] **Step 11: Register Koin bindings**

In `AppModule.kt`, add import `android.content.ContentResolver` and:

```kotlin
    single<AdbSettingsRepository> { AndroidAdbSettingsRepository(androidContext().contentResolver) }
    viewModel { UsbDebuggingViewModel(get(), hasPermission = { SecureSettingsPermission.isGranted(androidContext()) }) }
```

Note: `UsbDebuggingScreen` is embedded inside the combined `DevOptionsScreen` (Task 12), not routed directly — no `Navigation.kt` change in this task.

- [ ] **Step 12: Build**

```bash
./gradlew assembleDebug
```

Expected: `BUILD SUCCESSFUL` (screen isn't reachable from the UI yet — that's Task 12).

- [ ] **Step 13: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/devoptions/SecureSettingsPermission.kt app/src/main/java/com/touktw/devtool/feature/devoptions/AdbSettingsRepository.kt app/src/main/java/com/touktw/devtool/feature/devoptions/UsbDebuggingViewModel.kt app/src/main/java/com/touktw/devtool/feature/devoptions/UsbDebuggingScreen.kt app/src/test/java/com/touktw/devtool/feature/devoptions/AdbSettingsRepositoryTest.kt app/src/test/java/com/touktw/devtool/feature/devoptions/UsbDebuggingViewModelTest.kt app/src/main/java/com/touktw/devtool/core/di/AppModule.kt
git commit -m "Add USB debugging toggle with tested repository and ViewModel"
```

---

### Task 11: Wireless debugging toggle (ViewModel + tests) + screen

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/WirelessDebuggingViewModel.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/WirelessDebuggingScreen.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/devoptions/WirelessDebuggingViewModelTest.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/di/AppModule.kt`

**Interfaces:**
- Consumes: `AdbSettingsRepository`, `SecureSettingsPermission` from Task 10
- Produces: `class WirelessDebuggingViewModel(repository: AdbSettingsRepository, hasPermission: () -> Boolean) : ViewModel()` exposing `state: StateFlow<WirelessDebuggingUiState>`

- [ ] **Step 1: Write the failing ViewModel test**

`app/src/test/java/com/touktw/devtool/feature/devoptions/WirelessDebuggingViewModelTest.kt`:

```kotlin
package com.touktw.devtool.feature.devoptions

import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WirelessDebuggingViewModelTest {

    @Test
    fun `hides toggle when OS does not support wireless debugging`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isWirelessDebuggingSupported() } returns false
        }

        val viewModel = WirelessDebuggingViewModel(repository, hasPermission = { true })

        assertFalse(viewModel.state.value.isSupported)
    }

    @Test
    fun `loads current enabled state when supported and permission granted`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isWirelessDebuggingSupported() } returns true
            every { isWirelessDebuggingEnabled() } returns true
        }

        val viewModel = WirelessDebuggingViewModel(repository, hasPermission = { true })

        assertTrue(viewModel.state.value.isSupported)
        assertTrue(viewModel.state.value.hasPermission)
        assertTrue(viewModel.state.value.isEnabled)
    }

    @Test
    fun `toggle is a no-op without permission`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true) {
            every { isWirelessDebuggingSupported() } returns true
        }
        val viewModel = WirelessDebuggingViewModel(repository, hasPermission = { false })

        viewModel.toggle(true)

        assertFalse(viewModel.state.value.isEnabled)
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.devoptions.WirelessDebuggingViewModelTest"
```

Expected: FAIL — `WirelessDebuggingViewModel` unresolved.

- [ ] **Step 3: Write `WirelessDebuggingViewModel.kt`**

```kotlin
package com.touktw.devtool.feature.devoptions

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WirelessDebuggingUiState(
    val isSupported: Boolean = false,
    val hasPermission: Boolean = false,
    val isEnabled: Boolean = false,
)

class WirelessDebuggingViewModel(
    private val repository: AdbSettingsRepository,
    private val hasPermission: () -> Boolean,
) : ViewModel() {

    private val _state = MutableStateFlow(WirelessDebuggingUiState())
    val state: StateFlow<WirelessDebuggingUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        val supported = repository.isWirelessDebuggingSupported()
        val granted = supported && hasPermission()
        _state.value = WirelessDebuggingUiState(
            isSupported = supported,
            hasPermission = granted,
            isEnabled = if (granted) repository.isWirelessDebuggingEnabled() else false,
        )
    }

    fun toggle(enabled: Boolean) {
        if (!_state.value.hasPermission) return
        if (repository.setWirelessDebuggingEnabled(enabled)) {
            _state.value = _state.value.copy(isEnabled = enabled)
        }
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

```bash
./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.devoptions.WirelessDebuggingViewModelTest"
```

Expected: PASS, all 3 tests green.

- [ ] **Step 5: Write `WirelessDebuggingScreen.kt`**

```kotlin
package com.touktw.devtool.feature.devoptions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Row
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel

@Composable
fun WirelessDebuggingScreen(viewModel: WirelessDebuggingViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    if (!state.isSupported) return

    Column(modifier = Modifier.padding(16.dp)) {
        Text("무선 디버깅")
        if (state.hasPermission) {
            Row {
                Text("활성화")
                Switch(checked = state.isEnabled, onCheckedChange = { viewModel.toggle(it) })
            }
            Text("일부 제조사 기기에서는 동작하지 않을 수 있습니다.")
        } else {
            Text("USB 디버깅과 동일한 adb 권한이 필요합니다. 위 안내를 먼저 따라주세요.")
        }
    }
}
```

- [ ] **Step 6: Register Koin binding**

In `AppModule.kt`, add:

```kotlin
    viewModel { WirelessDebuggingViewModel(get(), hasPermission = { SecureSettingsPermission.isGranted(androidContext()) }) }
```

- [ ] **Step 7: Build**

```bash
./gradlew assembleDebug
```

Expected: `BUILD SUCCESSFUL` (screen isn't reachable from the UI yet — that's Task 12).

- [ ] **Step 8: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/devoptions/WirelessDebuggingViewModel.kt app/src/main/java/com/touktw/devtool/feature/devoptions/WirelessDebuggingScreen.kt app/src/test/java/com/touktw/devtool/feature/devoptions/WirelessDebuggingViewModelTest.kt app/src/main/java/com/touktw/devtool/core/di/AppModule.kt
git commit -m "Add wireless debugging toggle with tested ViewModel"
```

---

### Task 12: Dev options entry screen + final wiring

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/DevOptionsScreen.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`

**Interfaces:**
- Consumes: `UsbDebuggingScreen` (Task 10), `WirelessDebuggingScreen` (Task 11), `DevOptionsKey` (Task 2's `Navigation.kt`)

This is the last task — after it, every card on the home grid (built in Task 2) leads to a working screen.

- [ ] **Step 1: Write `DevOptionsScreen.kt`**

```kotlin
package com.touktw.devtool.feature.devoptions

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Divider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun DevOptionsScreen() {
    val context = LocalContext.current

    Scaffold(
        topBar = { TopAppBar(title = { Text("개발자 옵션") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Button(onClick = {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            }) { Text("개발자 옵션 화면 열기") }

            Divider(modifier = Modifier.padding(vertical = 16.dp))
            UsbDebuggingScreen()

            Divider(modifier = Modifier.padding(vertical = 16.dp))
            WirelessDebuggingScreen()
        }
    }
}
```

- [ ] **Step 2: Wire the entry**

In `Navigation.kt`, add import `com.touktw.devtool.feature.devoptions.DevOptionsScreen` and inside `entryProvider { }`:

```kotlin
            entry<DevOptionsKey> { DevOptionsScreen() }
```

- [ ] **Step 3: Full-app manual verification**

```bash
./gradlew assembleDebug installDebug
```

On device: from the home grid, open every one of the 6 cards in turn (인코딩/변환 도구 was removed from the home grid after Task 4 by product decision — its code/NavKey/entry are still present and reachable if re-added later, just not on the grid). Confirm:
- 기기 정보 → real values
- 설치된 앱 → list + detail work
- 네트워크 상태 → real values, refresh works
- QR 생성 → scannable QR
- QR 스캔 → reads back a generated QR
- 개발자 옵션 → "개발자 옵션 화면 열기" opens system settings; without adb-granted permission, both toggles show the adb command; after running `adb shell pm grant com.touktw.devtool android.permission.WRITE_SECURE_SETTINGS` and tapping "새로고침", both switches become interactive and actually toggle the system settings (verify USB debugging state in system Developer Options screen before/after)

- [ ] **Step 4: Run the full unit test suite**

```bash
./gradlew testDebugUnitTest
```

Expected: `BUILD SUCCESSFUL`, all tests across every task pass together.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/touktw/devtool/feature/devoptions/DevOptionsScreen.kt app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt
git commit -m "Wire dev options entry screen; all home tools now reachable"
```
