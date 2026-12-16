package com.geochem.notulenai.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.geochem.notulenai.core.MeetingType
import com.geochem.notulenai.core.MeetingTypes
import com.geochem.notulenai.core.initials

/** Kartu kaca dengan isi bertumpuk. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Int = 16,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .glassSurface()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding.dp),
        content = content,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier.padding(start = 4.dp, bottom = 6.dp, top = 4.dp),
        style = MaterialTheme.typography.labelMedium,
        color = Brand.Muted,
        letterSpacing = 0.6.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/** Titik warna + nama jenis rapat. */
@Composable
fun TypeTag(type: MeetingType, small: Boolean = true) {
    val c = typeColor(type.color)
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(c.copy(alpha = 0.12f))
            .padding(horizontal = if (small) 8.dp else 10.dp, vertical = if (small) 2.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(5.dp))
        Text(type.name, style = if (small) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium, color = c, fontWeight = FontWeight.SemiBold)
    }
}

/** Pilih jenis rapat (boleh lebih dari satu) + tombol "Jenis baru". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TypePicker(
    types: List<MeetingType>,
    selected: List<String>,
    onChange: (List<String>) -> Unit,
    onCreate: (MeetingType) -> Unit,
) {
    var creating by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (t in types) {
            val on = t.id in selected
            val c = typeColor(t.color)
            FilterChip(
                selected = on,
                onClick = { onChange(if (on) selected - t.id else selected + t.id) },
                label = { Text(t.name) },
                leadingIcon = {
                    if (on) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp))
                    else Box(Modifier.size(8.dp).clip(CircleShape).background(c))
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = c.copy(alpha = 0.16f),
                    selectedLabelColor = Brand.Text,
                    selectedLeadingIconColor = c,
                ),
            )
        }
        FilterChip(
            selected = false,
            onClick = { creating = true },
            label = { Text("Jenis baru") },
            leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(16.dp)) },
        )
    }
    if (creating) {
        TypeEditDialog(
            initial = null,
            existing = types,
            onDismiss = { creating = false },
            onSave = { t ->
                creating = false
                onCreate(t)
                onChange(selected + t.id)
            },
        )
    }
}

/** Dialog tambah/ubah jenis rapat: nama + 8 pilihan warna. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TypeEditDialog(
    initial: MeetingType?,
    existing: List<MeetingType>,
    onDismiss: () -> Unit,
    onSave: (MeetingType) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var color by remember { mutableStateOf(initial?.color ?: (existing.size % MeetingTypes.COLOR_COUNT)) }
    val duplicate = existing.any { it.id != initial?.id && it.name.equals(name.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Jenis rapat baru" else "Ubah jenis rapat") },
        text = {
            Column {
                BlurBehindDialog()
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(30) },
                    label = { Text("Nama, mis. Arisan, Pengurus Masjid") },
                    singleLine = true,
                    isError = duplicate,
                    supportingText = if (duplicate) ({ Text("Nama ini sudah ada") }) else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.size(12.dp))
                Text("Warna", style = MaterialTheme.typography.labelLarge, color = Brand.Muted)
                Spacer(Modifier.size(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    TypeColors.forEachIndexed { i, c ->
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(c)
                                .then(if (i == color) Modifier.border(3.dp, Color.White, CircleShape) else Modifier)
                                .clickable { color = i },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (i == color) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && !duplicate,
                onClick = {
                    val n = name.trim()
                    onSave(initial?.copy(name = n, color = color) ?: MeetingType(MeetingTypes.newId(n, existing), n, color))
                },
            ) { Text("Simpan") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

/** Dialog konfirmasi sederhana. */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirm: String,
    destructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            BlurBehindDialog()
            Text(message)
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirm, color = if (destructive) Brand.Red else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
    )
}

/** Deretan avatar inisial peserta. */
@Composable
fun AvatarRow(names: List<String>, max: Int = 5) {
    val colors = listOf(Brand.Blue, Color(0xFF0F9D8A), Color(0xFF7E57C2), Color(0xFFE67E22), Color(0xFFD81B60))
    Row(verticalAlignment = Alignment.CenterVertically) {
        names.take(max).forEachIndexed { i, n ->
            Box(
                Modifier
                    .padding(end = 4.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(colors[i % colors.size].copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(initials(n), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors[i % colors.size])
            }
        }
        if (names.size > max) {
            Text("+${names.size - max}", style = MaterialTheme.typography.labelMedium, color = Brand.Muted)
        }
    }
}

/** Baris menu dengan ikon, judul, keterangan. */
@Composable
fun MenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String? = null,
    tint: Color = Brand.Blue,
    trailing: @Composable (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(tint.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp)) }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Brand.Muted)
        }
        if (trailing != null) trailing()
    }
}

fun openUrl(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

/** Apakah Notulen AI bebas dari penghemat baterai Android (proses AI lebih aman di latar). */
fun isBatteryUnrestricted(ctx: Context): Boolean =
    runCatching {
        (ctx.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    }.getOrDefault(false)

/** Buka halaman info app (berisi pengaturan baterai, termasuk di Xiaomi dan Samsung). */
fun openBatterySettings(ctx: Context) {
    val intents = listOf(
        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")),
        Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
    )
    for (i in intents) {
        if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}
