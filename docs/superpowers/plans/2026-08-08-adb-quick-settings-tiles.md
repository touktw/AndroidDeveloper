# ADB 디버깅 Quick Settings 타일 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** USB 디버깅 / 무선 디버깅 / 둘 다 한번에 켜고 끄는 3개의 Android Quick Settings 타일을 추가하고, 이후 타일을 더 추가하기 쉬운 구조로 만든다.

**Architecture:** 정책(`AdbTileSpec` — 무엇을 켜고 끌지, 순수 Kotlin, 유닛 테스트 가능)과 Android 프레임워크 연동(`BaseAdbTileService` — 권한 체크, 코루틴, 타일 상태 갱신)을 분리한다. 3개의 concrete `TileService`는 각각 자신의 `AdbTileSpec`만 지정하는 얇은 서브클래스다.

**Tech Stack:** Kotlin, `android.service.quicksettings.TileService`, Koin(`KoinComponent`/`by inject()`), JUnit5 + MockK, 기존 `AdbSettingsRepository`/`SecureSettingsPermission` 재사용.

## Global Constraints

- minSdk 26 / targetSdk 35 / compileSdk 37 (현재 `app/build.gradle.kts` 기준)
- `startActivityAndCollapse(Intent)`는 API 34에서 deprecated — `Build.VERSION.SDK_INT >= 34`에서는 `PendingIntent` 오버로드 사용
- 테스트는 JUnit5(`de.mannodermaus.android-junit5`) + MockK, `TileService` 자체는 Robolectric/계측 테스트가 필요해 MVP 범위 밖(CLAUDE.md 컨벤션)
- 커밋 메시지는 한글로만 작성, Co-Authored-By 트레일러 추가 금지
- 관련 스펙: `docs/superpowers/specs/2026-08-08-adb-quick-settings-tiles-design.md`
- 관련 이슈: [#17](https://github.com/touktw/AndroidDeveloper/issues/17)

---

### Task 1: `AdbTileSpec` 인터페이스 + 3개 구현체

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/tile/AdbTileSpec.kt`
- Test: `app/src/test/java/com/touktw/devtool/feature/devoptions/tile/AdbTileSpecTest.kt`

**Interfaces:**
- Consumes: `com.touktw.devtool.feature.devoptions.AdbSettingsRepository` — 기존 인터페이스, 메서드: `isUsbDebuggingEnabled(): Boolean`, `setUsbDebuggingEnabled(enabled: Boolean): Boolean`, `isWirelessDebuggingSupported(): Boolean`, `isWirelessDebuggingEnabled(): Boolean`, `setWirelessDebuggingEnabled(enabled: Boolean): Boolean`
- Produces: `AdbTileSpec` 인터페이스(`label: String`, `isActive(repository): Boolean`, `setActive(repository, active: Boolean)`, `isAvailable(repository): Boolean`)와 object `UsbDebuggingTileSpec`, `WirelessDebuggingTileSpec`, `AllDebuggingTileSpec` — Task 4에서 각 `TileService`가 이 object들을 참조한다.

- [ ] **Step 1: 실패하는 테스트 작성**

`app/src/test/java/com/touktw/devtool/feature/devoptions/tile/AdbTileSpecTest.kt` 생성:

```kotlin
package com.touktw.devtool.feature.devoptions.tile

import com.touktw.devtool.feature.devoptions.AdbSettingsRepository
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AdbTileSpecTest {

    @Test
    fun `UsbDebuggingTileSpec isActive delegates to isUsbDebuggingEnabled`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isUsbDebuggingEnabled() } returns true
        }

        assertTrue(UsbDebuggingTileSpec.isActive(repository))
    }

    @Test
    fun `UsbDebuggingTileSpec setActive writes through setUsbDebuggingEnabled`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        UsbDebuggingTileSpec.setActive(repository, true)

        verify { repository.setUsbDebuggingEnabled(true) }
    }

    @Test
    fun `UsbDebuggingTileSpec is always available`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        assertTrue(UsbDebuggingTileSpec.isAvailable(repository))
    }

    @Test
    fun `WirelessDebuggingTileSpec isActive delegates to isWirelessDebuggingEnabled`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isWirelessDebuggingEnabled() } returns true
        }

        assertTrue(WirelessDebuggingTileSpec.isActive(repository))
    }

    @Test
    fun `WirelessDebuggingTileSpec setActive writes through setWirelessDebuggingEnabled`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        WirelessDebuggingTileSpec.setActive(repository, false)

        verify { repository.setWirelessDebuggingEnabled(false) }
    }

    @Test
    fun `WirelessDebuggingTileSpec isAvailable delegates to isWirelessDebuggingSupported`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isWirelessDebuggingSupported() } returns false
        }

        assertFalse(WirelessDebuggingTileSpec.isAvailable(repository))
    }

    @Test
    fun `AllDebuggingTileSpec isActive is true only when both usb and wireless are enabled`() {
        val bothOn = mockk<AdbSettingsRepository> {
            every { isUsbDebuggingEnabled() } returns true
            every { isWirelessDebuggingEnabled() } returns true
        }
        assertTrue(AllDebuggingTileSpec.isActive(bothOn))

        val usbOnly = mockk<AdbSettingsRepository> {
            every { isUsbDebuggingEnabled() } returns true
            every { isWirelessDebuggingEnabled() } returns false
        }
        assertFalse(AllDebuggingTileSpec.isActive(usbOnly))

        val neitherOn = mockk<AdbSettingsRepository> {
            every { isUsbDebuggingEnabled() } returns false
            every { isWirelessDebuggingEnabled() } returns false
        }
        assertFalse(AllDebuggingTileSpec.isActive(neitherOn))
    }

    @Test
    fun `AllDebuggingTileSpec setActive true turns both usb and wireless on`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        AllDebuggingTileSpec.setActive(repository, true)

        verify { repository.setUsbDebuggingEnabled(true) }
        verify { repository.setWirelessDebuggingEnabled(true) }
    }

    @Test
    fun `AllDebuggingTileSpec setActive false turns both usb and wireless off`() {
        val repository = mockk<AdbSettingsRepository>(relaxed = true)

        AllDebuggingTileSpec.setActive(repository, false)

        verify { repository.setUsbDebuggingEnabled(false) }
        verify { repository.setWirelessDebuggingEnabled(false) }
    }

    @Test
    fun `AllDebuggingTileSpec isAvailable delegates to isWirelessDebuggingSupported`() {
        val repository = mockk<AdbSettingsRepository> {
            every { isWirelessDebuggingSupported() } returns true
        }

        assertTrue(AllDebuggingTileSpec.isAvailable(repository))
    }
}
```

- [ ] **Step 2: 테스트 실패 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.devoptions.tile.AdbTileSpecTest"`
Expected: FAIL (컴파일 에러 — `AdbTileSpec`, `UsbDebuggingTileSpec` 등이 아직 없음)

