package com.anandgaur.healthfitnessai.feature.pose

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.anandgaur.healthfitnessai.core.Constants
import com.anandgaur.healthfitnessai.ui.components.ConfidenceBadge
import com.anandgaur.healthfitnessai.ui.components.GradientButton
import com.anandgaur.healthfitnessai.ui.components.MedicalDisclaimerCard
import com.anandgaur.healthfitnessai.ui.components.UnavailableNotice
import com.anandgaur.healthfitnessai.ui.theme.Amber
import com.anandgaur.healthfitnessai.ui.theme.Coral
import com.anandgaur.healthfitnessai.ui.theme.InkStrong
import com.anandgaur.healthfitnessai.ui.theme.LimeDeep
import com.anandgaur.healthfitnessai.ui.theme.Orange
import com.anandgaur.healthfitnessai.ui.theme.SurfaceWhite
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionStatus
import com.google.accompanist.permissions.rememberPermissionState
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * CameraX [ImageAnalysis.Analyzer] that converts each front-camera frame to an [MPImage] and
 * forwards it to the [PoseLandmarkerManager] for asynchronous live-stream pose detection.
 *
 * Requires the analyzer's output image format to be RGBA_8888 (see [ImageAnalysis.Builder] setup
 * in [WorkoutScreen]) so [ImageProxy.toBitmap] can be used directly without manual YUV conversion.
 */
private class PoseAnalyzer(
    private val manager: PoseLandmarkerManager,
) : ImageAnalysis.Analyzer {

    override fun analyze(image: ImageProxy) {
        try {
            if (!manager.isAvailable()) return

            val raw: Bitmap = image.toBitmap()
            // Rotate the sensor frame to the display's upright orientation BEFORE inference, so the
            // returned landmarks are in the same upright space the preview shows. Without this the
            // skeleton is rotated/offset relative to the person.
            val rotation = image.imageInfo.rotationDegrees
            val bitmap: Bitmap = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            } else {
                raw
            }
            val mpImage: MPImage = BitmapImageBuilder(bitmap).build()
            val timestampMs = System.currentTimeMillis()
            manager.detectAsync(mpImage, timestampMs)
        } catch (e: IllegalStateException) {
            // Frame conversion or detectAsync ordering issue; skip this frame.
        } catch (e: RuntimeException) {
            // Defensive: never let a single bad frame crash the analyzer pipeline.
        } finally {
            image.close()
        }
    }
}

/**
 * Real-time AI form-correction workout screen. Shows a front-camera preview with a colour-coded
 * skeleton overlay, large readable rep/form feedback, an exercise selector, and session controls.
 * Respects the pose kill switch and degrades gracefully when the camera permission or the pose
 * model asset is unavailable.
 */
@OptIn(ExperimentalPermissionsApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(modifier: Modifier = Modifier) {
    val viewModel: PoseViewModel = hiltViewModel()
    val uiState by viewModel.uiState.collectAsState()

    val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA)
    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_FRONT) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .padding(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "AI Form Coach",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.ExtraBold,
            color = InkStrong,
        )

        when {
            uiState.killSwitchOn -> {
                UnavailableNotice(
                    message = "Pose correction is currently disabled. Enable it in settings to use the AI form coach.",
                )
            }

            uiState.modelUnavailable -> {
                UnavailableNotice(
                    message = uiState.errorMessage
                        ?: "Pose model unavailable. Please check that the app assets are up to date.",
                )
            }

            cameraPermissionState.status != PermissionStatus.Granted -> {
                CameraPermissionRequest(
                    shouldShowRationale = cameraPermissionState.status.let {
                        (it as? PermissionStatus.Denied)?.shouldShowRationale ?: false
                    },
                    onRequestPermission = { cameraPermissionState.launchPermissionRequest() },
                )
            }

            else -> {
                ExerciseSelector(
                    selected = uiState.selectedExercise,
                    enabled = !uiState.sessionActive,
                    onSelect = viewModel::selectExercise,
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp)),
                ) {
                    CameraPreviewWithOverlay(
                        manager = viewModel.poseLandmarkerManager,
                        jointStatus = uiState.jointStatus,
                        lensFacing = lensFacing,
                        onFlipCamera = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                                CameraSelector.LENS_FACING_BACK
                            } else {
                                CameraSelector.LENS_FACING_FRONT
                            }
                        },
                        onWorldLandmarks = { world, imageSpace ->
                            viewModel.onLandmarkResult(world, imageSpace)
                        },
                    )
                }

                FeedbackPanel(uiState = uiState)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "Reps: ${uiState.repCount}",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = InkStrong,
                        )
                    }
                    ConfidenceBadge(confidence = uiState.formScore / 100f, label = "form")
                }

                if (uiState.sessionActive) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Coral)
                            .clickable(onClick = viewModel::endSession),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Stop, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.size(8.dp))
                            Text(
                                "End Session",
                                color = Color.White,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                } else {
                    GradientButton(
                        text = "Start Session",
                        onClick = viewModel::startSession,
                        icon = Icons.Default.PlayArrow,
                    )
                }
            }
        }

        MedicalDisclaimerCard(text = Constants.MEDICAL_DISCLAIMER)
    }
}

