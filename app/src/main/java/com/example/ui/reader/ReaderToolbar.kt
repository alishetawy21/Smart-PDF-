package com.example.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.ActiveTool
import com.example.domain.model.PenPreferencesState
import com.example.domain.model.PenType

@Composable
fun ReaderTwoRowToolbar(
    documentTitle: String,
    currentPage: Int,
    pageCount: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    isBookmarked: Boolean,
    isSearchOpen: Boolean,
    preferences: PenPreferencesState,
    onBack: () -> Unit,
    onTitleClick: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenMoreOptions: () -> Unit,
    onSelectTool: (ActiveTool) -> Unit,
    onOpenAnnotationSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        tonalElevation = 2.dp,
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
        ) {
            // ROW ONE: MAIN NAVIGATION AND DOCUMENT CONTROLS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TooltipIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    tooltip = stringResource(R.string.action_back),
                    onClick = onBack,
                    testTag = "reader_back_button"
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onTitleClick)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = documentTitle,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "${currentPage + 1}/$pageCount",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                TooltipIconButton(
                    icon = Icons.AutoMirrored.Filled.Undo,
                    tooltip = stringResource(R.string.action_undo),
                    enabled = canUndo,
                    onClick = onUndo,
                    testTag = "reader_undo_button"
                )

                TooltipIconButton(
                    icon = Icons.AutoMirrored.Filled.Redo,
                    tooltip = stringResource(R.string.action_redo),
                    enabled = canRedo,
                    onClick = onRedo,
                    testTag = "reader_redo_button"
                )

                TooltipIconButton(
                    icon = Icons.Default.Search,
                    tooltip = stringResource(R.string.action_search),
                    selected = isSearchOpen,
                    onClick = onToggleSearch,
                    testTag = "reader_search_button"
                )

                TooltipIconButton(
                    icon = if (isBookmarked) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                    tooltip = stringResource(R.string.action_bookmark),
                    selected = isBookmarked,
                    tintOverride = if (isBookmarked) MaterialTheme.colorScheme.secondary else null,
                    onClick = onToggleBookmark,
                    testTag = "reader_bookmark_button"
                )

                TooltipIconButton(
                    icon = Icons.Default.MoreVert,
                    tooltip = stringResource(R.string.action_more_options),
                    onClick = onOpenMoreOptions,
                    testTag = "reader_more_button"
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.75.dp)

            // ROW TWO: ANNOTATION TOOLBAR (Icons & symbols only + long-press tooltips)
            val activePen = preferences.penConfigs[preferences.selectedDrawingPen]
                ?: com.example.domain.model.PenConfig(preferences.selectedDrawingPen)
            val highlighterCfg = preferences.penConfigs[PenType.HIGHLIGHTER]
                ?: com.example.domain.model.PenConfig(PenType.HIGHLIGHTER)

            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier.fillMaxWidth()
            ) {
                val availableWidth = maxWidth
                val isUltraNarrow = availableWidth < 310.dp
                val rowModifier = if (isUltraNarrow) {
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                }

                Row(
                    modifier = rowModifier,
                    horizontalArrangement = if (availableWidth >= 560.dp) {
                        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    } else {
                        Arrangement.SpaceEvenly
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val itemModifier = if (!isUltraNarrow && availableWidth < 560.dp) {
                        Modifier.weight(1f)
                    } else {
                        Modifier.width(46.dp)
                    }

                    AnnotationToolIconButton(
                        icon = Icons.Default.Create,
                        tooltip = "${preferences.selectedDrawingPen.displayName} Pen (${activePen.strokeWidthPx.toInt()} px)",
                        selected = preferences.activeTool == ActiveTool.PEN,
                        accentColor = Color(activePen.colorArgb),
                        showColorDot = true,
                        onClick = {
                            if (preferences.activeTool == ActiveTool.PEN) {
                                onOpenAnnotationSettings()
                            } else {
                                onSelectTool(ActiveTool.PEN)
                            }
                        },
                        testTag = "tool_pen",
                        modifier = itemModifier
                    )

                    AnnotationToolIconButton(
                        icon = Icons.Default.BorderColor,
                        tooltip = stringResource(R.string.tool_highlighter),
                        selected = preferences.activeTool == ActiveTool.HIGHLIGHTER,
                        accentColor = Color(highlighterCfg.colorArgb),
                        showColorDot = true,
                        onClick = {
                            if (preferences.activeTool == ActiveTool.HIGHLIGHTER) {
                                onOpenAnnotationSettings()
                            } else {
                                onSelectTool(ActiveTool.HIGHLIGHTER)
                            }
                        },
                        testTag = "tool_highlighter",
                        modifier = itemModifier
                    )

                    AnnotationToolIconButton(
                        icon = Icons.Default.AutoFixNormal,
                        tooltip = "${stringResource(R.string.tool_eraser)} (${preferences.eraserConfig.mode.displayName})",
                        selected = preferences.activeTool == ActiveTool.ERASER,
                        onClick = {
                            if (preferences.activeTool == ActiveTool.ERASER) {
                                onOpenAnnotationSettings()
                            } else {
                                onSelectTool(ActiveTool.ERASER)
                            }
                        },
                        testTag = "tool_eraser",
                        modifier = itemModifier
                    )

                    AnnotationToolIconButton(
                        icon = Icons.Default.Gesture,
                        tooltip = stringResource(R.string.tool_lasso),
                        selected = preferences.activeTool == ActiveTool.LASSO,
                        onClick = { onSelectTool(ActiveTool.LASSO) },
                        testTag = "tool_lasso",
                        modifier = itemModifier
                    )

                    AnnotationToolIconButton(
                        icon = Icons.Default.TextFields,
                        tooltip = stringResource(R.string.tool_text),
                        selected = preferences.activeTool == ActiveTool.TEXT,
                        accentColor = Color(preferences.textConfig.colorArgb),
                        showColorDot = preferences.activeTool == ActiveTool.TEXT,
                        onClick = { onSelectTool(ActiveTool.TEXT) },
                        testTag = "tool_text",
                        modifier = itemModifier
                    )

                    AnnotationToolIconButton(
                        icon = Icons.Default.Category,
                        tooltip = "${stringResource(R.string.tool_shapes)} (${preferences.shapeConfig.shapeType.displayName})",
                        selected = preferences.activeTool == ActiveTool.SHAPES,
                        accentColor = Color(preferences.shapeConfig.colorArgb),
                        showColorDot = preferences.activeTool == ActiveTool.SHAPES,
                        onClick = {
                            if (preferences.activeTool == ActiveTool.SHAPES) {
                                onOpenAnnotationSettings()
                            } else {
                                onSelectTool(ActiveTool.SHAPES)
                            }
                        },
                        testTag = "tool_shapes",
                        modifier = itemModifier
                    )

                    AnnotationToolIconButton(
                        icon = Icons.Default.AddPhotoAlternate,
                        tooltip = stringResource(R.string.tool_image),
                        selected = preferences.activeTool == ActiveTool.IMAGE,
                        onClick = { onSelectTool(ActiveTool.IMAGE) },
                        testTag = "tool_image",
                        modifier = itemModifier
                    )

                    AnnotationToolIconButton(
                        icon = Icons.Default.PanTool,
                        tooltip = stringResource(R.string.tool_hand),
                        selected = preferences.activeTool == ActiveTool.HAND,
                        onClick = { onSelectTool(ActiveTool.HAND) },
                        testTag = "tool_hand",
                        modifier = itemModifier
                    )

                    AnnotationToolIconButton(
                        icon = Icons.Default.Tune,
                        tooltip = stringResource(R.string.tool_settings),
                        selected = false,
                        onClick = onOpenAnnotationSettings,
                        testTag = "tool_settings",
                        modifier = itemModifier
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.75.dp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TooltipIconButton(
    icon: ImageVector,
    tooltip: String,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true,
    selected: Boolean = false,
    tintOverride: Color? = null
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState()
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier
                .size(40.dp)
                .testTag(testTag)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tooltip,
                modifier = Modifier.size(20.dp),
                tint = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
                    tintOverride != null -> tintOverride
                    selected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AnnotationToolIconButton(
    icon: ImageVector,
    tooltip: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    accentColor: Color? = null,
    showColorDot: Boolean = false
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(tooltip) } },
        state = rememberTooltipState()
    ) {
        val bgColor = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        }
        val iconTint = if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }

        Box(
            modifier = modifier
                .height(42.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(bgColor)
                .then(
                    if (selected) {
                        Modifier.border(
                            1.25.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            RoundedCornerShape(10.dp)
                        )
                    } else Modifier
                )
                .clickable(onClick = onClick)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = tooltip,
                modifier = Modifier.size(20.dp),
                tint = iconTint
            )
            if (showColorDot && accentColor != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                        .border(1.dp, MaterialTheme.colorScheme.surface, CircleShape)
                )
            }
        }
    }
}
