package com.clotheme.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.clotheme.core.designsystem.ChampagneGold
import com.clotheme.core.designsystem.EditorialPrimaryButton
import com.clotheme.core.designsystem.SageSuccess
import com.clotheme.core.ml.CameraPoseAndQualityAnalyzer
import com.clotheme.core.ml.CaptureGuidanceState
import com.clotheme.core.model.CaptureMode
import com.clotheme.core.model.CapturedPerson
import java.io.File
import java.util.concurrent.Executors

@Composable
fun PersonCaptureScreen(
    existingCaptures: List<CapturedPerson>,
    onBack: () -> Unit,
    onCapturedFileConfirmed: (File, CaptureMode) -> Unit,
    onImportedUriConfirmed: (Uri, CaptureMode, Boolean) -> Unit,
    onSelectExistingCapture: (CapturedPerson) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted -> hasCameraPermission = granted }

    var captureMode by remember { mutableStateOf(CaptureMode.FULL_BODY) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashEnabled by remember { mutableStateOf(false) }
    var guidance by remember { mutableStateOf(CaptureGuidanceState()) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var pendingReviewFile by remember { mutableStateOf<File?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var importAsVirtualModel by remember { mutableStateOf(false) }

    val galleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri != null) {
            onImportedUriConfirmed(uri, captureMode, importAsVirtualModel)
        }
    }

    val analyzer = remember {
        CameraPoseAndQualityAnalyzer(
            context = context,
            captureModeProvider = { captureMode },
            onGuidanceUpdate = { guidance = it },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            analyzer.close()
            executor.shutdown()
        }
    }

    // Step B: Photo Review & Retake Confirmation
    if (pendingReviewFile != null) {
        val file = pendingReviewFile!!
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(
                model = file,
                contentDescription = "Captured photo review",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Review Your Photograph",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                )
                Text(
                    text = "Make sure your pose is clear, lighting is even, and you consent to processing this photo for virtual try-on.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            runCatching { file.delete() }
                            pendingReviewFile = null
                        },
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Text("Retake", color = Color.White)
                    }
                    EditorialPrimaryButton(
                        text = "Use Photo",
                        onClick = { onCapturedFileConfirmed(file, captureMode) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        return
    }

    // Step A: Live CameraX Capture with Pose Guide + Virtual Model / Gallery options
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        if (hasCameraPermission) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                },
                update = { previewView ->
                    val providerFuture = ProcessCameraProvider.getInstance(context)
                    providerFuture.addListener({
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                            .setFlashMode(
                                if (flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF,
                            )
                            .build()
                        imageCapture = capture

                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { it.setAnalyzer(executor, analyzer) }

                        val selector = CameraSelector.Builder()
                            .requireLensFacing(lensFacing)
                            .build()

                        runCatching {
                            provider.unbindAll()
                            provider.bindToLifecycle(
                                lifecycleOwner,
                                selector,
                                preview,
                                capture,
                                analysis,
                            )
                        }
                    }, ContextCompat.getMainExecutor(context))
                },
            )

            // Human-body positioning silhouette guide
            Canvas(modifier = Modifier.fillMaxSize()) {
                val guideColor = if (guidance.isReadyToCapture) SageSuccess else ChampagneGold
                val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f), 0f)
                val cx = size.width / 2f
                val headRadius = size.width * 0.085f
                val headCenterY = if (captureMode == CaptureMode.FULL_BODY) size.height * 0.19f else size.height * 0.25f

                // Head guide
                drawCircle(
                    color = guideColor.copy(alpha = 0.85f),
                    radius = headRadius,
                    center = Offset(cx, headCenterY),
                    style = Stroke(width = 4f, pathEffect = dash),
                )
                // Torso / body framing guide
                val bodyTop = headCenterY + headRadius + 16f
                val bodyHeight = if (captureMode == CaptureMode.FULL_BODY) size.height * 0.50f else size.height * 0.34f
                val bodyWidth = size.width * 0.44f
                drawRoundRect(
                    color = guideColor.copy(alpha = 0.85f),
                    topLeft = Offset(cx - bodyWidth / 2f, bodyTop),
                    size = Size(bodyWidth, bodyHeight),
                    cornerRadius = CornerRadius(48f, 48f),
                    style = Stroke(width = 4f, pathEffect = dash),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Camera Permission Needed",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                )
                Text(
                    text = "Grant camera access to capture your photograph, or pick an existing photo / virtual model below.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                )
                EditorialPrimaryButton(
                    text = "Enable Camera",
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                )
            }
        }

        // Top bar: Back, Mode Switcher, Flash, Camera Switch
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 38.dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CaptureMode.entries.forEach { mode ->
                        FilterChip(
                            selected = captureMode == mode,
                            onClick = { captureMode = mode },
                            label = { Text(mode.displayName) },
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = { flashEnabled = !flashEnabled },
                        modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                    ) {
                        Icon(
                            if (flashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = "Flash",
                            tint = Color.White,
                        )
                    }
                    IconButton(
                        onClick = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                CameraSelector.LENS_FACING_FRONT
                            } else {
                                CameraSelector.LENS_FACING_BACK
                            }
                        },
                        modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                    ) {
                        Icon(Icons.Default.Cameraswitch, contentDescription = "Switch camera", tint = Color.White)
                    }
                }
            }

            // Live Guidance Banner
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(
                    text = guidance.instruction,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (guidance.isReadyToCapture) Color(0xFF9BE5B4) else Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        // Bottom controls: Recent Captures/Virtual Models strip + Capture shutter + Gallery/Virtual Model import
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (existingCaptures.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(existingCaptures.take(8), key = { it.captureId }) { cap ->
                        AsyncImage(
                            model = File(cap.originalImagePath),
                            contentDescription = cap.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectExistingCapture(cap) },
                        )
                    }
                }
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Gallery Person Photo
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        importAsVirtualModel = false
                        galleryPicker.launch("image/*")
                    },
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = "Gallery", tint = Color.White)
                    Text("Gallery", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }

                // Shutter Button
                Surface(
                    shape = CircleShape,
                    color = ChampagneGold,
                    modifier = Modifier
                        .size(72.dp)
                        .clickable(enabled = hasCameraPermission && imageCapture != null) {
                            val capture = imageCapture ?: return@clickable
                            val dir = File(context.filesDir, "captures").apply { mkdirs() }
                            val outFile = File(dir, "person_${System.currentTimeMillis()}.jpg")
                            val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
                            capture.takePicture(
                                opts,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        pendingReviewFile = outFile
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        errorMsg = "Photo capture failed: ${exception.message}"
                                    }
                                },
                            )
                        },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                        )
                    }
                }

                // Virtual Model Mode (Section 11)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        importAsVirtualModel = true
                        galleryPicker.launch("image/*")
                    },
                ) {
                    Icon(Icons.Default.Person, contentDescription = "Virtual Model", tint = ChampagneGold)
                    Text("Virtual Model", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
                }
            }
        }
    }
}