- [ ] **Step 3: 최소 구현 작성**

`app/src/main/java/com/touktw/devtool/feature/devoptions/tile/AdbTileSpec.kt` 생성:

```kotlin
package com.touktw.devtool.feature.devoptions.tile

import com.touktw.devtool.feature.devoptions.AdbSettingsRepository

interface AdbTileSpec {
    val label: String
    fun isActive(repository: AdbSettingsRepository): Boolean
    fun setActive(repository: AdbSettingsRepository, active: Boolean)
    fun isAvailable(repository: AdbSettingsRepository): Boolean = true
}

object UsbDebuggingTileSpec : AdbTileSpec {
    override val label: String = "USB 디버깅"

    override fun isActive(repository: AdbSettingsRepository): Boolean =
        repository.isUsbDebuggingEnabled()

    override fun setActive(repository: AdbSettingsRepository, active: Boolean) {
        repository.setUsbDebuggingEnabled(active)
    }
}

object WirelessDebuggingTileSpec : AdbTileSpec {
    override val label: String = "무선 디버깅"

    override fun isActive(repository: AdbSettingsRepository): Boolean =
        repository.isWirelessDebuggingEnabled()

    override fun setActive(repository: AdbSettingsRepository, active: Boolean) {
        repository.setWirelessDebuggingEnabled(active)
    }

    override fun isAvailable(repository: AdbSettingsRepository): Boolean =
        repository.isWirelessDebuggingSupported()
}

object AllDebuggingTileSpec : AdbTileSpec {
    override val label: String = "디버깅 켜기/끄기"

    override fun isActive(repository: AdbSettingsRepository): Boolean =
        repository.isUsbDebuggingEnabled() && repository.isWirelessDebuggingEnabled()

    override fun setActive(repository: AdbSettingsRepository, active: Boolean) {
        repository.setUsbDebuggingEnabled(active)
        repository.setWirelessDebuggingEnabled(active)
    }

    override fun isAvailable(repository: AdbSettingsRepository): Boolean =
        repository.isWirelessDebuggingSupported()
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `./gradlew testDebugUnitTest --tests "com.touktw.devtool.feature.devoptions.tile.AdbTileSpecTest"`
Expected: PASS (10개 테스트 전부)

- [ ] **Step 5: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/devoptions/tile/AdbTileSpec.kt app/src/test/java/com/touktw/devtool/feature/devoptions/tile/AdbTileSpecTest.kt
git commit -m "AdbTileSpec 인터페이스와 USB/무선/통합 타일 정책 구현 추가"
```

