package com.geochem.notulenai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.geochem.notulenai.core.MdBlock
import com.geochem.notulenai.core.inlineSpans

fun styledText(text: String, forceBold: Boolean = false): AnnotatedString = buildAnnotatedString {
    for (s in inlineSpans(text, forceBold)) {
        if (s.bold) withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(s.text) } else append(s.text)
    }
}

/** Tampilan baca untuk Markdown notulen: judul, poin, tabel tanpa garis kotak. */
@Composable
fun MarkdownView(blocks: List<MdBlock>, modifier: Modifier = Modifier) {
    Column(modifier) {
        for (b in blocks) when (b) {
            is MdBlock.Heading -> {
                Spacer(Modifier.height(if (b.level <= 2) 14.dp else 8.dp))
                Text(
                    styledText(b.text, true),
                    style = when (b.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    },
                    color = if (b.level <= 2) Brand.Navy else Brand.Text,
                )
                Spacer(Modifier.height(6.dp))
            }
            is MdBlock.Paragraph -> {
                Text(styledText(b.text), style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(8.dp))
            }
            is MdBlock.ListItem -> Row(Modifier.padding(start = (12 * b.level).dp, bottom = 6.dp)) {
                Text(b.marker, style = MaterialTheme.typography.bodyLarge, color = Brand.Blue, modifier = Modifier.width(22.dp))
                Text(styledText(b.text), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            }
            is MdBlock.Table -> TableView(b.rows)
        }
    }
}

@Composable
private fun TableView(rows: List<List<String>>) {
    val cols = rows.maxOf { it.size }
    val weights = (0 until cols).map { c -> rows.maxOf { it.getOrElse(c) { "" }.length }.coerceIn(3, 40).toFloat() }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        rows.forEachIndexed { r, row ->
            val header = r == 0 && rows.size > 1
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (header) Modifier.background(Brand.BlueLight.copy(alpha = 0.6f)) else Modifier)
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (c in 0 until cols) {
                    Text(
                        styledText(row.getOrElse(c) { "" }, header),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (header) Brand.Navy else Brand.Text,
                        modifier = Modifier.weight(weights[c]),
                    )
                }
            }
            if (!header) HorizontalDivider(color = Brand.Line)
        }
    }
    Spacer(Modifier.height(6.dp))
}
