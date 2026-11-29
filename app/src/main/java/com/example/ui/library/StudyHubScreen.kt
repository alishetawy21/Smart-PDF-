package com.example.ui.library

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.DocumentEntity
import com.example.data.local.StudyNoteEntity

@Composable
fun StudyHubScreen(
    uiState: LibraryUiState,
    onOpenDocument: (String, Int?) -> Unit,
    onSaveStudyNote: (id: String?, docId: String?, pageIndex: Int?, subject: String, title: String, content: String, isRevision: Boolean) -> Unit,
    onDeleteStudyNote: (String) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onToggleDocumentRevision: (DocumentEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var editingNote by remember { mutableStateOf<StudyNoteEntity?>(null) }
    var showCreateNoteDialog by remember { mutableStateOf(false) }

    val revisionDocs = remember(uiState.documents) { uiState.documents.filter { it.isRevision } }
    val revisionNotes = remember(uiState.allStudyNotes) { uiState.allStudyNotes.filter { it.isRevision } }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Medical Study Hub", style = MaterialTheme.typography.displaySmall)
                Text(
                    "Revision queue, clinical notes, and bookmarked pages",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { showCreateNoteDialog = true },
                modifier = Modifier.testTag("add_study_note_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Note")
            }
        }

        // Compact Summary Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTile("Revision", "${revisionDocs.size + revisionNotes.size}", Modifier.weight(1f))
            MetricTile("Bookmarks", "${uiState.allBookmarks.size}", Modifier.weight(1f))
            MetricTile("Notes", "${uiState.allStudyNotes.size}", Modifier.weight(1f))
        }

        Spacer(Modifier.height(8.dp))

        TabRow(selectedTabIndex = selectedTab) {
            Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Revision") })
            Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Bookmarks") })
            Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("Clinical Notes") })
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (revisionDocs.isEmpty() && revisionNotes.isEmpty()) {
                        item {
                            EmptyStudyMessage("Mark documents or clinical notes for revision to build your high-yield study queue.")
                        }
                    } else {
                        if (revisionDocs.isNotEmpty()) {
                            item {
                                Text("Documents for Review", style = MaterialTheme.typography.titleSmall)
                            }
                            items(revisionDocs, key = { "rev_doc_${it.id}" }) { doc ->
                                Card(
                                    onClick = { onOpenDocument(doc.id, null) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.School, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(doc.title, style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                "Resume Page ${doc.currentPage + 1} of ${doc.pageCount}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        TextButton(onClick = { onToggleDocumentRevision(doc) }) {
                                            Text("Done")
                                        }
                                    }
                                }
                            }
                        }

                        if (revisionNotes.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(6.dp))
                                Text("High-Yield Clinical Notes", style = MaterialTheme.typography.titleSmall)
                            }
                            items(revisionNotes, key = { "rev_note_${it.id}" }) { note ->
                                StudyNoteCard(
                                    note = note,
                                    linkedDocTitle = uiState.documents.firstOrNull { it.id == note.documentId }?.title,
                                    onOpenLinkedDoc = {
                                        note.documentId?.let { onOpenDocument(it, note.pageIndex) }
                                    },
                                    onEdit = { editingNote = note },
                                    onDelete = { onDeleteStudyNote(note.id) }
                                )
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (uiState.allBookmarks.isEmpty()) {
                        item {
                            EmptyStudyMessage("Bookmark important pages while reading a PDF to jump back to them anytime.")
                        }
                    } else {
                        items(uiState.allBookmarks, key = { it.id }) { bm ->
                            val doc = uiState.documents.firstOrNull { it.id == bm.documentId }
                            Card(
                                onClick = { onOpenDocument(bm.documentId, bm.pageIndex) },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(doc?.title ?: "Medical Document", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${bm.label} • Page ${bm.pageIndex + 1}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { onDeleteBookmark(bm.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Remove bookmark")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                LazyColumn(
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (uiState.allStudyNotes.isEmpty()) {
                        item {
                            EmptyStudyMessage("Create structured clinical reference notes for drugs, criteria, and ward pearls.")
                        }
                    } else {
                        items(uiState.allStudyNotes, key = { it.id }) { note ->
                            StudyNoteCard(
                                note = note,
                                linkedDocTitle = uiState.documents.firstOrNull { it.id == note.documentId }?.title,
                                onOpenLinkedDoc = {
                                    note.documentId?.let { onOpenDocument(it, note.pageIndex) }
                                },
                                onEdit = { editingNote = note },
                                onDelete = { onDeleteStudyNote(note.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateNoteDialog || editingNote != null) {
        val target = editingNote
        var title by remember(target) { mutableStateOf(target?.title ?: "") }
        var subject by remember(target) { mutableStateOf(target?.subject ?: "Internal Medicine") }
        var content by remember(target) { mutableStateOf(target?.content ?: "") }
        var isRev by remember(target) { mutableStateOf(target?.isRevision ?: true) }

        AlertDialog(
            onDismissRequest = {
                showCreateNoteDialog = false
                editingNote = null
            },
            title = { Text(if (target == null) "New Clinical Study Note" else "Edit Clinical Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Medical Subject") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Clinical summary / differential / pearl") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Include in Revision Queue", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = isRev, onCheckedChange = { isRev = it })
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = title.isNotBlank() || content.isNotBlank(),
                    onClick = {
                        onSaveStudyNote(target?.id, target?.documentId, target?.pageIndex, subject, title, content, isRev)
                        showCreateNoteDialog = false
                        editingNote = null
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateNoteDialog = false
                    editingNote = null
                }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StudyNoteCard(
    note: StudyNoteEntity,
    linkedDocTitle: String?,
    onOpenLinkedDoc: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onEdit,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = note.subject,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete note", modifier = Modifier.size(18.dp))
                }
            }
            Text(note.title, style = MaterialTheme.typography.titleMedium)
            if (note.content.isNotBlank()) {
                Text(
                    text = note.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (linkedDocTitle != null) {
                Row(
                    modifier = Modifier
                        .clickable(onClick = onOpenLinkedDoc)
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$linkedDocTitle (Page ${(note.pageIndex ?: 0) + 1})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyStudyMessage(text: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
