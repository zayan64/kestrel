package io.github.zayan64.kestrel.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.zayan64.kestrel.PrivacyConfig
import io.github.zayan64.kestrel.data.BrowserDataStore

private val LibBg = Color(0xFF121A26)
private val LibCard = Color(0xFF182233)
private val LibAccent = Color(0xFF38BDF8)
private val LibText = Color(0xFFE2E8F0)
private val LibDim = Color(0xFF94A3B8)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibrarySheet(
    dataStore: BrowserDataStore,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tabIdx by remember { mutableIntStateOf(0) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val maxBytes = 5 * 1024 * 1024
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val n = stream.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > maxBytes) error("Backup file exceeds 5 MB limit")
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            } ?: error("Could not read file")
            val raw = bytes.toString(Charsets.UTF_8)
            dataStore.importBackupJson(raw).onSuccess { msg ->
                PrivacyConfig.writeRuntimeConfigYaml(context, dataStore.settings)
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(context, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
            }
        }.onFailure { err ->
            Toast.makeText(context, "Import failed: ${err.message}", Toast.LENGTH_LONG).show()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LibBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        ) {
            TabRow(
                selectedTabIndex = tabIdx,
                containerColor = LibBg,
                contentColor = LibAccent
            ) {
                Tab(
                    selected = tabIdx == 0,
                    onClick = { tabIdx = 0 },
                    text = { Text("Bookmarks (${dataStore.bookmarks.size})") }
                )
                Tab(
                    selected = tabIdx == 1,
                    onClick = { tabIdx = 1 },
                    text = { Text("History (${dataStore.history.size})") }
                )
            }

            Spacer(Modifier.height(12.dp))

            if (tabIdx == 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/json"
                                putExtra(Intent.EXTRA_TEXT, dataStore.exportBackupJson())
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Export Kestrel backup"))
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF263348),
                            contentColor = LibText
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Export JSON", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            importLauncher.launch(arrayOf("application/json", "text/plain"))
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Import JSON", color = LibText, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (dataStore.bookmarks.isEmpty()) {
                    EmptyLib("No bookmarks yet. Tap Bookmark Page in the menu or import a backup.")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(dataStore.bookmarks, key = { it.url }) { bm ->
                            LibraryRow(
                                isBookmark = true,
                                title = bm.title,
                                url = bm.url,
                                onOpen = {
                                    onOpenUrl(bm.url)
                                    onDismiss()
                                },
                                onDelete = { dataStore.removeBookmark(bm.url) }
                            )
                        }
                    }
                }
            } else {
                if (dataStore.history.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Button(
                            onClick = { dataStore.clearHistory() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF263348),
                                contentColor = LibText
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Clear History")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                if (dataStore.history.isEmpty()) {
                    EmptyLib("No browsing history recorded.")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(dataStore.history, key = { "${it.url}_${it.lastVisitedAt}" }) { h ->
                            LibraryRow(
                                isBookmark = false,
                                title = h.title,
                                url = h.url,
                                onOpen = {
                                    onOpenUrl(h.url)
                                    onDismiss()
                                },
                                onDelete = null
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyLib(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = message, color = LibDim, fontSize = 14.sp)
    }
}

@Composable
private fun LibraryRow(
    isBookmark: Boolean,
    title: String,
    url: String,
    onOpen: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Surface(
        color = LibCard,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color(0xFF223045)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isBookmark) Icons.Default.Bookmark else Icons.Default.History,
                contentDescription = null,
                tint = if (isBookmark) LibAccent else LibDim,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = LibText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = url,
                    color = LibDim,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Remove bookmark",
                        tint = LibDim,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
