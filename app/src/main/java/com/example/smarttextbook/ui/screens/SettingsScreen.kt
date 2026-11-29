package com.example.smarttextbook.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smarttextbook.data.CatalogInfo
import com.example.smarttextbook.ui.CatalogUpdateState
import com.example.smarttextbook.util.Files

@Composable
fun SettingsScreen(
    wifiOnly: Boolean,
    onWifiOnlyChange: (Boolean) -> Unit,
    themeMode: Int,
    onThemeChange: (Int) -> Unit,
    dynamicColor: Boolean,
    onDynamicColorChange: (Boolean) -> Unit,
    downloadedCount: Int,
    downloadedBytes: Long,
    downloadDir: String,
    catalogInfo: CatalogInfo,
    catalogUpdate: CatalogUpdateState,
    onUpdateCatalog: () -> Unit,
    onRestoreCatalog: () -> Unit,
    loggedIn: Boolean,
    accountDaysLeft: Int,
    accountSavedAt: Long,
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onClearAll: () -> Unit,
    onOpenPlatform: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }
    val updating = catalogUpdate is CatalogUpdateState.Running

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp)
    ) {
        SettingsSection(title = "账号") {
            if (loggedIn) {
                SettingTextRow(
                    title = "已登录平台账号",
                    subtitle = "凭据约剩 $accountDaysLeft 天 · 保存于 ${Files.formatTime(accountSavedAt)}",
                    maxLines = 2
                )
                SettingActionRow(
                    title = "刷新登录凭据",
                    subtitle = "凭据过期或下载提示未授权时，重新读取一次",
                    action = "刷新",
                    onAction = onLogin
                )
                SettingActionRow(
                    title = "退出登录",
                    subtitle = "清除本机保存的 access_token 和 mac_key",
                    action = "退出",
                    onAction = { confirmLogout = true }
                )
            } else {
                SettingTextRow(
                    title = "未登录",
                    subtitle = "未登录时只能下载公开教材；登录后可下载平台授权资源。",
                    maxLines = 2
                )
                SettingActionRow(
                    title = "登录平台账号",
                    subtitle = "在 App 内打开官方登录页，读取登录凭据",
                    action = "登录",
                    onAction = onLogin
                )
            }
        }

        SettingsSection(title = "教材目录") {
            val source = if (catalogInfo.fromCache) {
                "在线更新 · ${Files.formatTime(catalogInfo.updatedAt)}"
            } else {
                "内置快照"
            }
            SettingTextRow(
                title = "当前目录",
                subtitle = "$source · ${catalogInfo.count} 本教材",
                maxLines = 2
            )

            when (catalogUpdate) {
                is CatalogUpdateState.Running -> {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        val progress = if (catalogUpdate.total > 0) {
                            (catalogUpdate.done + 1).toFloat() / catalogUpdate.total.toFloat()
                        } else {
                            0f
                        }
                        LinearProgressIndicator(
                            progress = progress.coerceIn(0f, 1f),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (catalogUpdate.total > 0) {
                                "正在下载第 ${catalogUpdate.done + 1} / ${catalogUpdate.total} 个分片…"
                            } else {
                                "正在读取目录索引…"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is CatalogUpdateState.Done -> {
                    Text(
                        text = "目录已更新：${catalogUpdate.count} 本",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }

                is CatalogUpdateState.Failed -> {
                    Text(
                        text = catalogUpdate.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                }

                CatalogUpdateState.Idle -> Unit
            }

            SettingActionRow(
                title = "检查更新",
                subtitle = "从平台拉取最新清单，gzip 后约 1.5 MB，可离线保存",
                action = if (updating) "更新中" else "更新",
                enabled = !updating,
                onAction = onUpdateCatalog
            )
            if (catalogInfo.fromCache) {
                SettingActionRow(
                    title = "恢复内置目录",
                    subtitle = "删除本地缓存，回到安装包里的快照",
                    action = "恢复",
                    enabled = !updating,
                    onAction = onRestoreCatalog
                )
            }
        }

        SettingsSection(title = "下载") {
            SettingSwitchRow(
                title = "仅 WLAN 下载",
                subtitle = "移动网络下不开始新下载，节省流量",
                checked = wifiOnly,
                onCheckedChange = onWifiOnlyChange
            )
            SettingTextRow(
                title = "下载位置",
                subtitle = downloadDir,
                maxLines = 2
            )
            SettingTextRow(
                title = "已占用空间",
                subtitle = "${downloadedCount} 本 · ${Files.formatSize(downloadedBytes)}"
            )
            SettingActionRow(
                title = "清除全部下载",
                subtitle = "删除所有已下载的 PDF，不影响平台上的资源",
                action = "清除",
                onAction = { confirmClear = true }
            )
        }

        SettingsSection(title = "外观") {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                Text(
                    text = "主题",
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChip("跟随系统", themeMode == 0) { onThemeChange(0) }
                    ThemeChip("浅色", themeMode == 1) { onThemeChange(1) }
                    ThemeChip("深色", themeMode == 2) { onThemeChange(2) }
                }
            }
            SettingSwitchRow(
                title = "动态取色",
                subtitle = "使用系统壁纸配色（Android 12 及以上）",
                checked = dynamicColor,
                onCheckedChange = onDynamicColorChange
            )
        }

        SettingsSection(title = "关于") {
            SettingTextRow(title = "版本", subtitle = "1.1（支持账号登录 / 目录更新 / 离线阅读）")
            SettingActionRow(
                title = "打开平台网页",
                subtitle = "basic.smartedu.cn",
                action = "打开",
                onAction = onOpenPlatform
            )
            Text(
                text = "本应用是第三方教材浏览与下载工具，与平台官方无关。账号凭据只保存在本机，不会上传到任何服务器。教材版权归原出版方所有，请仅用于个人学习。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 10.dp)
            )
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清除全部下载？") },
            text = { Text("所有本地 PDF 都会被删除，且无法恢复。教材目录和设置不受影响。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClearAll()
                }) { Text("清除") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("取消") }
            }
        )
    }

    if (confirmLogout) {
        AlertDialog(
            onDismissRequest = { confirmLogout = false },
            title = { Text("退出登录？") },
            text = { Text("会删除本机保存的登录凭据；已下载的教材不受影响，但之后下载需要重新登录。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLogout = false
                    onLogout()
                }) { Text("退出") }
            },
            dismissButton = {
                TextButton(onClick = { confirmLogout = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 20.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 28.dp, end = 20.dp, bottom = 8.dp)
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                content = content
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingTextRow(title: String, subtitle: String, maxLines: Int = 1) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingActionRow(
    title: String,
    subtitle: String,
    action: String,
    enabled: Boolean = true,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onAction, enabled = enabled) { Text(action) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}
