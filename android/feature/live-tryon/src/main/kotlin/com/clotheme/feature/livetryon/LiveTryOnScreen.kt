package com.clotheme.feature.livetryon

import android.graphics.BitmapFactory
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.clotheme.core.designsystem.ChampagneGold
import com.clotheme.core.designsystem.EditorialPill
import com.clotheme.core.ml.CameraPoseAndQualityAnalyzer
import com.clotheme.core.ml.CaptureGuidanceState
import com.clotheme.core.model.CaptureMode
import com.clotheme.core.model.ClothingItem
import com.clotheme.core.model.VtonSlot
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Experience B: Isolated real-time pose-anchored garment preview module.
 * Clearly labelled as a Live Preview Approximation with one-tap capture to Photo-Based AI Try-On.
 */
@Composable
fun LiveTryOnScreen(
    wardrobeItems: List<ClothingItem>,
    initialSelectedItem: ClothingItem?,
    onBack: () -> Unit,
    onCaptureForPhotoTryOn: (File, ClothingItem?) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_FRONT) }
    var selectedGarment by remember(initialSelectedItem, wardrobeItems) {
        mutableStateOf(initialSelectedItem ?: wardrobeItems.firstOrNull())
    }
    var guidance by remember { mutableStateOf(CaptureGuidanceState()) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var captureError by remember { mutableStateOf<String?>(null) }

    val garmentBitmap = remember(selectedGarment?.imagePath) {
        selectedGarment?.imagePath?.let { path ->
            runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }

    val analyzer = remember {
        CameraPoseAndQualityAnalyzer(
            context = context,
            captureModeProvider = { CaptureMode.FULL_BODY },
            onGuidanceUpdate = { guidance = it },
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            analyzer.close()
            executor.shutdown()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
            },
            update = { previewView ->
                val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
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
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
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

        // Pose-anchored garment overlay canvas
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val pose = guidance.poseOverlay

            // Compute target torso/garment rect from live MediaPipe pose landmarks or centered fallback
            val slot = selectedGarment?.category?.slot ?: VtonSlot.UPPER_BODY
            val (leftPx, topPx, rectW, rectH) = if (pose != null) {
                val mirror = lensFacing == CameraSelector.LENS_FACING_FRONT
                fun mx(nx: Float) = if (mirror) (1f - nx) * w else nx * w
                val lsx = mx(pose.leftShoulder.x)
                val rsx = mx(pose.rightShoulder.x)
                val lsy = pose.leftShoulder.y * h
                val rsy = pose.rightShoulder.y * h
                val lhy = pose.leftHip.y * h
                val rhy = pose.rightHip.y * h

                val shoulderCenterX = (lsx + rsx) / 2f
                val shoulderW = max(120f, abs(rsx - lsx) * 1.48f)
                val topShoulderY = minOf(lsy, rsy)
                val hipY = maxOf(lhy, rhy)
                val torsoH = max(160f, (hipY - topShoulderY) * 1.25f)

                when (slot) {
                    VtonSlot.LOWER_BODY -> {
                        val bottomH = torsoH * 1.45f
                        listOf(shoulderCenterX - shoulderW * 0.48f, hipY - 24f, shoulderW * 0.96f, bottomH)
                    }
                    VtonSlot.FULL_BODY -> {
                        listOf(shoulderCenterX - shoulderW * 0.52f, topShoulderY - 16f, shoulderW * 1.04f, torsoH * 2.15f)
                    }
                    else -> {
                        listOf(shoulderCenterX - shoulderW * 0.5f, topShoulderY - 18f, shoulderW, torsoH)
                    }
                }
            } else {
                // Smooth fallback silhouette anchor when landmarks aren't yet locked
                val rw = w * 0.46f
                val rh = h * 0.34f
                listOf((w - rw) / 2f, h * 0.28f, rw, rh)
            }

            if (garmentBitmap != null) {
                drawImage(
                    image = garmentBitmap,
                    dstOffset = IntOffset(leftPx.roundToInt(), topPx.roundToInt()),
                    dstSize = IntSize(max(1, rectW.roundToInt()), max(1, rectH.roundToInt())),
                    alpha = 0.86f,
                )
            } else {
                drawRect(
                    color = ChampagneGold.copy(alpha = 0.5f),
                    topLeft = Offset(leftPx, topPx),
                    size = androidx.compose.ui.geometry.Size(rectW, rectH),
                    style = Stroke(width = 3f),
                )
            }
        }

        // Top controls & explicit approximation badge
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(top = 40.dp, start = 16.dp, end = 16.dp),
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

                EditorialPill(
                    text = "LIVE PREVIEW APPROXIMATION",
                    containerColor = Color.Black.copy(alpha = 0.65f),
                    contentColor = ChampagneGold,
                )

                IconButton(
                    onClick = {
                        lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                            CameraSelector.LENS_FACING_BACK
                        } else {
                            CameraSelector.LENS_FACING_FRONT
                        }
                    },
                    modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)),
                ) {
                    Icon(Icons.Default.Cameraswitch, contentDescription = "Switch camera", tint = Color.White)
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.58f),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(
                    text = guidance.instruction,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }

        // Bottom garment selector & one-tap handoff to realistic photo-based AI try-on
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (wardrobeItems.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(wardrobeItems, key = { it.clothingId }) { item ->
                        FilterChip(
                            selected = selectedGarment?.clothingId == item.clothingId,
                            onClick = { selectedGarment = item },
                            label = { Text(item.itemName) },
                        )
                    }
                }
            } else {
                Text(
                    text = "Import garments to your wardrobe to preview them live.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            if (captureError != null) {
                Text(
                    text = captureError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }

            Button(
                onClick = {
                    val capture = imageCapture ?: return@Button
                    val outDir = File(context.filesDir, "captures").apply { mkdirs() }
                    val outFile = File(outDir, "live_capture_${System.currentTimeMillis()}.jpg")
                    val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
                    capture.takePicture(
                        outputOptions,
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                onCaptureForPhotoTryOn(outFile, selectedGarment)
                            }

                            override fun onError(exception: ImageCaptureException) {
                                captureError = "Capture failed: ${exception.message}"
                            }
                        },
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ChampagneGold,
                    contentColor = Color.Black,
                ),
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Capture for Photorealistic AI Try-On", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
