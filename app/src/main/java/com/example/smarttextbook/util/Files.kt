package com.example.smarttextbook.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object Files {

    fun uriFor(context: Context, file: File) = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        file
    )

    /** 用系统里已安装的 PDF 阅读器打开。 */
    fun openPdf(context: Context, file: File) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uriFor(context, file), "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "打开课本").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun sharePdf(context: Context, file: File, title: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uriFor(context, file))
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "分享课本").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "未知大小"
        val kb = bytes / 1024.0
        return when {
            kb < 1024 -> String.format(Locale.CHINA, "%.0f KB", kb)
            kb < 1024 * 1024 -> String.format(Locale.CHINA, "%.1f MB", kb / 1024)
            else -> String.format(Locale.CHINA, "%.2f GB", kb / 1024 / 1024)
        }
    }

    fun formatTime(millis: Long): String {
        if (millis <= 0L) return "未知时间"
        return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(millis))
    }

    /** 文件名里去掉系统不允许的字符。 */
    fun safeName(name: String, fallback: String = "课本"): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|\\n\\r]"), "-").trim()
        return if (cleaned.isBlank()) fallback else cleaned
    }
}
