package com.example.smarttextbook.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.smarttextbook.data.Textbook
import com.example.smarttextbook.download.DownloadManager
import com.example.smarttextbook.ui.components.BookCard
import com.example.smarttextbook.ui.components.ChipRow
import com.example.smarttextbook.ui.components.EmptyState

@Composable
fun LibraryScreen(
    books: List<Textbook>,
    loading: Boolean,
    stages: List<String>,
    subjects: List<String>,
    query: String,
    onQueryChange: (String) -> Unit,
    stage: String?,
    onStageChange: (String?) -> Unit,
    subject: String?,
    onSubjectChange: (String?) -> Unit,
    tasks: Map<String, DownloadManager.Task>,
    onBookClick: (Textbook) -> Unit
) {
    val filtered = remember(books, query, stage, subject) {
        val keyword = query.trim()
        books.filter { book ->
            (stage == null || book.stage == stage) &&
                (subject == null || book.subject == subject) &&
                (keyword.isEmpty() ||
                    book.title.contains(keyword, ignoreCase = true) ||
                    book.subject.contains(keyword, ignoreCase = true) ||
                    book.version.contains(keyword, ignoreCase = true))
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            placeholder = { Text("搜索书名、学科或版本") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "清空")
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        )

        Spacer(Modifier.height(8.dp))
        ChipRow(
            items = stages,
            selected = stage,
            allLabel = "全部学段",
            onSelect = onStageChange
        )

        Spacer(Modifier.height(2.dp))
        if (subjects.isNotEmpty()) {
            ChipRow(
                items = subjects,
                selected = subject,
                allLabel = "全部学科",
                onSelect = onSubjectChange
            )
        }

        Text(
            text = if (loading) "正在读取教材目录…" else "共 ${filtered.size} 本教材",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )

        Box(modifier = Modifier.weight(1f)) {
            when {
                loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                filtered.isEmpty() -> EmptyState(
                    title = "没有找到教材",
                    description = "换个关键词，或把学段、学科筛选切回「全部」。",
                    modifier = Modifier.align(Alignment.Center)
                )

                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(filtered, key = { it.id }) { book ->
                        BookCard(
                            book = book,
                            task = tasks[book.id],
                            onClick = { onBookClick(book) }
                        )
                    }
                }
            }
        }
    }
}
