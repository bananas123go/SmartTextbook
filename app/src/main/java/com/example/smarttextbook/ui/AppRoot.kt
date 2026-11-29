package com.example.smarttextbook.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.smarttextbook.download.DownloadManager
import com.example.smarttextbook.ui.screens.BookDetailSheet
import com.example.smarttextbook.ui.screens.LibraryScreen
import com.example.smarttextbook.ui.screens.SettingsScreen
import com.example.smarttextbook.ui.screens.ShelfScreen
import com.example.smarttextbook.util.Files
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot() {
    val vm: AppViewModel = viewModel()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableStateOf(0) }
    var showLogin by rememberSaveable { mutableStateOf(false) }
    var pdfTask by remember { mutableStateOf<DownloadManager.Task?>(null) }

    val books by vm.books.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val subjects by vm.subjects.collectAsStateWithLifecycle()
    val tasks by vm.downloads.collectAsStateWithLifecycle()
    val wifiOnly by vm.wifiOnly.collectAsStateWithLifecycle()
    val themeMode by vm.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by vm.dynamicColor.collectAsStateWithLifecycle()
    val credentials by vm.credentials.collectAsStateWithLifecycle()
    val catalogUpdate = vm.catalogUpdate
    val loggedIn = credentials != null

    val notify: (String) -> Unit = { message ->
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    LaunchedEffect(catalogUpdate) {
        when (val state = catalogUpdate) {
            is CatalogUpdateState.Done -> notify("目录已更新：${state.count} 本")
            is CatalogUpdateState.Failed -> notify("目录更新失败：${state.message}")
            else -> Unit
        }
    }

    var exportTask by remember { mutableStateOf<DownloadManager.Task?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val task = exportTask
        exportTask = null
        if (uri != null && task != null) {
            vm.exportDownloaded(task, uri) { message -> notify(message) }
        }
    }
    val startExport: (DownloadManager.Task) -> Unit = { task ->
        exportTask = task
        exportLauncher.launch(Files.safeName(task.title) + ".pdf")
    }

    if (showLogin) {
        LoginScreen(
            onClose = { showLogin = false },
            onLoggedIn = { accessToken, macKey, diff ->
                vm.saveCredentials(accessToken, macKey, diff)
                showLogin = false
                notify("登录成功，现在可以下载平台授权教材")
            },
            onMessage = notify
        )
        return
    }

    // 在线阅读优先占满整屏
    val readerUrl = vm.readerUrl
    if (readerUrl != null) {
        ReaderScreen(
            url = readerUrl,
            title = "在线阅读",
            onClose = { vm.readerUrl = null },
            onOpenExternal = {
                if (!vm.openUrl(readerUrl)) notify("没有可用的浏览器")
            }
        )
        return
    }

    // 内置离线阅读
    val reading = pdfTask
    if (reading != null) {
        PdfReaderScreen(
            file = vm.fileOf(reading),
            title = reading.title,
            onClose = { pdfTask = null },
            onShare = { vm.shareDownloaded(reading)?.let(notify) },
            onOpenExternal = { vm.openDownloaded(reading)?.let(notify) }
        )
        return
    }

    val downloaded = tasks.values.filter { it.status == DownloadManager.Status.DONE }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = when (tab) {
                                0 -> "智慧课本"
                                1 -> "我的书架"
                                else -> "设置"
                            },
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = when (tab) {
                                0 -> if (loggedIn) "国家中小学智慧教育平台 · 已登录" else "国家中小学智慧教育平台 · 未登录"
                                1 -> "离线阅读"
                                else -> "账号、目录与外观"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (!loggedIn) {
                        TextButton(onClick = { showLogin = true }) { Text("登录") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
            ) {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    label = { Text("教材库") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Filled.List, contentDescription = null) },
                    label = { Text("书架") }
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text("设置") }
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (tab) {
                0 -> LibraryScreen(
                    books = books,
                    loading = loading,
                    stages = stages,
                    subjects = subjects,
                    query = vm.query,
                    onQueryChange = { vm.query = it },
                    stage = vm.selectedStage,
                    onStageChange = { vm.selectedStage = it },
                    subject = vm.selectedSubject,
                    onSubjectChange = { vm.selectedSubject = it },
                    tasks = tasks,
                    onBookClick = { vm.detail = it }
                )

                1 -> ShelfScreen(
                    tasks = tasks,
                    onRead = { task -> pdfTask = task },
                    onOpenExternal = { task -> vm.openDownloaded(task)?.let(notify) },
                    onShare = { task -> vm.shareDownloaded(task)?.let(notify) },
                    onExport = startExport,
                    onDelete = { task ->
                        vm.removeDownload(task.id)
                        notify("已删除《${task.title}》")
                    },
                    onBrowse = { tab = 0 }
                )

                else -> SettingsScreen(
                    wifiOnly = wifiOnly,
                    onWifiOnlyChange = { vm.setWifiOnly(it) },
                    themeMode = themeMode,
                    onThemeChange = { vm.setThemeMode(it) },
                    dynamicColor = dynamicColor,
                    onDynamicColorChange = { vm.setDynamicColor(it) },
                    downloadedCount = downloaded.size,
                    downloadedBytes = downloaded.sumOf { it.total },
                    downloadDir = vm.downloadDirPath(),
                    catalogInfo = vm.catalogInfo,
                    catalogUpdate = vm.catalogUpdate,
                    onUpdateCatalog = { vm.updateCatalog() },
                    onRestoreCatalog = {
                        vm.restoreBundledCatalog()
                        notify("已恢复内置教材目录")
                    },
                    loggedIn = loggedIn,
                    accountDaysLeft = credentials?.daysLeft ?: 0,
                    accountSavedAt = credentials?.savedAt ?: 0L,
                    onLogin = { showLogin = true },
                    onLogout = {
                        vm.logout()
                        notify("已退出登录")
                    },
                    onClearAll = {
                        vm.clearAllDownloads()
                        notify("已清除全部下载")
                    },
                    onOpenPlatform = {
                        if (!vm.openUrl("https://basic.smartedu.cn/tchMaterial")) {
                            notify("没有可用的浏览器")
                        }
                    }
                )
            }
        }
    }

    val detailBook = vm.detail
    if (detailBook != null) {
        val book = detailBook
        val task = tasks[book.id]
        BookDetailSheet(
            book = book,
            task = task,
            loggedIn = loggedIn,
            onDismiss = { vm.detail = null },
            onDownload = { vm.startDownload(book) },
            onPause = { vm.pauseDownload(book.id) },
            onResume = { vm.resumeDownload(book.id) },
            onOpen = { task?.let { current -> vm.openDownloaded(current)?.let(notify) } },
            onRead = { task?.let { current -> pdfTask = current } },
            onOpenExternal = { task?.let { current -> vm.openDownloaded(current)?.let(notify) } },
            onShare = { task?.let { current -> vm.shareDownloaded(current)?.let(notify) } },
            onExport = { task?.let(startExport) },
            onRemove = {
                vm.removeDownload(book.id)
                vm.detail = null
                notify("已删除《${book.title}》")
            },
            onOnline = {
                vm.readerUrl = vm.onlineUrl(book)
                vm.detail = null
            },
            onLogin = { showLogin = true }
        )
    }
}
