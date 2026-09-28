package com.anandgaur.healthfitnessai.feature.food

import android.Manifest
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.anandgaur.healthfitnessai.core.Constants
import com.anandgaur.healthfitnessai.data.local.entity.NutritionEntry
import com.anandgaur.healthfitnessai.ui.components.ConfidenceBadge
import com.anandgaur.healthfitnessai.ui.components.GradientButton
import com.anandgaur.healthfitnessai.ui.components.MedicalDisclaimerCard
import com.anandgaur.healthfitnessai.ui.components.SectionCard
import com.anandgaur.healthfitnessai.ui.components.UnavailableNotice
import com.anandgaur.healthfitnessai.ui.theme.Hairline
import com.anandgaur.healthfitnessai.ui.theme.InkMuted
import com.anandgaur.healthfitnessai.ui.theme.InkStrong
import com.anandgaur.healthfitnessai.ui.theme.Orange
import com.anandgaur.healthfitnessai.ui.theme.Success
import com.anandgaur.healthfitnessai.ui.theme.SurfaceWhite
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Food capture + recognition screen. Shows a live CameraX preview with a capture button; once a
 * photo is taken, the instant on-device ML Kit tags appear immediately ("Food detected: ..."),
 * then are replaced/augmented by the richer Gemini breakdown (macros, portion, confidence,
 * dietitian disclaimer) in a bottom sheet as soon as it's ready. Never blocks on the network.
 */
@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun FoodScreen(modifier: Modifier = Modifier) {
    val viewModel: FoodViewModel = hiltViewModel()

    val killSwitchEnabled by viewModel.killSwitchEnabled.collectAsState()
    val captureState by viewModel.captureState.collectAsState()
    val immediateTags by viewModel.immediateTags.collectAsState()
    val deepAnalysis by viewModel.deepAnalysis.collectAsState()
    val selectedMealType by viewModel.selectedMealType.collectAsState()
    val showResultSheet by viewModel.showResultSheet.collectAsState()
    val recentEntries by viewModel.recentEntries.collectAsState()

    val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA)

    Box(modifier = modifier.fillMaxSize()) {
        when {
            !killSwitchEnabled -> {
                Box(Modifier.fillMaxSize().padding(16.dp)) {
                    UnavailableNotice(
                        message = "Food recognition is currently turned off. You can re-enable " +
                            "it from AI settings.",
                    )
                }
            }

            !cameraPermissionState.status.isGranted -> {
                CameraPermissionRequest(
                    onRequestPermission = { cameraPermissionState.launchPermissionRequest() },
                )
            }

            else -> {
                Column(Modifier.fillMaxSize()) {
                    MealTypeSelector(
                        selected = selectedMealType,
                        onSelect = viewModel::onMealTypeSelected,
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(24.dp)),
                    ) {
                        CameraPreviewWithCapture(
                            onPhotoCaptured = viewModel::onPhotoCaptured,
                        )
                    }
                    if (recentEntries.isNotEmpty()) {
                        RecentLogStrip(entries = recentEntries.take(10))
                    }
                    Spacer(Modifier.height(96.dp))
                }
            }
        }
    }

    if (showResultSheet) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissResultSheet,
            sheetState = sheetState,
        ) {
            FoodResultSheetContent(
                captureState = captureState,
                immediateTags = immediateTags,
                deepAnalysis = deepAnalysis,
                onSaveItem = viewModel::saveToLog,
            )
        }
    }
}

@Composable
private fun CameraPermissionRequest(
    onRequestPermission: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .padding(bottom = 110.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Orange.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.CameraAlt,
                contentDescription = null,
                modifier = Modifier.size(34.dp),
                tint = Orange,
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "Camera access is needed to identify food from a photo.",
            style = MaterialTheme.typography.bodyLarge,
            color = InkStrong,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        GradientButton(text = "Grant camera permission", onClick = onRequestPermission)
    }
}

@Composable
private fun MealTypeSelector(selected: String, onSelect: (String) -> Unit) {
    val options = listOf("breakfast", "lunch", "dinner", "snack")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (isSelected) Orange else SurfaceWhite)
                    .then(
                        if (isSelected) Modifier
                        else Modifier.border(1.dp, Hairline, RoundedCornerShape(50)),
                    )
                    .clickable { onSelect(option) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    option.replaceFirstChar { it.uppercase() },
                    color = if (isSelected) Color.White else InkStrong,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CameraPreviewWithCapture(onPhotoCaptured: (Bitmap) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraExecutor: Executor = remember { Executors.newSingleThreadExecutor() }

    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var isCapturing by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()

                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }

                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()
                    imageCapture = capture

                    try {
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            capture,
                        )
                    } catch (t: Exception) {
                        Log.e("FoodScreen", "Camera bind failed", t)
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Bottom,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            GradientButton(
                text = if (isCapturing) "Capturing..." else "Analyse food",
                enabled = !isCapturing,
                icon = Icons.Default.CameraAlt,
                onClick = {
                    val capture = imageCapture ?: return@GradientButton
                    isCapturing = true
                    capture.takePicture(
                        cameraExecutor,
                        object : ImageCapture.OnImageCapturedCallback() {
                            override fun onCaptureSuccess(image: ImageProxy) {
                                val bitmap = image.toBitmap()
                                image.close()
                                isCapturing = false
                                if (bitmap != null) {
                                    onPhotoCaptured(bitmap)
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                Log.e("FoodScreen", "Capture failed", exception)
                                isCapturing = false
                            }
                        },
                    )
                },
            )
        }
    }
}

