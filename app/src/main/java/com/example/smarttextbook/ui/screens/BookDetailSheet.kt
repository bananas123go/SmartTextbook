package com.example.smarttextbook.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smarttextbook.data.Textbook
import com.example.smarttextbook.download.DownloadManager
import com.example.smarttextbook.ui.components.BookCover
import com.example.smarttextbook.util.Files

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookDetailSheet(
    book: Textbook,
    task: DownloadManager.Task?,
    onDismiss: () -> Unit,
    onDownload: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onOpen: () -> Unit,
    onRead: () -> Unit,
    onOpenExternal: () -> Unit,
    onShare: () -> Unit,
    onExport: () -> Unit,
    onRemove: () -> Unit,
    onOnline: () -> Unit,
    onLogin: () -> Unit,
    loggedIn: Boolean
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 32.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                BookCover(
                    book = book,
                    modifier = Modifier
                        .width(104.dp)
                        .aspectRatio(0.74f)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = book.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = book.meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${book.stage} · ${book.subject} · ${Files.formatSize(book.size)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(20.dp))

            if (task == null) {
                Button(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                    Text("下载 PDF")
                }
            } else when (task.status) {
                DownloadManager.Status.QUEUED, DownloadManager.Status.RESOLVING -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "正在准备下载…",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onPause) { Text("取消") }
                    }
                }

                DownloadManager.Status.RUNNING -> {
                    val percent = (task.progress * 100f).toInt()
                    Text(
                        text = "$percent% · ${Files.formatSize(task.done)} / ${Files.formatSize(task.total)}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    LinearProgressIndicator(
                        progress = task.progress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (task.speed > 0L) "${Files.formatSize(task.speed)}/s" else "下载中…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onPause) { Text("暂停") }
                    }
                }

                DownloadManager.Status.PAUSED -> {
                    Text(
                        text = "已暂停 · 已下载 ${Files.formatSize(task.done)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onResume, modifier = Modifier.weight(1f)) {
                            Text("继续下载")
                        }
                        OutlinedButton(onClick = onRemove, modifier = Modifier.weight(1f)) {
                            Text("删除")
                        }
                    }
                }

                DownloadManager.Status.FAILED -> {
                    Text(
                        text = task.error ?: "下载失败",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onDownload, modifier = Modifier.weight(1f)) {
                            Text("重试下载")
                        }
                        if (!loggedIn) {
                            OutlinedButton(onClick = onLogin, modifier = Modifier.weight(1f)) {
                                Text("登录")
                            }
                        }
                    }
                    if (loggedIn) {
                        TextButton(onClick = onLogin) { Text("登录过期了？刷新登录凭据") }
                    }
                }

                DownloadManager.Status.DONE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(onClick = onRead, modifier = Modifier.weight(1f)) {
                            Text("阅读")
                        }
                        OutlinedButton(onClick = onExport, modifier = Modifier.weight(1f)) {
                            Text("另存为")
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "已下载 ${Files.formatSize(task.total)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onShare) { Text("分享") }
                        TextButton(onClick = onOpenExternal) { Text("外部打开") }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = onRemove) { Text("删除") }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            FilledTonalButton(onClick = onOnline, modifier = Modifier.fillMaxWidth()) {
                Text("在线阅读（平台网页）")
            }

            Spacer(Modifier.height(16.dp))
            Text(
                text = "教材资源来自国家中小学智慧教育平台，仅供个人学习使用。部分教材未开放直链下载，可通过「在线阅读」查看。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