---

### Task 2: MainActivity/Navigation — 알림바에서 개발자 옵션 화면으로 바로 이동

**Files:**
- Modify: `app/src/main/java/com/touktw/devtool/MainActivity.kt`
- Modify: `app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`

**Interfaces:**
- Consumes: `com.touktw.devtool.core.ui.DevOptionsKey`, `HomeKey`(둘 다 기존 `Navigation.kt`에 이미 존재)
- Produces: `MainActivity.EXTRA_OPEN_DEV_OPTIONS: String`(companion object 상수, Task 3의 `BaseAdbTileService.openAppToDevOptions()`가 참조), `DevToolNavDisplay(startDestination: NavKey = HomeKey)` — 기존 `NavKey` 타입 하나만 추가 파라미터로 받음, 기존 호출부(`setContent { DevToolNavDisplay() }`)는 그대로 동작.

- [ ] **Step 1: `Navigation.kt`에 `startDestination` 파라미터 추가**

`app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt`에서 `DevToolNavDisplay` 함수 시그니처와 첫 줄을 수정:

```kotlin
@Composable
fun DevToolNavDisplay(startDestination: NavKey = HomeKey) {
    val backStack = rememberNavBackStack(startDestination)
```

(기존에는 `fun DevToolNavDisplay() { val backStack = rememberNavBackStack(HomeKey)` 였음)

- [ ] **Step 2: `MainActivity.kt`에서 인텐트 extra로 시작 화면 결정**

`app/src/main/java/com/touktw/devtool/MainActivity.kt` 전체를 다음으로 교체:

```kotlin
package com.touktw.devtool

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.touktw.devtool.core.ui.DevOptionsKey
import com.touktw.devtool.core.ui.DevToolNavDisplay
import com.touktw.devtool.core.ui.DevToolTheme
import com.touktw.devtool.core.ui.HomeKey

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_DEV_OPTIONS = "open_dev_options"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val startDestination = startDestinationFor(intent)
        setContent {
            DevToolTheme {
                DevToolNavDisplay(startDestination = startDestination)
            }
        }
    }

    private fun startDestinationFor(intent: Intent?) =
        if (intent?.getBooleanExtra(EXTRA_OPEN_DEV_OPTIONS, false) == true) DevOptionsKey else HomeKey
}
```

- [ ] **Step 3: 빌드 확인**

Run: `./gradlew compileDebugKotlin`
Expected: PASS

- [ ] **Step 4: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/MainActivity.kt app/src/main/java/com/touktw/devtool/core/ui/Navigation.kt
git commit -m "Quick Settings 타일에서 개발자 옵션 화면으로 바로 이동하는 딥링크 지원"
```

---

### Task 3: `BaseAdbTileService` — TileService 프레임워크 연동

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/tile/BaseAdbTileService.kt`

**Interfaces:**
- Consumes: `AdbTileSpec`(Task 1), `com.touktw.devtool.feature.devoptions.SecureSettingsPermission.isGranted(context): Boolean`, `com.touktw.devtool.feature.devoptions.AdbSettingsRepository`(Koin `single`로 이미 등록됨), `com.touktw.devtool.MainActivity.EXTRA_OPEN_DEV_OPTIONS`(Task 2에서 생성됨)
- Produces: `abstract class BaseAdbTileService : TileService(), KoinComponent { abstract val spec: AdbTileSpec }` — Task 4의 3개 concrete 서브클래스가 상속한다.

