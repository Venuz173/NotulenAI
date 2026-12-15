package com.geochem.notulenai.ui

import android.media.MediaPlayer
import android.media.PlaybackParams
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.geochem.notulenai.core.ActionItem
import com.geochem.notulenai.core.Mark
import com.geochem.notulenai.core.TranscriptLine
import com.geochem.notulenai.core.formatClock
import java.io.File

/** Pemutar rekaman: putar/jeda, ±10 detik, kecepatan, lompat ke detik tertentu. */
@Stable
class PlayerController(private val path: String, fallbackDurationMs: Long) {
    private var player: MediaPlayer? = null
    var position by mutableLongStateOf(0L)
        private set
    var duration by mutableLongStateOf(fallbackDurationMs)
        private set
    var playing by mutableStateOf(false)
        private set
    var speed by mutableFloatStateOf(1f)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    val exists get() = File(path).exists()

    private fun ensure(): MediaPlayer? {
        player?.let { return it }
        if (!exists) {
            error = "File rekaman tidak ditemukan."
            return null
        }
        return try {
            MediaPlayer().apply {
                setDataSource(path)
                prepare()
                setOnCompletionListener { playing = false; position = this@PlayerController.duration }
            }.also {
                player = it
                if (it.duration > 0) duration = it.duration.toLong()
            }
        } catch (e: Exception) {
            error = "Rekaman tidak bisa diputar: ${e.message}"
            null
        }
    }

    fun toggle() {
        val p = ensure() ?: return
        if (p.isPlaying) {
            p.pause()
            playing = false
        } else {
            if (position >= duration - 300) p.seekTo(0)
            p.start()
            applySpeed(p)
            playing = true
        }
    }

    fun seekTo(ms: Long, play: Boolean = false) {
        val p = ensure() ?: return
        val t = ms.coerceIn(0, duration.coerceAtLeast(0))
        p.seekTo(t.toInt())
        position = t
        if (play && !p.isPlaying) {
            p.start()
            applySpeed(p)
            playing = true
        }
    }

    fun skip(deltaMs: Long) = seekTo(position + deltaMs)

    fun cycleSpeed() {
        val steps = listOf(1f, 1.25f, 1.5f, 2f, 0.75f)
        speed = steps[(steps.indexOf(speed) + 1) % steps.size]
        player?.let { if (it.isPlaying) applySpeed(it) }
    }

    // Kecepatan hanya diterapkan saat sedang diputar (di sebagian HP, mengubahnya saat jeda ikut memutar).
    private fun applySpeed(p: MediaPlayer) {
        runCatching { p.playbackParams = PlaybackParams().setSpeed(speed) }
    }

    fun tick() {
        player?.let { if (it.isPlaying) position = it.currentPosition.toLong() }
    }

    fun pause() {
        player?.let { if (it.isPlaying) it.pause() }
        playing = false
    }

    fun release() {
        player?.release()
        player = null
        playing = false
    }
}

@Composable
fun PlayerCard(player: PlayerController, levels: ByteArray?, marks: List<Mark>) {
    GlassCard(padding = 14) {
        Waveform(levels, player.duration, player.position, marks) { player.seekTo(it) }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(formatClock(player.position), style = Tabular.merge(MaterialTheme.typography.labelMedium), color = Brand.Muted)
            Spacer(Modifier.weight(1f))
            Text(formatClock(player.duration), style = Tabular.merge(MaterialTheme.typography.labelMedium), color = Brand.Muted)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(Brand.BlueLight).clickable { player.cycleSpeed() }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("${player.speed.toString().removeSuffix(".0")}×", style = MaterialTheme.typography.labelLarge, color = Brand.Navy)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { player.skip(-10_000) }) { Icon(Icons.Rounded.Replay10, "Mundur 10 detik", tint = Brand.Navy) }
                Box(
                    Modifier.size(56.dp).clip(CircleShape).background(Brand.Blue).clickable { player.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (player.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (player.playing) "Jeda" else "Putar", tint = Color.White, modifier = Modifier.size(30.dp))
                }
                IconButton(onClick = { player.skip(10_000) }) { Icon(Icons.Rounded.Forward10, "Maju 10 detik", tint = Brand.Navy) }
            }
            Spacer(Modifier.width(52.dp))
        }
        player.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Brand.Red) }
    }
}

