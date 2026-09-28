package com.anandgaur.healthfitnessai.feature.food

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anandgaur.healthfitnessai.core.AiFeatureFlags
import com.anandgaur.healthfitnessai.data.local.entity.NutritionEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import android.content.Context
import com.anandgaur.healthfitnessai.domain.repository.HealthRepository
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

/**
 * Lifecycle of a single food-capture-to-result flow.
 */
sealed interface FoodCaptureState {
    /** Nothing captured yet — showing the live camera preview. */
    data object Idle : FoodCaptureState

    /** ML Kit on-device tagging is running (near-instant). */
    data object Tagging : FoodCaptureState

    /** On-device tags are in and shown to the user; Gemini deep analysis is now running. */
    data object Analysing : FoodCaptureState

    /** Gemini deep analysis completed successfully. */
    data object Result : FoodCaptureState

    /** Gemini deep analysis failed (network, parsing, disabled, etc.); on-device tags still stand. */
    data class Error(val message: String) : FoodCaptureState
}

@HiltViewModel
class FoodViewModel @Inject constructor(
    private val repository: HealthRepository,
    private val flags: AiFeatureFlags,
    private val immediateTagger: ImmediateTagger,
    private val foodAnalyser: FoodAnalyser,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    private val _captureState = MutableStateFlow<FoodCaptureState>(FoodCaptureState.Idle)
    val captureState: StateFlow<FoodCaptureState> = _captureState.asStateFlow()

    private val _immediateTags = MutableStateFlow<List<FoodTag>>(emptyList())
    val immediateTags: StateFlow<List<FoodTag>> = _immediateTags.asStateFlow()

    private val _deepAnalysis = MutableStateFlow<FoodAnalysis?>(null)
    val deepAnalysis: StateFlow<FoodAnalysis?> = _deepAnalysis.asStateFlow()

    private val _selectedMealType = MutableStateFlow(defaultMealTypeForNow())
    val selectedMealType: StateFlow<String> = _selectedMealType.asStateFlow()

    private val _showResultSheet = MutableStateFlow(false)
    val showResultSheet: StateFlow<Boolean> = _showResultSheet.asStateFlow()

    /** Kill switch state — the UI hides/disables capture entirely when this is false. */
    val killSwitchEnabled: StateFlow<Boolean> = flags.foodEnabled

    /** Recent nutrition log entries, most-recent-first, for the log section under the camera. */
    val recentEntries: StateFlow<List<NutritionEntry>> = repository.observeNutritionEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun onMealTypeSelected(mealType: String) {
        _selectedMealType.value = mealType
    }

    fun dismissResultSheet() {
        _showResultSheet.value = false
        _captureState.value = FoodCaptureState.Idle
        _immediateTags.value = emptyList()
        _deepAnalysis.value = null
    }

    /**
     * Called the instant a photo is captured from the camera. Runs the near-instant on-device
     * [ImmediateTagger] first so the user gets immediate "food detected" feedback, then kicks off
     * the slower Gemini [FoodAnalyser] call in the background — the camera / capture button is
     * never blocked waiting on the network call.
     *
     * We do BOTH: run the analyser directly in [viewModelScope] so the currently-visible UI can
     * show a result this session, AND enqueue [FoodAnalysisWorker] as a durable background
     * fallback so the analysis still completes and gets saved even if the process dies or the
     * app is backgrounded before the in-memory call finishes.
     */
    fun onPhotoCaptured(bitmap: Bitmap) {
        if (!flags.isFoodEnabled()) {
            _captureState.value = FoodCaptureState.Error("Food AI is currently disabled.")
            return
        }

        _showResultSheet.value = true
        _captureState.value = FoodCaptureState.Tagging
        _immediateTags.value = emptyList()
        _deepAnalysis.value = null

        viewModelScope.launch {
            // Stage 1: instant on-device tagging.
            val tags = try {
                immediateTagger.tag(bitmap)
            } catch (t: Throwable) {
                emptyList()
            }
            _immediateTags.value = tags
            _captureState.value = FoodCaptureState.Analysing

            // Durable background fallback: cache the frame to disk and enqueue a worker so the
            // analysis survives process death even if the in-memory call below doesn't finish.
            val cachedPath = cacheBitmapForWorker(bitmap)
            if (cachedPath != null) {
                FoodAnalysisWorker.enqueue(context, cachedPath, _selectedMealType.value)
            }

            // Stage 2: deep Gemini analysis, visible in this session.
            val result = foodAnalyser.analyse(bitmap)
            result.fold(
                onSuccess = { analysis ->
                    _deepAnalysis.value = analysis
                    _captureState.value = FoodCaptureState.Result
                },
                onFailure = { error ->
                    _captureState.value = FoodCaptureState.Error(
                        error.message ?: "Could not analyse this photo. Please try again.",
                    )
                },
            )
        }
    }

    /** Persists a single identified [FoodItem] to the nutrition log. */
    fun saveToLog(item: FoodItem) {
        viewModelScope.launch {
            repository.saveNutritionEntry(
                item.toNutritionEntry(
                    timestamp = System.currentTimeMillis(),
                    mealType = _selectedMealType.value,
                ),
            )
        }
    }

    private fun cacheBitmapForWorker(bitmap: Bitmap): String? = try {
        val dir = File(context.cacheDir, "food_captures").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        file.absolutePath
    } catch (t: Throwable) {
        null
    }

    private fun defaultMealTypeForNow(): String {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..10 -> "breakfast"
            in 11..15 -> "lunch"
            in 16..21 -> "dinner"
            else -> "snack"
        }
    }
}
