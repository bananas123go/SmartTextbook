package com.example.smarttextbook.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 内置离线 PDF 阅读器。
 *
 * 手势策略：1x 时把单指拖动让给 Pager（否则翻页会被缩放手势吃掉），
 * 双指捏合放大后，单指改为拖动画面；放大后的拖动与手指 1:1，
 * 不会出现“越大越拖不动”的情况。底部还有进度条和上一页/下一页。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PdfReaderScreen(
    file: File,
    title: String,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit
) {
    BackHandler(onBack = onClose)

    val opened = remember(file.path, file.length()) { openRenderer(file) }
    DisposableEffect(opened) {
        onDispose { opened.renderer?.close() }
    }

    val renderer = opened.renderer
    if (renderer == null) {
        ReaderError(
            message = opened.error ?: "无法读取这个 PDF 文件",
            onClose = onClose,
            onOpenExternal = onOpenExternal
        )
        return
    }

    val pageCount = remember(renderer) { renderer.pageCount }
    if (pageCount <= 0) {
        ReaderError(
            message = "这个 PDF 没有可显示的页面",
            onClose = onClose,
            onOpenExternal = onOpenExternal
        )
        return
    }

    val context = LocalContext.current
    val progress = remember { context.getSharedPreferences("reading", Context.MODE_PRIVATE) }
    val savedPage = remember(file.path) {
        progress.getInt("page_${file.name}", 0)
    }
    val pagerState = rememberPagerState(
        initialPage = savedPage.coerceIn(0, pageCount - 1)
    )
    val scope = rememberCoroutineScope()

    var sliderValue by remember { mutableStateOf(pagerState.currentPage.toFloat()) }
    var sliderDragging by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.currentPage) {
        progress.edit().putInt("page_${file.name}", pagerState.currentPage).apply()
        if (!sliderDragging) sliderValue = pagerState.currentPage.toFloat()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "第 ${pagerState.currentPage + 1} 页 · 共 $pageCount 页",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                }
            },
            actions = {
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = "分享")
                }
                TextButton(onClick = onOpenExternal) { Text("外部打开") }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )

        HorizontalPager(
            state = pagerState,
            pageCount = pageCount,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant),
            pageSpacing = 8.dp
        ) { index ->
            PdfPage(renderer = renderer, index = index)
        }

        Surface(tonalElevation = 2.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
            ) {
                Slider(
                    value = sliderValue,
                    onValueChange = {
                        sliderDragging = true
                        sliderValue = it
                    },
                    onValueChangeFinished = {
                        sliderDragging = false
                        val target = sliderValue.roundToInt().coerceIn(0, pageCount - 1)
                        scope.launch { pagerState.scrollToPage(target) }
                    },
                    valueRange = 0f..(pageCount - 1).coerceAtLeast(1).toFloat(),
                    enabled = pageCount > 1,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        enabled = pagerState.currentPage > 0,
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage - 1)
                            }
                        }
                    ) { Text("上一页") }
                    Text(
                        text = "${pagerState.currentPage + 1} / $pageCount",
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium
                    )
                    TextButton(
                        enabled = pagerState.currentPage < pageCount - 1,
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        }
                    ) { Text("下一页") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderError(message: String, onClose: () -> Unit, onOpenExternal: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("打开失败") },
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(32.dp)
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                Button(onClick = onOpenExternal) { Text("用其他应用打开") }
                TextButton(onClick = onClose) { Text("返回书架") }
            }
        }
    }
}

@Composable
private fun PdfPage(renderer: PdfRenderer, index: Int) {
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val widthPx = with(density) {
        configuration.screenWidthDp.dp.roundToPx()
    }.coerceAtLeast(1)

    val bitmap by produceState<Bitmap?>(initialValue = null, index, widthPx) {
        value = withContext(Dispatchers.IO) {
            synchronized(renderer) {
                try {
                    val page = renderer.openPage(index)
                    val height = (widthPx * page.height.toFloat() / page.width.toFloat())
                        .toInt()
                        .coerceIn(1, 8000)
                    val image = Bitmap.createBitmap(widthPx, height, Bitmap.Config.ARGB_8888)
                    image.eraseColor(android.graphics.Color.WHITE)
                    page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    image
                } catch (e: Exception) {
                    null
                }
            }
        }
    }

    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var contentSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(bitmap) {
        val image = bitmap
        if (image != null) {
            contentSize = IntSize(image.width, image.height)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { boxSize = it }
    ) {
        val image = bitmap
        if (image == null) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        } else {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = "第 ${index + 1} 页",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    // pointerInput 放在 graphicsLayer 外层：拿到的是屏幕坐标，
                    // 拖动量和手指位移 1:1，不会随放大倍数变慢。
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pointers = event.changes.count { it.pressed }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()

                                if (pointers >= 2) {
                                    val next = (scale * zoomChange).coerceIn(1f, 4f)
                                    scale = next
                                    offset = if (next <= 1f) {
                                        Offset.Zero
                                    } else {
                                        clampOffset(offset + panChange, next, boxSize, contentSize)
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (scale > 1f) {
                                    offset = clampOffset(offset + panChange, scale, boxSize, contentSize)
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
            )
        }

        if (scale > 1f) {
            Text(
                text = "双指缩小可恢复翻页",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            )
        }
    }
}

/**
 * 按「实际显示尺寸」限制拖动范围：页面 Fit 进屏幕后再乘以缩放倍数，
 * 保证放大后不会拖出灰边，也不会因为边界算错显得拖不动。
 */
private fun clampOffset(
    value: Offset,
    scale: Float,
    box: IntSize,
    image: IntSize
): Offset {
    if (box.width <= 0 || box.height <= 0 || image.width <= 0 || image.height <= 0) {
        return Offset.Zero
    }
    val fit = min(
        box.width.toFloat() / image.width.toFloat(),
        box.height.toFloat() / image.height.toFloat()
    )
    val displayedWidth = image.width * fit * scale
    val displayedHeight = image.height * fit * scale
    val maxX = ((displayedWidth - box.width) / 2f).coerceAtLeast(0f)
    val maxY = ((displayedHeight - box.height) / 2f).coerceAtLeast(0f)
    return Offset(
        value.x.coerceIn(-maxX, maxX),
        value.y.coerceIn(-maxY, maxY)
    )
}

private class OpenResult(val renderer: PdfRenderer?, val error: String?)

private fun openRenderer(file: File): OpenResult = try {
    val descriptor = ParcelFileDescriptor.open(
        file,
        ParcelFileDescriptor.MODE_READ_ONLY
    )
    OpenResult(PdfRenderer(descriptor), null)
} catch (e: Exception) {
    OpenResult(null, e.message ?: "无法打开 PDF")
}