@Composable
private fun CameraPermissionRequest(
    shouldShowRationale: Boolean,
    onRequestPermission: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Camera access needed",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = InkStrong,
            )
            Text(
                text = if (shouldShowRationale) {
                    "VitalAI uses your front camera on-device to analyze your exercise form in real time. Video is never recorded or uploaded."
                } else {
                    "Grant camera permission to start real-time AI form correction."
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            GradientButton(text = "Grant Camera Permission", onClick = onRequestPermission)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExerciseSelector(
    selected: ExerciseType,
    enabled: Boolean,
    onSelect: (ExerciseType) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ExerciseType.entries) { type ->
            FilterChip(
                selected = type == selected,
                onClick = { if (enabled) onSelect(type) },
                enabled = enabled,
                label = { Text(type.displayName, fontWeight = FontWeight.SemiBold) },
                shape = RoundedCornerShape(50),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = Orange,
                    selectedLabelColor = Color.White,
                    containerColor = SurfaceWhite,
                    labelColor = InkStrong,
                ),
            )
        }
    }
}

@Composable
private fun FeedbackPanel(uiState: PoseUiState) {
    val message = uiState.issues.firstOrNull() ?: uiState.positives.firstOrNull() ?: "Get in position to begin"
    val isIssue = uiState.issues.isNotEmpty()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isIssue) Coral else LimeDeep,
        ),
    ) {
        Text(
            text = message,
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        )
    }
}

/**
 * Hosts the CameraX front-camera preview plus a [Canvas] skeleton overlay drawn on top, using the
 * most recent normalized image-space landmarks mapped to view-space pixel coordinates.
 */
@Composable
private fun CameraPreviewWithOverlay(
    manager: PoseLandmarkerManager,
    jointStatus: Map<Int, JointStatus>,
    lensFacing: Int,
    onFlipCamera: () -> Unit,
    onWorldLandmarks: (List<Vec3>, List<Vec3>) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var previewLandmarks by remember { mutableStateOf<List<Vec3>>(emptyList()) }
    var visibilities by remember { mutableStateOf<List<Float>>(emptyList()) }
    var sourceSize by remember { mutableStateOf(IntSize.Zero) }
    val latestCallback = rememberUpdatedState(onWorldLandmarks)

    val cameraExecutor: ExecutorService = remember { Executors.newSingleThreadExecutor() }
    DisposableEffectShutdown(cameraExecutor)

    val previewView = remember {
        PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
    }

    LaunchedEffect(manager) {
        manager.onResult = { result: PoseLandmarkerResult, mpImage ->
            val imageLm = result.landmarks().firstOrNull()
            val world = result.worldLandmarks().firstOrNull()
                ?.map { lm -> Vec3(lm.x(), lm.y(), lm.z()) } ?: emptyList()
            val imageSpace = imageLm?.map { lm -> Vec3(lm.x(), lm.y(), lm.z()) } ?: emptyList()
            val vis = imageLm?.map { lm -> lm.visibility().orElse(1f) } ?: emptyList()

            sourceSize = IntSize(mpImage.width, mpImage.height)
            previewLandmarks = imageSpace
            visibilities = vis
            latestCallback.value(world, imageSpace)
        }
    }

    // (Re)bind the camera whenever the selected lens changes (front ⇄ back).
    LaunchedEffect(lensFacing) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            val imageAnalysis = ImageAnalysis.Builder()
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { it.setAnalyzer(cameraExecutor, PoseAnalyzer(manager)) }
            val cameraSelector = CameraSelector.Builder()
                .requireLensFacing(lensFacing)
                .build()
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(lifecycleOwner, cameraSelector, preview, imageAnalysis)
            } catch (e: Exception) {
                // Selected lens unavailable or lifecycle gone; ignore.
            }
        }, ContextCompat.getMainExecutor(context))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(modifier = Modifier.fillMaxSize(), factory = { previewView })

        SkeletonOverlay(
            landmarks = previewLandmarks,
            visibilities = visibilities,
            jointStatus = jointStatus,
            sourceWidth = sourceSize.width,
            sourceHeight = sourceSize.height,
            mirror = lensFacing == CameraSelector.LENS_FACING_FRONT,
            modifier = Modifier.fillMaxSize(),
        )

        // Flip front ⇄ back camera.
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
                .size(42.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.38f))
                .clickable(onClick = onFlipCamera),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Filled.Cameraswitch,
                contentDescription = "Switch camera",
                tint = Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun DisposableEffectShutdown(executor: ExecutorService) {
    DisposableEffect(executor) {
        onDispose { executor.shutdown() }
    }
}