이 클래스는 Android 프레임워크(`TileService`)에 강하게 결합되어 있어 Robolectric 없이는 유닛 테스트할 수 없다(Global Constraints 참고). 대신 Task 4에서 만든 concrete 서브클래스를 실기기에 설치해 Task 5에서 수동 검증한다.

- [ ] **Step 1: 구현 작성**

`app/src/main/java/com/touktw/devtool/feature/devoptions/tile/BaseAdbTileService.kt` 생성:

```kotlin
package com.touktw.devtool.feature.devoptions.tile

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.touktw.devtool.MainActivity
import com.touktw.devtool.feature.devoptions.AdbSettingsRepository
import com.touktw.devtool.feature.devoptions.SecureSettingsPermission
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

abstract class BaseAdbTileService : TileService(), KoinComponent {

    abstract val spec: AdbTileSpec

    private val repository: AdbSettingsRepository by inject()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onStartListening() {
        super.onStartListening()
        serviceScope.launch { refreshTile() }
    }

    override fun onClick() {
        super.onClick()
        if (!SecureSettingsPermission.isGranted(this)) {
            openAppToDevOptions()
            return
        }
        serviceScope.launch {
            val currentlyActive = runCatching { spec.isActive(repository) }.getOrDefault(false)
            runCatching { spec.setActive(repository, !currentlyActive) }
            refreshTile()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    /** IO 디스패처(serviceScope)에서 호출되어야 함. */
    private suspend fun refreshTile() {
        val hasPermission = SecureSettingsPermission.isGranted(this@BaseAdbTileService)
        val available = runCatching { spec.isAvailable(repository) }.getOrDefault(false)
        val active = hasPermission && runCatching { spec.isActive(repository) }.getOrDefault(false)
        withContext(Dispatchers.Main) {
            val tile = qsTile ?: return@withContext
            tile.label = spec.label
            tile.state = when {
                !available -> Tile.STATE_UNAVAILABLE
                active -> Tile.STATE_ACTIVE
                else -> Tile.STATE_INACTIVE
            }
            tile.updateTile()
        }
    }

    private fun openAppToDevOptions() {
        val intent = Intent(this, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_OPEN_DEV_OPTIONS, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (Build.VERSION.SDK_INT >= 34) {
            val pendingIntent = PendingIntent.getActivity(
                this, 0, intent, PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
```

- [ ] **Step 2: 빌드 확인**

Run: `./gradlew compileDebugKotlin`
Expected: PASS

- [ ] **Step 3: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/devoptions/tile/BaseAdbTileService.kt
git commit -m "BaseAdbTileService 추가: 권한 체크, 코루틴, 타일 상태 갱신 공통 처리"
```

---

### Task 4: 3개의 concrete TileService + 아이콘 + 매니페스트 등록

**Files:**
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/tile/UsbDebuggingTileService.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/tile/WirelessDebuggingTileService.kt`
- Create: `app/src/main/java/com/touktw/devtool/feature/devoptions/tile/AllDebuggingTileService.kt`
- Create: `app/src/main/res/drawable/ic_tile_usb.xml`
- Create: `app/src/main/res/drawable/ic_tile_wireless.xml`
- Create: `app/src/main/res/drawable/ic_tile_debug_all.xml`
- Modify: `app/src/main/AndroidManifest.xml`

**Interfaces:**
- Consumes: `BaseAdbTileService`(Task 3), `AdbTileSpec` 구현체 3개(Task 1)
- Produces: 없음 (최종 사용자 대상 산출물 — Quick Settings 패널에 노출되는 타일 3개)

- [ ] **Step 1: concrete TileService 3개 작성**

`app/src/main/java/com/touktw/devtool/feature/devoptions/tile/UsbDebuggingTileService.kt`:

```kotlin
package com.touktw.devtool.feature.devoptions.tile

class UsbDebuggingTileService : BaseAdbTileService() {
    override val spec: AdbTileSpec = UsbDebuggingTileSpec
}
```

`app/src/main/java/com/touktw/devtool/feature/devoptions/tile/WirelessDebuggingTileService.kt`:

