package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.util.OcrLanguage
import java.util.Locale

@Composable
fun MultiLanguageOcrDialog(
    subtitle: String,
    onSelectLanguage: (OcrLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val normalized = query.trim().lowercase(Locale.getDefault())

    val filtered = remember(normalized) {
        if (normalized.isEmpty()) {
            OcrLanguage.entries
        } else {
            OcrLanguage.entries.filter { lang ->
                lang.label.lowercase(Locale.getDefault()).contains(normalized) ||
                    lang.name.lowercase(Locale.getDefault()).contains(normalized)
            }
        }
    }

    val quickList = remember(filtered) {
        filtered.filter { it == OcrLanguage.AUTO || it == OcrLanguage.ENGLISH }
    }
    val indianList = remember(filtered) {
        filtered.filter { it.isIndian }
    }
    val globalList = remember(filtered) {
        filtered.filter { !it.isIndian && it != OcrLanguage.AUTO && it != OcrLanguage.ENGLISH }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Translate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Multi-Language AI OCR") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search Indian or global language…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ocr_language_search_input")
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (quickList.isNotEmpty()) {
                        item(key = "header_quick") {
                            Text(
                                text = "Quick Detect",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        items(quickList, key = { it.name }) { lang ->
                            OutlinedButton(
                                onClick = { onSelectLanguage(lang) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ocr_lang_${lang.name.lowercase()}")
                            ) {
                                Text(lang.label)
                            }
                        }
                    }

                    if (indianList.isNotEmpty()) {
                        item(key = "header_indian") {
                            Text(
                                text = "Indian Languages (${indianList.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(indianList, key = { it.name }) { lang ->
                            OutlinedButton(
                                onClick = { onSelectLanguage(lang) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ocr_lang_${lang.name.lowercase()}")
                            ) {
                                Text(lang.label)
                            }
                        }
                    }

                    if (globalList.isNotEmpty()) {
                        item(key = "header_global") {
                            Text(
                                text = "Global Languages",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(globalList, key = { it.name }) { lang ->
                            OutlinedButton(
                                onClick = { onSelectLanguage(lang) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ocr_lang_${lang.name.lowercase()}")
                            ) {
                                Text(lang.label)
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item(key = "empty") {
                            Text(
                                text = "No matching language found.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
