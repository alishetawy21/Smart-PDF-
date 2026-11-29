package com.example.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.model.ActiveTool
import com.example.domain.model.EraserMode
import com.example.domain.model.PenConfig
import com.example.domain.model.PenPreferencesState
import com.example.domain.model.PenType
import com.example.domain.model.ShapeType
import com.example.ui.theme.MedicalPaletteColors
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnnotationSettingsSheet(
    preferences: PenPreferencesState,
    onDismiss: () -> Unit,
    onSelectPenType: (PenType) -> Unit,
    onUpdatePenColor: (Long) -> Unit,
    onUpdatePenWidth: (Float) -> Unit,
    onUpdatePenOpacity: (Float) -> Unit,
    onApplyPreset: (PenType, Long, Float, Float) -> Unit,
    onUpdateEraser: (EraserMode?, Float?) -> Unit,
    onUpdateShape: (ShapeType?, Long?, Float?, Float?, Boolean?) -> Unit,
    onUpdateText: (Long?, Float?, Boolean?) -> Unit,
    onSetStylusOnlyMode: (Boolean) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showCustomColorPicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header + Palm Rejection Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = when (preferences.activeTool) {
                            ActiveTool.ERASER -> "Eraser Studio"
                            ActiveTool.SHAPES -> "Shape Studio"
                            ActiveTool.TEXT -> "Text Annotation Style"
                            ActiveTool.HIGHLIGHTER -> "Highlighter Studio"
                            else -> "Pen Studio"
                        },
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Settings save automatically per tool",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Palm Rejection / Finger-vs-Stylus control
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Stylus-Only Drawing (Palm Rejection)",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = if (preferences.stylusOnlyMode) {
                                "Finger scrolls & zooms; stylus draws"
                            } else {
                                "1 finger draws; 2 fingers pan & zoom"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.stylusOnlyMode,
                        onCheckedChange = onSetStylusOnlyMode,
                        modifier = Modifier.testTag("stylus_only_switch")
                    )
                }
            }

            when (preferences.activeTool) {
                ActiveTool.ERASER -> {
                    val eraser = preferences.eraserConfig
                    Text("Eraser Mode", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EraserMode.entries.forEach { mode ->
                            FilterChip(
                                selected = eraser.mode == mode,
                                onClick = { onUpdateEraser(mode, null) },
                                label = { Text(mode.displayName) },
                                modifier = Modifier.testTag("eraser_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = if (eraser.mode == EraserMode.STROKE) {
                            "Removes complete annotation strokes touched by the eraser."
                        } else {
                            "Removes only the exact stroke portions touched by the eraser."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Eraser Size", style = MaterialTheme.typography.labelLarge)
                        Text("${eraser.sizePx.roundToInt()} px", style = MaterialTheme.typography.labelSmall)
                    }
                    Slider(
                        value = eraser.sizePx,
                        onValueChange = { onUpdateEraser(null, it) },
                        valueRange = 8f..64f
                    )
                }

                ActiveTool.SHAPES -> {
                    val shapeCfg = preferences.shapeConfig
                    Text("Shape Geometry", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ShapeType.entries.forEach { st ->
                            FilterChip(
                                selected = shapeCfg.shapeType == st,
                                onClick = { onUpdateShape(st, null, null, null, null) },
                                label = { Text(st.displayName) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Fill Interior", style = MaterialTheme.typography.labelLarge)
                        Switch(
                            checked = shapeCfg.filled,
                            onCheckedChange = { onUpdateShape(null, null, null, null, it) }
                        )
                    }

                    LabeledSlider(
                        label = "Stroke Width",
                        valueLabel = "${String.format("%.1f", shapeCfg.strokeWidthPx)} px",
                        value = shapeCfg.strokeWidthPx,
                        range = 1f..14f,
                        onValueChange = { onUpdateShape(null, null, it, null, null) }
                    )

                    ColorPaletteSection(
                        selectedColor = shapeCfg.colorArgb,
                        recentColors = preferences.recentColors,
                        onSelectColor = { onUpdateShape(null, it, null, null, null) },
                        onOpenCustomPicker = { showCustomColorPicker = true }
                    )
                }

                ActiveTool.TEXT -> {
                    val textCfg = preferences.textConfig
                    LabeledSlider(
                        label = "Font Size",
                        valueLabel = "${textCfg.fontSizeSp.roundToInt()} sp",
                        value = textCfg.fontSizeSp,
                        range = 10f..26f,
                        onValueChange = { onUpdateText(null, it, null) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sticky Note Card Background", style = MaterialTheme.typography.labelLarge)
                        Switch(
                            checked = textCfg.hasCardBackground,
                            onCheckedChange = { onUpdateText(null, null, it) }
                        )
                    }
                    ColorPaletteSection(
                        selectedColor = textCfg.colorArgb,
                        recentColors = preferences.recentColors,
                        onSelectColor = { onUpdateText(it, null, null) },
                        onOpenCustomPicker = { showCustomColorPicker = true }
                    )
                }

                else -> {
                    // PEN or HIGHLIGHTER Studio
                    val currentPenType = if (preferences.activeTool == ActiveTool.HIGHLIGHTER) {
                        PenType.HIGHLIGHTER
                    } else {
                        preferences.selectedDrawingPen
                    }
                    val activeConfig = preferences.penConfigs[currentPenType] ?: PenConfig(currentPenType)

                    Text("Pen Style (Independent Memory)", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PenType.entries.forEach { penType ->
                            val penCfg = preferences.penConfigs[penType] ?: PenConfig(penType)
                            FilterChip(
                                selected = currentPenType == penType,
                                onClick = { onSelectPenType(penType) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(penCfg.colorArgb))
                                    )
                                },
                                label = { Text(penType.displayName) },
                                modifier = Modifier.testTag("pen_chip_${penType.name.lowercase()}")
                            )
                        }
                    }

                    // Live Stroke Preview Canvas
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    ) {
                        Box(contentAlignment = Alignment.CenterStart) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(68.dp)
                                    .padding(horizontal = 20.dp)
                            ) {
                                val path = Path()
                                val steps = 60
                                for (i in 0..steps) {
                                    val t = i / steps.toFloat()
                                    val x = t * size.width
                                    val y = size.height / 2f + sin(t * 2f * Math.PI).toFloat() * (size.height * 0.22f)
                                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                }
                                drawPath(
                                    path = path,
                                    color = Color(activeConfig.colorArgb).copy(alpha = activeConfig.opacity),
                                    style = Stroke(
                                        width = activeConfig.strokeWidthPx.coerceAtLeast(1f) * 1.5f,
                                        cap = if (currentPenType == PenType.HIGHLIGHTER) StrokeCap.Square else StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                            Text(
                                text = "${currentPenType.displayName} • ${String.format("%.1f", activeConfig.strokeWidthPx)} px • ${(activeConfig.opacity * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(end = 10.dp, bottom = 6.dp)
                            )
                        }
                    }

                    val widthRange = if (currentPenType == PenType.HIGHLIGHTER) 4f..32f else 0.8f..18f
                    LabeledSlider(
                        label = "Stroke Thickness",
                        valueLabel = "${String.format("%.1f", activeConfig.strokeWidthPx)} px",
                        value = activeConfig.strokeWidthPx.coerceIn(widthRange.start, widthRange.endInclusive),
                        range = widthRange,
                        onValueChange = onUpdatePenWidth
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val quickWidths = if (currentPenType == PenType.HIGHLIGHTER) {
                            listOf(8f, 12f, 18f, 24f)
                        } else {
                            listOf(1.5f, 2.0f, 3.5f, 6.0f)
                        }
                        quickWidths.forEach { w ->
                            FilterChip(
                                selected = kotlin.math.abs(activeConfig.strokeWidthPx - w) < 0.25f,
                                onClick = { onUpdatePenWidth(w) },
                                label = { Text("${w.toString().removeSuffix(".0")} px") }
                            )
                        }
                    }

                    LabeledSlider(
                        label = "Opacity",
                        valueLabel = "${(activeConfig.opacity * 100).roundToInt()}%",
                        value = activeConfig.opacity,
                        range = 0.1f..1.0f,
                        onValueChange = onUpdatePenOpacity
                    )

                    ColorPaletteSection(
                        selectedColor = activeConfig.colorArgb,
                        recentColors = preferences.recentColors,
                        onSelectColor = onUpdatePenColor,
                        onOpenCustomPicker = { showCustomColorPicker = true }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Clinical Presets", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { onApplyPreset(PenType.BALLPOINT, 0xFF0F172A, 2.0f, 1.0f) }) {
                            Text("Fine Black 2px")
                        }
                        OutlinedButton(onClick = { onApplyPreset(PenType.FOUNTAIN, 0xFF1E3A8A, 3.5f, 1.0f) }) {
                            Text("Clinical Blue 3.5px")
                        }
                        OutlinedButton(onClick = { onApplyPreset(PenType.BRUSH, 0xFFDC2626, 4.5f, 1.0f) }) {
                            Text("Arterial Red")
                        }
                        OutlinedButton(onClick = { onApplyPreset(PenType.HIGHLIGHTER, 0xFFFACC15, 12.0f, 0.35f) }) {
                            Text("Yellow 35%")
                        }
                    }
                }
            }
        }
    }

    if (showCustomColorPicker) {
        val initial = when (preferences.activeTool) {
            ActiveTool.SHAPES -> preferences.shapeConfig.colorArgb
            ActiveTool.TEXT -> preferences.textConfig.colorArgb
            else -> preferences.activePenConfig.colorArgb
        }
        CustomColorPickerDialog(
            initialColorArgb = initial,
            onDismiss = { showCustomColorPicker = false },
            onColorConfirmed = { chosen ->
                showCustomColorPicker = false
                when (preferences.activeTool) {
                    ActiveTool.SHAPES -> onUpdateShape(null, chosen, null, null, null)
                    ActiveTool.TEXT -> onUpdateText(chosen, null, null)
                    else -> onUpdatePenColor(chosen)
                }
            }
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge)
            Text(valueLabel, style = MaterialTheme.typography.labelSmall)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPaletteSection(
    selectedColor: Long,
    recentColors: List<Long>,
    onSelectColor: (Long) -> Unit,
    onOpenCustomPicker: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (recentColors.isNotEmpty()) {
            Text("Recently Used", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                recentColors.take(7).forEach { colorVal ->
                    ColorSwatch(
                        colorArgb = colorVal,
                        selected = colorVal == selectedColor,
                        onClick = { onSelectColor(colorVal) }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Color Palette", style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = onOpenCustomPicker) {
                Icon(Icons.Default.Palette, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Custom Color")
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MedicalPaletteColors.forEach { colorVal ->
                ColorSwatch(
                    colorArgb = colorVal,
                    selected = colorVal == selectedColor,
                    onClick = { onSelectColor(colorVal) }
                )
            }
        }
    }
}

@Composable
private fun ColorSwatch(
    colorArgb: Long,
    selected: Boolean,
    onClick: () -> Unit
) {
    val color = Color(colorArgb)
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            val luminance = (color.red * 0.299f + color.green * 0.587f + color.blue * 0.114f)
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected color",
                tint = if (luminance > 0.65f) Color.Black else Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun CustomColorPickerDialog(
    initialColorArgb: Long,
    onDismiss: () -> Unit,
    onColorConfirmed: (Long) -> Unit
) {
    val initial = Color(initialColorArgb)
    var red by remember { mutableFloatStateOf(initial.red * 255f) }
    var green by remember { mutableFloatStateOf(initial.green * 255f) }
    var blue by remember { mutableFloatStateOf(initial.blue * 255f) }

    val previewColor = Color(red.roundToInt(), green.roundToInt(), blue.roundToInt())
    val hexString = String.format("#%02X%02X%02X", red.roundToInt(), green.roundToInt(), blue.roundToInt())

    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom Pen Color") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(previewColor)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                    )
                    OutlinedTextField(
                        value = hexString,
                        onValueChange = { input ->
                            val clean = input.trim().removePrefix("#")
                            if (clean.length == 6) {
                                clean.toLongOrNull(16)?.let { rgb ->
                                    red = ((rgb shr 16) and 0xFF).toFloat()
                                    green = ((rgb shr 8) and 0xFF).toFloat()
                                    blue = (rgb and 0xFF).toFloat()
                                }
                            }
                        },
                        label = { Text("Hex") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                LabeledSlider("Red", "${red.roundToInt()}", red, 0f..255f) { red = it }
                LabeledSlider("Green", "${green.roundToInt()}", green, 0f..255f) { green = it }
                LabeledSlider("Blue", "${blue.roundToInt()}", blue, 0f..255f) { blue = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val argb = (0xFF000000L or (previewColor.toArgb().toLong() and 0x00FFFFFFL))
                onColorConfirmed(argb)
            }) { Text("Apply") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