```kotlin
package com.touktw.devtool.feature.devoptions.tile

class WirelessDebuggingTileService : BaseAdbTileService() {
    override val spec: AdbTileSpec = WirelessDebuggingTileSpec
}
```

`app/src/main/java/com/touktw/devtool/feature/devoptions/tile/AllDebuggingTileService.kt`:

```kotlin
package com.touktw.devtool.feature.devoptions.tile

class AllDebuggingTileService : BaseAdbTileService() {
    override val spec: AdbTileSpec = AllDebuggingTileSpec
}
```

- [ ] **Step 2: 타일 아이콘 3개 작성**

`app/src/main/res/drawable/ic_tile_usb.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:pathData="M8,4h8v6h-8z"
        android:fillColor="#FF000000"/>
    <path
        android:pathData="M11,10h2v9h-2z"
        android:fillColor="#FF000000"/>
    <path
        android:pathData="M9.5,20.5 a2.5,2.5 0 1,0 5,0 a2.5,2.5 0 1,0 -5,0 z"
        android:fillColor="#FF000000"/>
</vector>
```

`app/src/main/res/drawable/ic_tile_wireless.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:pathData="M10.5,20 a1.5,1.5 0 1,0 3,0 a1.5,1.5 0 1,0 -3,0 z"
        android:fillColor="#FF000000"/>
    <path
        android:pathData="M8,20 A4,4 0 0,1 16,20"
        android:strokeColor="#FF000000"
        android:strokeWidth="2"
        android:strokeLineCap="round"
        android:fillColor="#00000000"/>
    <path
        android:pathData="M5,20 A7,7 0 0,1 19,20"
        android:strokeColor="#FF000000"
        android:strokeWidth="2"
        android:strokeLineCap="round"
        android:fillColor="#00000000"/>
    <path
        android:pathData="M2,20 A10,10 0 0,1 22,20"
        android:strokeColor="#FF000000"
        android:strokeWidth="2"
        android:strokeLineCap="round"
        android:fillColor="#00000000"/>
</vector>
```

`app/src/main/res/drawable/ic_tile_debug_all.xml`:

```xml
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path android:pathData="M10,4 L8,1.5" android:strokeColor="#FF000000" android:strokeWidth="1.5" android:strokeLineCap="round" android:fillColor="#00000000"/>
    <path android:pathData="M14,4 L16,1.5" android:strokeColor="#FF000000" android:strokeWidth="1.5" android:strokeLineCap="round" android:fillColor="#00000000"/>
    <path android:pathData="M9,5 a3,3 0 1,0 6,0 a3,3 0 1,0 -6,0 z" android:fillColor="#FF000000"/>
    <path android:pathData="M6,13 a6,6 0 1,0 12,0 a6,6 0 1,0 -12,0 z" android:fillColor="#FF000000"/>
    <path android:pathData="M6,9 L2,8" android:strokeColor="#FF000000" android:strokeWidth="1.5" android:strokeLineCap="round" android:fillColor="#00000000"/>
    <path android:pathData="M18,9 L22,8" android:strokeColor="#FF000000" android:strokeWidth="1.5" android:strokeLineCap="round" android:fillColor="#00000000"/>
    <path android:pathData="M6,13 L2,13" android:strokeColor="#FF000000" android:strokeWidth="1.5" android:strokeLineCap="round" android:fillColor="#00000000"/>
    <path android:pathData="M18,13 L22,13" android:strokeColor="#FF000000" android:strokeWidth="1.5" android:strokeLineCap="round" android:fillColor="#00000000"/>
    <path android:pathData="M6,17 L2,18" android:strokeColor="#FF000000" android:strokeWidth="1.5" android:strokeLineCap="round" android:fillColor="#00000000"/>
    <path android:pathData="M18,17 L22,18" android:strokeColor="#FF000000" android:strokeWidth="1.5" android:strokeLineCap="round" android:fillColor="#00000000"/>
</vector>
```

- [ ] **Step 3: 매니페스트에 3개 `<service>` 등록**

`app/src/main/AndroidManifest.xml`에서 `<activity>` 블록 바로 다음, `</application>` 앞에 추가:

