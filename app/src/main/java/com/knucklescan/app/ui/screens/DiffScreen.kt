package com.knucklescan.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.knucklescan.app.ui.components.RowIconButton
import com.knucklescan.app.ui.icons.Back
import com.knucklescan.scanner.intel.WordChange

// Side-by-side word diff of two documents' OCR text. Added words are
// inverted, removed words are struck through, the rest is plain.
@Composable
fun DiffScreen(
    aName: String,
    bName: String,
    changes: List<WordChange>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val added = changes.count { it is WordChange.Added }
    val removed = changes.count { it is WordChange.Removed }
    val text = buildAnnotatedString {
        for (change in changes) {
            when (change) {
                is WordChange.Same -> append(change.word + " ")
                is WordChange.Added -> {
                    pushStyle(SpanStyle(background = MaterialTheme.colorScheme.onBackground, color = MaterialTheme.colorScheme.background))
                    append(change.word + " ")
                    pop()
                }
                is WordChange.Removed -> {
                    pushStyle(
                        SpanStyle(
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textDecoration = TextDecoration.LineThrough,
                        ),
                    )
                    append(change.word + " ")
                    pop()
                }
            }
        }
    }
    Column(modifier.fillMaxSize().background(color = MaterialTheme.colorScheme.background)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
        ) {
            RowIconButton(Back, "Back to library", onBack)
            Column(Modifier.weight(1f)) {
                Text("$aName vs $bName", style = MaterialTheme.typography.titleMedium)
                Text(
                    "+$added −$removed words",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (changes.isEmpty()) {
            Text(
                "Neither document has searchable text yet. Re-export with OCR on.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            )
        }
    }
}