/** Gelombang suara; bagian yang sudah diputar berwarna biru, catatan notulis ditandai kuning. */
@Composable
fun Waveform(levels: ByteArray?, durationMs: Long, positionMs: Long, marks: List<Mark>, onSeek: (Long) -> Unit) {
    val dur = durationMs.coerceAtLeast(1)
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(56.dp)
            .pointerInput(dur) { detectTapGestures { o -> onSeek((o.x / size.width * dur).toLong()) } }
            .pointerInput(dur) { detectHorizontalDragGestures { change, _ -> onSeek((change.position.x / size.width * dur).toLong().coerceIn(0, dur)) } }
    ) {
        val barW = 3.dp.toPx()
        val gap = 2.dp.toPx()
        val bars = (size.width / (barW + gap)).toInt().coerceAtLeast(1)
        val played = positionMs.toFloat() / dur
        for (i in 0 until bars) {
            val v = if (levels == null || levels.isEmpty()) {
                0.25f + 0.2f * ((i * 37 % 11) / 11f)
            } else {
                val from = (i.toLong() * levels.size / bars).toInt()
                val to = ((i + 1).toLong() * levels.size / bars).toInt().coerceAtLeast(from + 1).coerceAtMost(levels.size)
                var mx = 0
                for (k in from until to) mx = maxOf(mx, levels[k].toInt() and 0xFF)
                mx / 255f
            }
            val h = (v * size.height).coerceAtLeast(3.dp.toPx())
            val x = i * (barW + gap)
            drawRoundRect(
                color = if (i.toFloat() / bars <= played) Brand.Blue else Brand.Outline.copy(alpha = 0.45f),
                topLeft = Offset(x, (size.height - h) / 2),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2),
            )
        }
        for (m in marks) {
            val x = m.atMs.toFloat() / dur * size.width
            drawRoundRect(Color(0xFFF2B705), Offset(x - 1.5.dp.toPx(), 0f), Size(3.dp.toPx(), size.height), CornerRadius(2f))
        }
    }
}

/** Satu baris transkrip: label waktu bisa diketuk untuk memutar dari detik itu. */
@Composable
fun TranscriptRow(line: TranscriptLine, onSeek: (Long) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        if (line.atMs != null) {
            Box(
                Modifier.width(62.dp).padding(end = 8.dp).clip(RoundedCornerShape(8.dp)).clickable { onSeek(line.atMs!!) }
                    .background(Brand.BlueLight.copy(alpha = 0.6f)).padding(vertical = 3.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(formatClock(line.atMs!!), style = Tabular.merge(MaterialTheme.typography.labelMedium), color = Brand.Blue)
            }
        } else Spacer(Modifier.width(62.dp))
        Column(Modifier.weight(1f)) {
            line.speaker?.let {
                Text(it, style = MaterialTheme.typography.labelLarge, color = speakerColor(it))
            }
            Text(line.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private fun speakerColor(name: String): Color {
    val palette = listOf(Brand.Blue, Color(0xFF0F9D8A), Color(0xFF7E57C2), Color(0xFFE67E22), Color(0xFFD81B60), Color(0xFF43A047))
    return palette[(name.hashCode() and 0x7fffffff) % palette.size]
}

/** Kartu ringkasan dengan judul. */
@Composable
fun SummaryCard(title: String, accent: Color, content: @Composable () -> Unit) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
            Spacer(Modifier.width(8.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, color = Brand.Navy)
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
fun BulletList(items: List<String>) {
    for (t in items) Row(Modifier.padding(bottom = 6.dp)) {
        Text("•", color = Brand.Blue, modifier = Modifier.width(16.dp), style = MaterialTheme.typography.bodyLarge)
        Text(t, style = MaterialTheme.typography.bodyLarge)
    }
}

/** Tindak lanjut dengan centang, PIC, dan tenggat. */
@Composable
fun ActionRow(item: ActionItem, done: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
        Checkbox(checked = done, onCheckedChange = { onToggle() }, colors = CheckboxDefaults.colors(checkedColor = Brand.Green))
        Column(Modifier.weight(1f).padding(top = 12.dp)) {
            Text(
                item.task, style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (done) TextDecoration.LineThrough else null,
                color = if (done) Brand.Muted else Brand.Text,
            )
            if (item.pic.isNotBlank() || item.due.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (item.pic.isNotBlank()) Pill("PIC: ${item.pic}", Brand.Blue)
                    if (item.due.isNotBlank()) Pill("Tenggat: ${item.due}", Brand.Amber)
                }
            }
        }
    }
}

@Composable
fun Pill(text: String, color: Color) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.12f)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
