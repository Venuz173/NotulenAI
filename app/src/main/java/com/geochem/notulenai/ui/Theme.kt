package com.geochem.notulenai.ui

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import com.geochem.notulenai.R

object Brand {
    val Navy = Color(0xFF0B2E59)
    val NavyDeep = Color(0xFF081F3D)
    val Blue = Color(0xFF176DB5)
    val BlueLight = Color(0xFFD9ECF8)
    val Cyan = Color(0xFF65D6EA)
    val Surface = Color(0xFFF2F9FD)
    val Muted = Color(0xFF5F6B7A)
    val Outline = Color(0xFF8FA3B8)
    val Line = Color(0xFFDCE6EF)
    val Text = Color(0xFF14202E)
    val Red = Color(0xFFC0392B)
    val Green = Color(0xFF2E8B57)
    val Amber = Color(0xFFB7791F)
    val AmberBg = Color(0xFFFFF4D6)
    val MarkYellow = Color(0xFFFFE08A)
}

/** 8 warna jenis rapat (urutan sama dengan indeks MeetingType.color). */
val TypeColors = listOf(
    Color(0xFF176DB5), Color(0xFF0F9D8A), Color(0xFF7E57C2), Color(0xFFE67E22),
    Color(0xFFD81B60), Color(0xFF43A047), Color(0xFF546E7A), Color(0xFFB7950B),
)

fun typeColor(index: Int) = TypeColors[index.mod(TypeColors.size)]

/** Huruf Inter (OFL) dari res/font, satu file variabel untuk semua ketebalan. */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun inter(weight: Int) = Font(
    R.font.inter,
    weight = FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Inter = FontFamily(inter(400), inter(500), inter(600), inter(700))

/** Angka lebar sama, supaya timer tidak bergoyang. */
val Tabular = TextStyle(fontFeatureSettings = "tnum")

private val AppTypography = Typography().let { t ->
    fun TextStyle.inter() = copy(fontFamily = Inter)
    Typography(
        displayLarge = t.displayLarge.inter(), displayMedium = t.displayMedium.inter(), displaySmall = t.displaySmall.inter(),
        headlineLarge = t.headlineLarge.inter().copy(fontWeight = FontWeight.Bold),
        headlineMedium = t.headlineMedium.inter().copy(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
        headlineSmall = t.headlineSmall.inter().copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.inter().copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.inter().copy(fontWeight = FontWeight.SemiBold),
        titleSmall = t.titleSmall.inter().copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = t.bodyLarge.inter().copy(fontSize = 16.sp, lineHeight = 24.sp),
        bodyMedium = t.bodyMedium.inter().copy(fontSize = 14.sp, lineHeight = 21.sp),
        bodySmall = t.bodySmall.inter(),
        labelLarge = t.labelLarge.inter().copy(fontWeight = FontWeight.SemiBold),
        labelMedium = t.labelMedium.inter(),
        labelSmall = t.labelSmall.inter(),
    )
}

private val Colors = lightColorScheme(
    primary = Brand.Blue,
    onPrimary = Color.White,
    primaryContainer = Brand.BlueLight,
    onPrimaryContainer = Brand.Navy,
    secondary = Brand.Navy,
    onSecondary = Color.White,
    secondaryContainer = Brand.BlueLight,
    onSecondaryContainer = Brand.Navy,
    tertiary = Color(0xFF0E7C8C),
    background = Brand.Surface,
    onBackground = Brand.Text,
    surface = Color.White,
    onSurface = Brand.Text,
    surfaceVariant = Color(0xFFE8F1F8),
    onSurfaceVariant = Brand.Muted,
    surfaceContainerLow = Color(0xFFF7FBFE),
    surfaceContainer = Color(0xFFF2F8FC),
    surfaceContainerHigh = Color(0xFFEDF4FA),
    outline = Brand.Outline,
    outlineVariant = Brand.Line,
    error = Brand.Red,
)

/** true = tema Glass (kaca buram di atas gradasi), false = Polos. */
val LocalGlass = staticCompositionLocalOf { true }

@Composable
fun NotulenTheme(glass: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalGlass provides glass) {
        MaterialTheme(colorScheme = Colors, typography = AppTypography, content = content)
    }
}

/** Latar layar: gradasi biru–cyan–lavender lembut (Glass) atau warna polos. */
@Composable
fun AppBackground(content: @Composable BoxScope.() -> Unit) {
    val glass = LocalGlass.current
    Box(
        Modifier
            .fillMaxSize()
            .then(
                if (glass) Modifier.drawBehind {
                    drawRect(Brush.linearGradient(listOf(Color(0xFFE2F0FB), Color(0xFFE4F6F8), Color(0xFFECE8F8)), Offset.Zero, Offset(size.width, size.height)))
                    drawCircle(Brush.radialGradient(listOf(Color(0x5565D6EA), Color.Transparent), Offset(size.width * 0.9f, size.height * 0.08f), size.width * 0.7f))
                    drawCircle(Brush.radialGradient(listOf(Color(0x40176DB5), Color.Transparent), Offset(0f, size.height * 0.55f), size.width * 0.8f))
                    drawCircle(Brush.radialGradient(listOf(Color(0x339C8CF0), Color.Transparent), Offset(size.width, size.height), size.width * 0.8f))
                } else Modifier.background(Brand.Surface)
            ),
        content = content,
    )
}

/** Permukaan kaca: putih transparan + garis tepi terang (Glass), atau putih dengan garis tipis (Polos). */
@Composable
fun Modifier.glassSurface(shape: Shape = RoundedCornerShape(20.dp), strong: Boolean = false): Modifier {
    val glass = LocalGlass.current
    return if (glass) {
        this.clip(shape)
            .background(Color.White.copy(alpha = if (strong) 0.86f else 0.72f))
            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.9f)), shape)
    } else {
        this.clip(shape).background(Color.White).border(BorderStroke(1.dp, Brand.Line), shape)
    }
}

/** Warna bilah atas/bawah. */
@Composable
fun barColor(): Color = if (LocalGlass.current) Color.White.copy(alpha = 0.95f) else Color.White

/**
 * Buramkan latar di belakang dialog/lembar bawah (Android 12+, tema Glass).
 * Android 8–11 tetap memakai latar transparan tanpa blur.
 */
@Composable
fun BlurBehindDialog() {
    val glass = LocalGlass.current
    val view = LocalView.current
    SideEffect {
        if (!glass || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return@SideEffect
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        window.attributes = window.attributes.apply { blurBehindRadius = 40 }
    }
}