/**
 * Draws bones between normalized-image-space landmarks (x/y in 0..1, origin top-left, already
 * mirrored for the front camera by CameraX/MediaPipe's preview transform) scaled to the canvas
 * size. Colour-codes each bone by the worse of its two endpoint [JointStatus] values.
 */
@Composable
private fun SkeletonOverlay(
    landmarks: List<Vec3>,
    visibilities: List<Float>,
    jointStatus: Map<Int, JointStatus>,
    sourceWidth: Int,
    sourceHeight: Int,
    modifier: Modifier = Modifier,
    mirror: Boolean = true,
) {
    Canvas(modifier = modifier) {
        if (landmarks.isEmpty() || sourceWidth <= 0 || sourceHeight <= 0) return@Canvas

        val viewW = size.width
        val viewH = size.height

        // Match PreviewView's default FILL_CENTER: scale the source image to COVER the view and
        // centre-crop, so overlay points land exactly on the previewed body.
        val scale = maxOf(viewW / sourceWidth, viewH / sourceHeight)
        val dx = (viewW - sourceWidth * scale) / 2f
        val dy = (viewH - sourceHeight * scale) / 2f

        // Only draw joints the model is actually confident about, so off-screen / guessed body
        // parts don't clutter the overlay with stray lines.
        fun visible(index: Int): Boolean = (visibilities.getOrNull(index) ?: 1f) >= 0.5f

        fun pointFor(index: Int): Offset? {
            if (!visible(index)) return null
            val lm = landmarks.getOrNull(index) ?: return null
            val sx = lm.x * sourceWidth * scale + dx
            // Front camera preview is mirrored horizontally — flip X in view space to match.
            val px = if (mirror) viewW - sx else sx
            val py = lm.y * sourceHeight * scale + dy
            return Offset(px, py)
        }

        fun colorFor(status: JointStatus?): Color = when (status) {
            JointStatus.BAD -> Coral
            JointStatus.WATCH -> Amber
            JointStatus.GOOD, null -> LimeDeep
        }

        for ((startIdx, endIdx) in PoseLandmarks.CONNECTIONS) {
            val start = pointFor(startIdx) ?: continue
            val end = pointFor(endIdx) ?: continue

            val startStatus = jointStatus[startIdx]
            val endStatus = jointStatus[endIdx]
            val worseStatus = worseOf(startStatus, endStatus)

            drawLine(
                color = colorFor(worseStatus),
                start = start,
                end = end,
                strokeWidth = 8f,
                cap = StrokeCap.Round,
            )
        }

        for (index in landmarks.indices) {
            val point = pointFor(index) ?: continue
            drawCircle(
                color = colorFor(jointStatus[index]),
                radius = 10f,
                center = point,
            )
        }
    }
}

private fun worseOf(a: JointStatus?, b: JointStatus?): JointStatus {
    val rank = { s: JointStatus? -> when (s) { JointStatus.BAD -> 2; JointStatus.WATCH -> 1; else -> 0 } }
    return if (rank(a) >= rank(b)) (a ?: JointStatus.GOOD) else (b ?: JointStatus.GOOD)
}
