package com.touktw.devtool.feature.quicklaunch

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import coil3.compose.rememberAsyncImagePainter
import com.touktw.devtool.support.launchApp
import com.touktw.devtool.ui.components.CommonLoading
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickLaunchScreen(viewModel: QuickLaunchViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    Scaffold(
        topBar = { TopAppBar(title = { Text("빠른 실행") }) }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).imePadding()) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                label = { Text("앱 검색") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                Checkbox(
                    checked = state.excludeSystemApps,
                    onCheckedChange = viewModel::onToggleExcludeSystemApps
                )
                Text("시스템 앱 제외")
            }

            if (state.isLoading) {
                CommonLoading()
                return@Column
            }

            LazyColumn {
                items(state.displayedApps, key = { it.packageName }) { app ->
                    ListItem(
                        headlineContent = { Text(app.appName) },
                        supportingContent = { Text("실행 ${app.launchCount}회") },
                        leadingContent = {
                            Icon(
                                painter = rememberAsyncImagePainter(app.icon),
                                contentDescription = null,
                                modifier = Modifier.size(40.dp),
                                tint = Color.Unspecified,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { viewModel.toggleDisableDebugOnLaunch(app.packageName) }) {
                                    Icon(
                                        imageVector = Icons.Filled.Build,
                                        contentDescription = if (app.disableDebugOnLaunch) {
                                            "실행 전 디버깅 끄기 해제"
                                        } else {
                                            "실행 전 USB/무선 디버깅 끄기"
                                        },
                                        tint = if (app.disableDebugOnLaunch) {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                // material-icons-core's Outlined.Star has the exact same path data
                                // as Filled.Star (a genuinely hollow star icon only exists in
                                // material-icons-extended), so the two were visually identical.
                                // Same glyph, different tint instead of pulling in the extended
                                // icon set just for one icon.
                                IconButton(onClick = { viewModel.togglePin(app.packageName) }) {
                                    Icon(
                                        imageVector = Icons.Filled.Star,
                                        contentDescription = if (app.isPinned) "고정 해제" else "상단 고정",
                                        tint = if (app.isPinned) {
                                            Color(0xFFFFC107)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        },
                        modifier = Modifier.clickable {
                            viewModel.prepareLaunch(app.packageName) {
                                context.launchApp(app.packageName)
                                viewModel.recordLaunch(app.packageName)
                            }
                        }
                    )
                }
            }
        }
    }
}