```xml
        <service
            android:name=".feature.devoptions.tile.UsbDebuggingTileService"
            android:label="USB 디버깅"
            android:icon="@drawable/ic_tile_usb"
            android:permission="android.permission.BIND_QUICK_SETTINGS_TILE"
            android:exported="true">
            <intent-filter>
                <action android:name="android.service.quicksettings.action.QS_TILE" />
            </intent-filter>
        </service>

        <service
            android:name=".feature.devoptions.tile.WirelessDebuggingTileService"
            android:label="무선 디버깅"
            android:icon="@drawable/ic_tile_wireless"
            android:permission="android.permission.BIND_QUICK_SETTINGS_TILE"
            android:exported="true">
            <intent-filter>
                <action android:name="android.service.quicksettings.action.QS_TILE" />
            </intent-filter>
        </service>

        <service
            android:name=".feature.devoptions.tile.AllDebuggingTileService"
            android:label="디버깅 켜기/끄기"
            android:icon="@drawable/ic_tile_debug_all"
            android:permission="android.permission.BIND_QUICK_SETTINGS_TILE"
            android:exported="true">
            <intent-filter>
                <action android:name="android.service.quicksettings.action.QS_TILE" />
            </intent-filter>
        </service>
```

- [ ] **Step 4: 빌드 확인**

Run: `./gradlew assembleDebug`
Expected: `BUILD SUCCESSFUL`

- [ ] **Step 5: 전체 유닛 테스트 회귀 확인**

Run: `./gradlew testDebugUnitTest`
Expected: `BUILD SUCCESSFUL` (기존 테스트 전부 포함, Task 1의 `AdbTileSpecTest` 포함)

- [ ] **Step 6: 커밋**

```bash
git add app/src/main/java/com/touktw/devtool/feature/devoptions/tile/UsbDebuggingTileService.kt app/src/main/java/com/touktw/devtool/feature/devoptions/tile/WirelessDebuggingTileService.kt app/src/main/java/com/touktw/devtool/feature/devoptions/tile/AllDebuggingTileService.kt app/src/main/res/drawable/ic_tile_usb.xml app/src/main/res/drawable/ic_tile_wireless.xml app/src/main/res/drawable/ic_tile_debug_all.xml app/src/main/AndroidManifest.xml
git commit -m "USB/무선/통합 Quick Settings 타일 3개 추가 (#17)"
```

---

### Task 5: 온디바이스 통합 검증

**Files:** 없음 (수동 검증)

**Interfaces:** 없음

- [ ] **Step 1: 설치**

Run: `./gradlew installDebug`

- [ ] **Step 2: 타일 3개를 Quick Settings 패널에 추가**

기기에서 알림바를 두 번 내려 Quick Settings 패널을 열고 편집(연필 아이콘) 진입 → "USB 디버깅", "무선 디버깅", "디버깅 켜기/끄기" 3개 타일을 찾아 패널로 드래그.

- [ ] **Step 3: 권한 미보유 상태 확인**

`adb shell pm revoke com.touktw.devtool android.permission.WRITE_SECURE_SETTINGS` 실행 후 세 타일 모두 INACTIVE로 보이는지, 탭했을 때 앱이 열리며 개발자 옵션 화면(권한 안내 문구 + adb 명령어)으로 바로 이동하는지 확인.

- [ ] **Step 4: 권한 부여 후 개별 토글 확인**

`adb shell pm grant com.touktw.devtool android.permission.WRITE_SECURE_SETTINGS` 실행 후, USB/무선 타일을 각각 탭해 ACTIVE ↔ INACTIVE로 정상 토글되는지, 앱의 개발자 옵션 화면과 상태가 일치하는지 확인.

- [ ] **Step 5: 통합 타일 동작 확인**

USB만 켜고 무선은 끈 상태에서 "디버깅 켜기/끄기" 타일 탭 → 둘 다 ON이 되는지 확인. 다시 탭 → 둘 다 OFF가 되는지 확인.

- [ ] **Step 6: API 30 미만 시뮬레이션(선택)**

에뮬레이터가 있다면 API 29 이하 이미지에서 설치해 무선/통합 타일이 STATE_UNAVAILABLE로 표시되고 탭이 무시되는지 확인. 실기기만 있다면 이 단계는 코드 리뷰(`isWirelessDebuggingSupported()` 분기)로 대체.

- [ ] **Step 7: 최종 커밋 없음 — 문제 발견 시 해당 Task로 돌아가 수정 후 재검증**
