package com.example.smarttextbook.data

/**
 * 一本电子教材（元数据来自内置目录快照）。
 */
data class Textbook(
    val id: String,
    val title: String,
    val stage: String,
    val subject: String,
    val grade: String,
    val volume: String,
    val version: String,
    val size: Long,
    val coverUrl: String
) {
    /** 例如：人教版 · 三年级 · 上册 */
    val meta: String
        get() = listOf(version, grade, volume)
            .filter { it.isNotBlank() }
            .joinToString(" · ")

    val subtitle: String
        get() = listOf(grade, volume)
            .filter { it.isNotBlank() }
            .joinToString(" ")
}