/** Converts a captured [ImageProxy] (JPEG) into a [Bitmap], handling sensor rotation. */
private fun ImageProxy.toBitmap(): Bitmap? {
    return try {
        val buffer = planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val rotation = imageInfo.rotationDegrees
        if (rotation == 0) {
            bitmap
        } else {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }
    } catch (t: Throwable) {
        null
    }
}

@Composable
private fun FoodResultSheetContent(
    captureState: FoodCaptureState,
    immediateTags: List<FoodTag>,
    deepAnalysis: FoodAnalysis?,
    onSaveItem: (FoodItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Food analysis",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = InkStrong,
            )
        }

        if (immediateTags.isNotEmpty() && deepAnalysis == null) {
            item {
                SectionCard(title = "Food detected") {
                    Text(
                        text = immediateTags.joinToString(", ") { it.label },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    ConfidenceBadge(
                        confidence = immediateTags.maxOf { it.confidence },
                        label = "on-device confidence",
                    )
                }
            }
        }

        when (captureState) {
            is FoodCaptureState.Tagging -> item { LoadingRow(text = "Detecting food...") }
            is FoodCaptureState.Analysing -> item {
                LoadingRow(text = "Getting a detailed nutrition breakdown...")
            }
            is FoodCaptureState.Error -> item {
                UnavailableNotice(
                    message = "Detailed analysis unavailable: ${captureState.message}",
                )
            }
            else -> Unit
        }

        deepAnalysis?.let { analysis ->
            item {
                SectionCard(
                    title = "Overall",
                    trailing = {
                        ConfidenceBadge(
                            confidence = analysis.identificationConfidence,
                            label = "confident",
                        )
                    },
                ) {
                    Text(
                        text = "Meal: ${analysis.mealType.replaceFirstChar { it.uppercase() }}  " +
                            "• Total: ${analysis.totalCalories} kcal",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (analysis.notes.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = analysis.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = InkMuted,
                        )
                    }
                }
            }

            items(analysis.foodItems) { item ->
                FoodItemCard(item = item, onSave = { onSaveItem(item) })
            }

            item {
                MedicalDisclaimerCard(text = Constants.DIETITIAN_DISCLAIMER)
            }
        }
    }
}

@Composable
private fun LoadingRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun FoodItemCard(item: FoodItem, onSave: () -> Unit) {
    var saved by remember(item) { mutableStateOf(false) }

    SectionCard(
        title = "${item.name} — ${(item.confidence.coerceIn(0f, 1f) * 100).toInt()}% confident",
        trailing = { ConfidenceBadge(confidence = item.confidence) },
    ) {
        Text(text = item.portionEstimate, style = MaterialTheme.typography.bodyMedium)
        Divider(modifier = Modifier.padding(vertical = 4.dp))
        MacroRow("Calories", "${item.calories} kcal")
        MacroRow("Protein", "${item.protein} g")
        MacroRow("Carbs", "${item.carbs} g")
        MacroRow("Fat", "${item.fat} g")
        MacroRow("Fibre", "${item.fibre} g")
        Spacer(Modifier.height(6.dp))
        if (saved) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = Success,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Saved to nutrition log",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted,
                    fontWeight = FontWeight.Medium,
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, Orange, RoundedCornerShape(50))
                    .clickable { onSave(); saved = true }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Save to nutrition log",
                    color = Orange,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun MacroRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall)
        Text(text = value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

/** Compact strip of the most recent saved nutrition-log entries, shown under the camera. */
@Composable
private fun RecentLogStrip(entries: List<NutritionEntry>) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = SurfaceWhite,
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = "Recently logged",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = InkStrong,
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(entries) { entry ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Orange.copy(alpha = 0.08f),
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text(
                                text = entry.foodName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = InkStrong,
                            )
                            Text(
                                text = "${entry.calories} kcal • ${entry.mealType}",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkMuted,
                            )
                        }
                    }
                }
            }
        }
    }
}
