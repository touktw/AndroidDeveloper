package com.touktw.devtool.feature.librarysearch

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.touktw.devtool.ui.components.CommonContainer
import kotlinx.coroutines.launch
import org.koin.androidx.compose.koinViewModel

// material-icons-core(이 프로젝트가 의존하는 아이콘 모듈)에는 ContentCopy가 없다
// (material-icons-extended에만 포함됨). 전체 확장 아이콘 세트를 새로 의존성에 추가하는
// 대신, 표준 Material "content_copy" 24dp 벡터를 그대로 로컬 ImageVector로 정의해 쓴다.
private val ContentCopyIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Filled.ContentCopy",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(
            "M16 1H4c-1.1 0-2 .9-2 2v14h2V3h12V1zm3 4H8c-1.1 0-2 .9-2 2v14c0 1.1.9 2 2 2h11c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2zm0 16H8V7h11v14z"
        ),
        fill = SolidColor(Color.Black),
    ).build()
}

private fun LibraryEntity.gradleCoordinate(): String = "implementation(\"$groupId:$artifactId:$latestVersion\")"

private fun LibrarySource.label(): String = when (this) {
    LibrarySource.MAVEN_CENTRAL -> "Maven Central"
    LibrarySource.GOOGLE_MAVEN -> "Google Maven"
}

@Composable
fun LibrarySearchScreen(viewModel: LibrarySearchViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    CommonContainer(
        title = "라이브러리 검색",
        viewModel = viewModel,
        snackbarHostState = snackbarHostState,
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = viewModel::updateQuery,
                    label = { Text("라이브러리명 또는 group ID") },
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = viewModel::manualRefresh) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Google Maven 인덱스 새로고침")
                }
            }

            if (state.networkError) {
                Text("네트워크 오류 - 캐시된 결과만 표시 중", modifier = Modifier.padding(vertical = 8.dp))
            }

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(state.results, key = { "${it.source}:${it.groupId}:${it.artifactId}" }) { library ->
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(library.source.label())
                                Text("${library.groupId}:${library.artifactId}")
                                Text(library.latestVersion)
                            }
                            IconButton(onClick = {
                                val clipboard =
                                    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText("gradle dependency", library.gradleCoordinate())
                                )
                                coroutineScope.launch { snackbarHostState.showSnackbar("복사됨") }
                            }) {
                                Icon(ContentCopyIcon, contentDescription = "클립보드 복사")
                            }
                        }
                    }
                }
            }
        }
    }
}
