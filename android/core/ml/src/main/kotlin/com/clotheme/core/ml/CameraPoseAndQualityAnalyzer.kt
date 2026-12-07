package com.clotheme.core.ml

import android.content.Context
import android.graphics.PointF
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.clotheme.core.model.CaptureMode
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import kotlin.math.abs

enum class LightingQuality(val label: String) {
    TOO_DARK("Move to an area with sufficient lighting."),
    OPTIMAL("Lighting looks great"),
    OVEREXPOSED("Step away from harsh direct backlight."),
}

/**
 * Normalized [0..1] body landmarks detected on-device via MediaPipe Pose Landmarker.
 */
data class BodyPoseOverlay(
    val leftShoulder: PointF,
    val rightShoulder: PointF,
    val leftHip: PointF,
    val rightHip: PointF,
    val nose: PointF? = null,
    val leftAnkle: PointF? = null,
    val rightAnkle: PointF? = null,
    val allPoints: List<PointF> = emptyList(),
)

data class CaptureGuidanceState(
    val lightingQuality: LightingQuality = LightingQuality.OPTIMAL,
    val meanLuma: Float = 128f,
    val personDetected: Boolean = false,
    val isBodyFramed: Boolean = false,
    val isReadyToCapture: Boolean = false,
    val instruction: String = "Stand upright and face the camera.",
    val poseOverlay: BodyPoseOverlay? = null,
    val mediaPipeActive: Boolean = false,
)

/**
 * Real-time CameraX analyzer for lighting quality, framing validation, and MediaPipe Pose Landmarker.
 */
class CameraPoseAndQualityAnalyzer(
    context: Context,
    private val captureModeProvider: () -> CaptureMode,
    private val onGuidanceUpdate: (CaptureGuidanceState) -> Unit,
) : ImageAnalysis.Analyzer {

    private var poseLandmarker: PoseLandmarker? = null
    private var lastAnalyzedMs: Long = 0L

    init {
        poseLandmarker = runCatching {
            val modelAsset = "pose_landmarker_lite.task"
            context.assets.open(modelAsset).close()
            val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetPath(modelAsset).build())
                .setRunningMode(RunningMode.IMAGE)
                .setNumPoses(1)
                .setMinPoseDetectionConfidence(0.45f)
                .setMinPosePresenceConfidence(0.45f)
                .build()
            PoseLandmarker.createFromOptions(context, options)
        }.getOrNull()
    }

    override fun analyze(image: ImageProxy) {
        val now = System.currentTimeMillis()
        if (now - lastAnalyzedMs < 180L) {
            image.close()
            return
        }
        lastAnalyzedMs = now

        try {
            val luma = computeMeanLuma(image)
            val lighting = when {
                luma < 52f -> LightingQuality.TOO_DARK
                luma > 225f -> LightingQuality.OVEREXPOSED
                else -> LightingQuality.OPTIMAL
            }

            val mode = captureModeProvider()
            val landmarker = poseLandmarker
            var overlay: BodyPoseOverlay? = null
            var personDetected = false
            var isFramed = false

            if (landmarker != null) {
                runCatching {
                    val bitmap = image.toBitmap()
                    val mpImage = BitmapImageBuilder(bitmap).build()
                    val result = landmarker.detect(mpImage)
                    val lm = result.landmarks().firstOrNull()
                    if (lm != null && lm.size >= 29) {
                        personDetected = true
                        val nose = PointF(lm[0].x(), lm[0].y())
                        val lShoulder = PointF(lm[11].x(), lm[11].y())
                        val rShoulder = PointF(lm[12].x(), lm[12].y())
                        val lHip = PointF(lm[23].x(), lm[23].y())
                        val rHip = PointF(lm[24].x(), lm[24].y())
                        val lAnkle = PointF(lm[27].x(), lm[27].y())
                        val rAnkle = PointF(lm[28].x(), lm[28].y())

                        overlay = BodyPoseOverlay(
                            leftShoulder = lShoulder,
                            rightShoulder = rShoulder,
                            leftHip = lHip,
                            rightHip = rHip,
                            nose = nose,
                            leftAnkle = lAnkle,
                            rightAnkle = rAnkle,
                            allPoints = lm.map { PointF(it.x(), it.y()) },
                        )

                        val shouldersLevel = abs(lShoulder.y - rShoulder.y) < 0.08f
                        val inHorizontalBounds = lShoulder.x in 0.1f..0.9f && rShoulder.x in 0.1f..0.9f
                        isFramed = when (mode) {
                            CaptureMode.FULL_BODY ->
                                shouldersLevel && inHorizontalBounds && nose.y > 0.04f && lAnkle.y < 0.96f
                            CaptureMode.UPPER_BODY ->
                                shouldersLevel && inHorizontalBounds && nose.y > 0.05f && lHip.y < 0.96f
                        }
                    }
                }
            } else {
                // Graceful fallback when optional pose_landmarker_lite.task asset is not bundled:
                // guide user using lighting + silhouette alignment without blocking capture.
                personDetected = lighting == LightingQuality.OPTIMAL
                isFramed = lighting == LightingQuality.OPTIMAL
            }

            val instruction = when {
                lighting != LightingQuality.OPTIMAL -> lighting.label
                landmarker != null && !personDetected -> "Stand upright and face the camera."
                landmarker != null && !isFramed && mode == CaptureMode.FULL_BODY ->
                    "Ensure your entire body is visible."
                landmarker != null && !isFramed && mode == CaptureMode.UPPER_BODY ->
                    "Center your upper body from waist to head."
                else -> "Aligned and ready — hold still to capture."
            }

            onGuidanceUpdate(
                CaptureGuidanceState(
                    lightingQuality = lighting,
                    meanLuma = luma,
                    personDetected = personDetected,
                    isBodyFramed = isFramed,
                    isReadyToCapture = lighting == LightingQuality.OPTIMAL && isFramed,
                    instruction = instruction,
                    poseOverlay = overlay,
                    mediaPipeActive = landmarker != null,
                ),
            )
        } finally {
            image.close()
        }
    }

    fun close() {
        runCatching { poseLandmarker?.close() }
    }

    private fun computeMeanLuma(image: ImageProxy): Float {
        val plane = image.planes.firstOrNull() ?: return 128f
        val buffer = plane.buffer
        val total = buffer.remaining()
        if (total == 0) return 128f
        val step = maxOf(1, total / 1024)
        var sum = 0L
        var count = 0
        var i = 0
        while (i < total) {
            sum += (buffer.get(i).toInt() and 0xFF)
            count++
            i += step
        }
        return if (count == 0) 128f else sum.toFloat() / count.toFloat()
    }
}
