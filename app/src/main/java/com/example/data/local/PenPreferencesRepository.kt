package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.ActiveTool
import com.example.domain.model.EraserConfig
import com.example.domain.model.PenConfig
import com.example.domain.model.PenPreferencesState
import com.example.domain.model.PenType
import com.example.domain.model.ReadingMode
import com.example.domain.model.ShapeConfig
import com.example.domain.model.TextConfig
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.penPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "clinnote_pen_prefs")

class PenPreferencesRepository(private val context: Context) {

    private val prefsKey = stringPreferencesKey("pen_preferences_json")

    val preferencesFlow: Flow<PenPreferencesState> = context.penPrefsDataStore.data.map { prefs ->
        val raw = prefs[prefsKey]
        if (raw.isNullOrBlank()) {
            PenPreferencesState()
        } else {
            AnnotationJsonCodec.decodePrefs(raw) ?: PenPreferencesState()
        }
    }

    suspend fun updatePreferences(transform: (PenPreferencesState) -> PenPreferencesState) {
        context.penPrefsDataStore.edit { prefs ->
            val current = prefs[prefsKey]?.let { AnnotationJsonCodec.decodePrefs(it) } ?: PenPreferencesState()
            val updated = transform(current)
            prefs[prefsKey] = AnnotationJsonCodec.encodePrefs(updated)
        }
    }

    suspend fun setActiveTool(tool: ActiveTool) {
        updatePreferences { it.copy(activeTool = tool) }
    }

    suspend fun selectDrawingPen(penType: PenType) {
        updatePreferences { state ->
            if (penType == PenType.HIGHLIGHTER) {
                state.copy(activeTool = ActiveTool.HIGHLIGHTER)
            } else {
                state.copy(activeTool = ActiveTool.PEN, selectedDrawingPen = penType)
            }
        }
    }

    suspend fun updatePenConfig(penType: PenType, config: PenConfig) {
        updatePreferences { state ->
            val updatedMap = state.penConfigs.toMutableMap().apply {
                put(penType, config.copy(penType = penType))
            }
            val updatedRecent = addRecentColor(state.recentColors, config.colorArgb)
            state.copy(penConfigs = updatedMap, recentColors = updatedRecent)
        }
    }

    suspend fun updateEraserConfig(config: EraserConfig) {
        updatePreferences { it.copy(eraserConfig = config) }
    }

    suspend fun updateShapeConfig(config: ShapeConfig) {
        updatePreferences { state ->
            state.copy(
                shapeConfig = config,
                recentColors = addRecentColor(state.recentColors, config.colorArgb)
            )
        }
    }

    suspend fun updateTextConfig(config: TextConfig) {
        updatePreferences { state ->
            state.copy(
                textConfig = config,
                recentColors = addRecentColor(state.recentColors, config.colorArgb)
            )
        }
    }

    suspend fun setStylusOnlyMode(enabled: Boolean) {
        updatePreferences { it.copy(stylusOnlyMode = enabled) }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        updatePreferences { it.copy(themeMode = mode) }
    }

    suspend fun setDefaultReadingMode(mode: ReadingMode) {
        updatePreferences { it.copy(defaultReadingMode = mode) }
    }

    suspend fun setRestoreLastDocument(enabled: Boolean) {
        updatePreferences { it.copy(restoreLastDocument = enabled) }
    }

    suspend fun setLastOpenedDocumentId(docId: String?) {
        updatePreferences { it.copy(lastOpenedDocumentId = docId) }
    }

    private fun addRecentColor(existing: List<Long>, colorArgb: Long): List<Long> {
        val list = mutableListOf(colorArgb)
        existing.filterTo(list) { it != colorArgb }
        return list.take(8)
    }
}
