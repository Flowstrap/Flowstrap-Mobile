package com.flowstrap.mobile.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Colorize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.flowstrap.mobile.ui.theme.parseHexColor
import android.graphics.Color as AndroidColor
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings

private val HEX_6 = Regex("^#[0-9A-Fa-f]{6}$")

internal fun normalizeHexColor(raw: String): String? {
    val clean = raw.filterNot { it.isWhitespace() }.removePrefix("#")
    val expanded = when (clean.length) {
        3 -> clean.map { "$it$it" }.joinToString("")
        6 -> clean
        8 -> clean.substring(2) // Accept #AARRGGBB pastes by dropping alpha
        else -> return null
    }
    val candidate = "#${expanded.uppercase()}"
    return candidate.takeIf { HEX_6.matches(it) }
}

private fun colorToHsv(color: Color): FloatArray {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(color.toArgb(), hsv)
    return hsv
}

private fun hsvToHex(hue: Float, sat: Float, value: Float): String {
    val argb = AndroidColor.HSVToColor(floatArrayOf(hue.coerceIn(0f, 360f), sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f)))
    return String.format("#%06X", argb and 0xFFFFFF)
}

/**
 * Circular "自定义" swatch button with a rainbow ring border that opens [CustomColorPickerDialog].
 */
@Composable
fun CustomColorSwatchButton(
    currentHex: String,
    isCustomSelected: Boolean,
    size: Dp = 44.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rainbowBrush = remember {
        Brush.sweepGradient(
            listOf(
                Color(0xFFFF5E7E),
                Color(0xFFFFB74D),
                Color(0xFF81C784),
                Color(0xFF4DD0E1),
                Color(0xFF7986CB),
                Color(0xFFBA68C8),
                Color(0xFFFF5E7E)
            )
        )
    }
    val fill = if (isCustomSelected) {
        parseHexColor(currentHex)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val iconTint = if (isCustomSelected) {
        if (fill.luminance() > 0.5f) Color.Black else Color.White
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(2.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(fill)
                .border(
                    width = if (isCustomSelected) 3.dp else 2.dp,
                    brush = rainbowBrush,
                    shape = CircleShape
                )
        ) {
            Icon(
                imageVector = Icons.Rounded.Colorize,
                contentDescription = AppStrings.get(R.string.cmp_colorpicker_13fba9, "自定义主色"),
                tint = iconTint,
                modifier = Modifier.size(if (size >= 42.dp) 20.dp else 18.dp)
            )
        }
        Text(
            text = AppStrings.get(R.string.data_preferences_c49333, "自定义"),
            style = MaterialTheme.typography.labelSmall,
            color = if (isCustomSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

/**
 * Material 3 Expressive custom Monet seed color picker with a 2D Saturation/Brightness pad,
 * Hue spectrum bar, and bidirectional `#RRGGBB` Hex input.
 */
@Composable
fun CustomColorPickerDialog(
    initialHex: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val initialHsv = remember(initialHex) { colorToHsv(parseHexColor(initialHex)) }
    var hue by remember(initialHex) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialHex) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(initialHex) { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember(initialHex) { mutableStateOf(normalizeHexColor(initialHex) ?: "#177C89") }
    var hexError by remember { mutableStateOf(false) }

    val previewHex = remember(hue, saturation, value) { hsvToHex(hue, saturation, value) }
    val previewColor = remember(previewHex) { parseHexColor(previewHex) }
    val onPreview = if (previewColor.luminance() > 0.45f) Color(0xFF161616) else Color.White

    fun syncFromHsv() {
        hexInput = hsvToHex(hue, saturation, value)
        hexError = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                text = AppStrings.get(R.string.cmp_colorpicker_9dc125, "自定义莫奈主色"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Live preview strip
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = previewColor,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = AppStrings.get(R.string.cmp_colorpicker_f95aac, "实时预览"),
                            style = MaterialTheme.typography.labelLarge,
                            color = onPreview,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = previewHex,
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                            color = onPreview,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 2D Saturation x Value pad
                val huePureColor = remember(hue) {
                    Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val w = size.width.coerceAtLeast(1).toFloat()
                                val h = size.height.coerceAtLeast(1).toFloat()
                                saturation = (down.position.x / w).coerceIn(0f, 1f)
                                value = (1f - down.position.y / h).coerceIn(0f, 1f)
                                syncFromHsv()
                                down.consume()
                                drag(down.id) { change ->
                                    saturation = (change.position.x / w).coerceIn(0f, 1f)
                                    value = (1f - change.position.y / h).coerceIn(0f, 1f)
                                    syncFromHsv()
                                    change.consume()
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(brush = Brush.horizontalGradient(listOf(Color.White, huePureColor)))
                        drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                        val cx = saturation * size.width
                        val cy = (1f - value) * size.height
                        drawCircle(
                            color = Color.White,
                            radius = 10.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                        drawCircle(
                            color = previewColor,
                            radius = 7.dp.toPx(),
                            center = Offset(cx, cy)
                        )
                    }
                }

                // Hue spectrum bar
                val hueSpectrum = remember {
                    Brush.horizontalGradient(
                        listOf(
                            Color.Red,
                            Color.Yellow,
                            Color.Green,
                            Color.Cyan,
                            Color.Blue,
                            Color.Magenta,
                            Color.Red
                        )
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .clip(CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val w = size.width.coerceAtLeast(1).toFloat()
                                hue = ((down.position.x / w).coerceIn(0f, 1f)) * 360f
                                syncFromHsv()
                                down.consume()
                                drag(down.id) { change ->
                                    hue = ((change.position.x / w).coerceIn(0f, 1f)) * 360f
                                    syncFromHsv()
                                    change.consume()
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(brush = hueSpectrum)
                        val tx = (hue / 360f).coerceIn(0f, 1f) * size.width
                        drawCircle(
                            color = Color.White,
                            radius = 10.dp.toPx(),
                            center = Offset(tx, size.height / 2f)
                        )
                        drawCircle(
                            color = huePureColor,
                            radius = 7.dp.toPx(),
                            center = Offset(tx, size.height / 2f)
                        )
                    }
                }

                // Bidirectional Hex input
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val cleaned = raw.filterNot { it.isWhitespace() }.take(9)
                        hexInput = cleaned
                        val normalized = normalizeHexColor(cleaned)
                        if (normalized != null) {
                            val parsed = colorToHsv(parseHexColor(normalized))
                            hue = parsed[0]
                            saturation = parsed[1]
                            value = parsed[2]
                            hexError = false
                        } else {
                            hexError = true
                        }
                    },
                    label = { Text(AppStrings.get(R.string.cmp_colorpicker_0e4dbb, "Hex 色值（例如 #177C89）")) },
                    isError = hexError,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalHex = normalizeHexColor(hexInput) ?: previewHex
                    onConfirm(finalHex)
                },
                enabled = !hexError,
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(AppStrings.get(R.string.cmp_colorpicker_32d104, "应用配色"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(AppStrings.get(R.string.cmp_colorpicker_4d0b46, "取消"))
            }
        }
    )
}
