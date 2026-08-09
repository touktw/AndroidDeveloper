package com.touktw.devtool.feature.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.navigation3.runtime.NavKey
import com.touktw.devtool.core.theme.ThemeController
import com.touktw.devtool.core.theme.ThemeMode
import com.touktw.devtool.core.theme.label
import com.touktw.devtool.core.ui.DeepLinkTesterKey
import com.touktw.devtool.core.ui.DevOptionsKey
import com.touktw.devtool.core.ui.DeviceSpecKey
import com.touktw.devtool.core.ui.InstalledAppsKey
import com.touktw.devtool.core.ui.LibrarySearchKey
import com.touktw.devtool.core.ui.LogcatKey
import com.touktw.devtool.core.ui.QrGenerateKey
import com.touktw.devtool.core.ui.QrScanKey
import com.touktw.devtool.core.ui.QuickLaunchKey
import com.touktw.devtool.core.ui.UpdateInfoKey
import com.touktw.devtool.ui.components.CommonButton
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

data class HomeTool(val id: String, val title: String, val key: NavKey)

// 인코딩/변환 도구(EncodingListKey)는 홈 화면에서 제외 — 코드와 Navigation entry는 보존됨
private val defaultHomeTools = listOf(
    HomeTool("device_info", "기기 정보", DeviceSpecKey),
    HomeTool("installed_apps", "설치된 앱", InstalledAppsKey),
    HomeTool("qr_generate", "QR 생성", QrGenerateKey),
    HomeTool("qr_scan", "QR 스캔", QrScanKey),
    HomeTool("dev_options", "개발자 옵션", DevOptionsKey),
    HomeTool("logcat", "Logcat", LogcatKey),
    HomeTool("quick_launch", "빠른 실행", QuickLaunchKey),
    HomeTool("deeplink_tester", "딥링크 테스터", DeepLinkTesterKey),
    HomeTool("library_search", "라이브러리 검색", LibrarySearchKey),
)

private fun orderedTools(savedIds: List<String>?): List<HomeTool> {
    if (savedIds.isNullOrEmpty()) return defaultHomeTools
    val byId = defaultHomeTools.associateBy { it.id }
    val saved = savedIds.mapNotNull { byId[it] }
    val missing = defaultHomeTools.filter { it.id !in savedIds }
    return saved + missing
}

private fun LazyGridState.itemCenterOrNull(index: Int): Offset? {
    val item = layoutInfo.visibleItemsInfo.find { it.index == index } ?: return null
    return Offset(
        item.offset.x + item.size.width / 2f,
        item.offset.y + item.size.height / 2f,
    )
}

private fun LazyGridState.indexAtPosition(position: Offset): Int? =
    layoutInfo.visibleItemsInfo.find { item ->
        Rect(
            item.offset.x.toFloat(),
            item.offset.y.toFloat(),
            (item.offset.x + item.size.width).toFloat(),
            (item.offset.y + item.size.height).toFloat(),
        ).contains(position)
    }?.index

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel = koinViewModel(),
    navigate: (NavKey) -> Unit,
    orderStore: HomeToolOrderStore = koinInject(),
    themeController: ThemeController = koinInject(),
) {
    val state by viewModel.state.collectAsState()
    var tools by remember { mutableStateOf(orderedTools(orderStore.loadOrder())) }
    val gridState = rememberLazyGridState()
    var draggedIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var themeMenuExpanded by remember { mutableStateOf(false) }
    val themeMode by themeController.themeMode.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Android Developer") },
                actions = {
                    IconButton(onClick = { themeMenuExpanded = true }) {
                        Icon(Icons.Filled.Settings, contentDescription = "테마 설정")
                    }
                    DropdownMenu(
                        expanded = themeMenuExpanded,
                        onDismissRequest = { themeMenuExpanded = false }
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label) },
                                leadingIcon = {
                                    if (mode == themeMode) {
                                        Icon(Icons.Filled.Check, contentDescription = null)
                                    }
                                },
                                onClick = {
                                    themeController.setThemeMode(mode)
                                    themeMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if(state.hasNewVersion) {
                item {
                    CommonButton(text = "업데이트 확인") {
                        navigate(UpdateInfoKey)
                    }
                }
            }
            itemsIndexed(tools, key = { _, tool -> tool.id }) { index, tool ->
                val s = CardDefaults.shape
                val isDragged = index == draggedIndex
                Card(
                    modifier = Modifier
                        .then(if (isDragged) Modifier else Modifier.animateItem())
                        .padding(8.dp)
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer {
                            if (isDragged) {
                                translationX = dragOffset.x
                                translationY = dragOffset.y
                                scaleX = 1.05f
                                scaleY = 1.05f
                                shadowElevation = 12f
                                shape = s
                            }
                        }
                        .pointerInput(tool.id) {
                            // A single gesture detector, not two competing ones: previously
                            // detectTapGestures and detectDragGesturesAfterLongPress ran as two
                            // separate coroutines racing on the same pointer events, and
                            // detectDragGesturesAfterLongPress's internal long-press/slop
                            // handling could mark small finger jitter as consumed, making the
                            // concurrent tap detector miss taps intermittently. Mirroring
                            // detectDragGesturesAfterLongPress's own implementation but adding a
                            // tap branch keeps it to one detector, so a normal tap always fires.
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val longPress = awaitLongPressOrCancellation(down.id)
                                if (longPress != null) {
                                    draggedIndex = tools.indexOfFirst { it.id == tool.id }
                                    dragOffset = Offset.Zero
                                    val completed = drag(longPress.id) { change ->
                                        // Read positionChange() before consume() — a change
                                        // marked consumed reports Offset.Zero from
                                        // positionChange(), which silently zeroed every drag
                                        // delta when consume() ran first.
                                        dragOffset += change.positionChange()
                                        change.consume()
                                        val currentIndex = draggedIndex ?: return@drag
                                        val originCenter =
                                            gridState.itemCenterOrNull(currentIndex) ?: return@drag
                                        val targetIndex =
                                            gridState.indexAtPosition(originCenter + dragOffset)
                                        if (targetIndex != null && targetIndex != currentIndex) {
                                            tools = tools.toMutableList().apply {
                                                add(targetIndex, removeAt(currentIndex))
                                            }
                                            draggedIndex = targetIndex
                                            dragOffset = Offset.Zero
                                        }
                                    }
                                    draggedIndex = null
                                    dragOffset = Offset.Zero
                                    if (completed) {
                                        orderStore.saveOrder(tools.map { it.id })
                                    }
                                } else {
                                    navigate(tool.key)
                                }
                            }
                        }
                ) {
                    Text(text = tool.title, modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}
