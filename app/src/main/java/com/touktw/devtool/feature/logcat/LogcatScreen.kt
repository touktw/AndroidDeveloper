package com.touktw.devtool.feature.logcat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.touktw.devtool.ui.components.AdbPermissionGuide
import com.touktw.devtool.ui.components.CommonButton
import com.touktw.devtool.ui.components.CommonContainer
import org.koin.androidx.compose.koinViewModel

private val LogWarnColor = Color(0xFFFFA000)

@Composable
fun LogcatScreen(viewModel: LogcatViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    CommonContainer(
        title = "Logcat",
        viewModel = viewModel,
    ) {
        if (!state.hasPermission) {
            AdbPermissionGuide(
                command = LogcatPermission.grantCommand(context),
                onClickRefresh = viewModel::refreshPermission,
                modifier = Modifier.padding(16.dp),
            )
            return@CommonContainer
        }

        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    label = { Text("검색") },
                    modifier = Modifier.weight(1f),
                )
                CommonButton(text = "지우기", onClick = viewModel::clear)
            }

            var levelMenuExpanded by remember { mutableStateOf(false) }
            Box(modifier = Modifier.padding(vertical = 8.dp)) {
                CommonButton(
                    text = "최소 레벨: ${state.minLevel}",
                    onClick = { levelMenuExpanded = true },
                )
                DropdownMenu(
                    expanded = levelMenuExpanded,
                    onDismissRequest = { levelMenuExpanded = false },
                ) {
                    LogLevel.entries.forEach { level ->
                        DropdownMenuItem(
                            text = { Text(level.name) },
                            onClick = {
                                viewModel.updateMinLevel(level)
                                levelMenuExpanded = false
                            }
                        )
                    }
                }
            }

            val listState = rememberLazyListState()
            LaunchedEffect(state.displayedLines.size) {
                if (state.displayedLines.isNotEmpty()) {
                    listState.scrollToItem(state.displayedLines.size - 1)
                }
            }

            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                items(state.displayedLines) { line ->
                    Text(
                        text = "${line.timestamp} ${line.tag}: ${line.message}",
                        color = when (line.level) {
                            LogLevel.FATAL, LogLevel.ERROR -> MaterialTheme.colorScheme.error
                            LogLevel.WARN -> LogWarnColor
                            LogLevel.INFO -> MaterialTheme.colorScheme.onSurface
                            LogLevel.DEBUG, LogLevel.VERBOSE -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}
