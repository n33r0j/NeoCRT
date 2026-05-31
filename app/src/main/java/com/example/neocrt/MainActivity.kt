package com.example.neocrt

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.foundation.Canvas
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.runtime.*
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.ui.unit.sp
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageFormat
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.YuvImage
import android.content.Context
import android.app.Activity
import android.view.OrientationEventListener
import android.view.Surface
import java.io.ByteArrayOutputStream

class MainActivity : ComponentActivity() {

    private var hasCameraPermission by mutableStateOf(false)
    private var hasAudioPermission by mutableStateOf(false)

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            hasCameraPermission = granted
        }

    private val audioPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            hasAudioPermission = granted
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        hasCameraPermission =
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED

        hasAudioPermission =
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED

        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }

        setContent {
            if (hasCameraPermission) {
                CameraPreview(
                    hasAudioPermission = hasAudioPermission,
                    requestAudioPermission = {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CameraPreview(
    hasAudioPermission: Boolean,
    requestAudioPermission: () -> Unit
) {

    val context = LocalContext.current

    val imageCapture = remember {
        ImageCapture.Builder().build()
    }

    val executor = ContextCompat.getMainExecutor(context)

    var asciiFrame by remember {
        mutableStateOf<AsciiFrame?>(null)
    }

    var grid by remember {
        mutableStateOf(AsciiGrid(cols = 1, rows = 1, fontPx = 10f))
    }

    var useFrontCamera by remember {
        mutableStateOf(true)
    }

    val previewView = remember {
        PreviewView(context)
    }

    val gridState = rememberUpdatedState(grid)
    val renderSettings = remember {
        AsciiSettings()
    }

    val recorder = remember {
        Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.HD))
            .build()
    }

    val videoCapture = remember {
        VideoCapture.withOutput(recorder)
    }

    val imageAnalysis = remember {
        ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
    }

    DisposableEffect(imageAnalysis, context) {
        val analysisExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val mainExecutor = ContextCompat.getMainExecutor(context)
        imageAnalysis.setAnalyzer(analysisExecutor) { image ->
            val rotatedBitmap = image.toBitmap()?.rotate(image.imageInfo.rotationDegrees)
            if (rotatedBitmap != null) {
                val currentGrid = gridState.value
                val scaledBitmap = Bitmap.createScaledBitmap(
                    rotatedBitmap,
                    currentGrid.cols,
                    currentGrid.rows,
                    true
                )
                val frame = AsciiEngine.renderFrame(
                    bitmap = scaledBitmap,
                    cols = currentGrid.cols,
                    rows = currentGrid.rows,
                    settings = renderSettings
                )
                mainExecutor.execute {
                    asciiFrame = frame
                }
            }
            image.close()
        }
        onDispose {
            imageAnalysis.clearAnalyzer()
            analysisExecutor.shutdown()
        }
    }

    DisposableEffect(imageAnalysis, context) {
        val orientationListener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) {
                    return
                }
                val rotation = currentDisplayRotation(context)
                if (imageAnalysis.targetRotation != rotation) {
                    imageAnalysis.targetRotation = rotation
                }
            }
        }
        orientationListener.enable()
        onDispose {
            orientationListener.disable()
        }
    }

    LaunchedEffect(useFrontCamera, imageAnalysis) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build()
            preview.surfaceProvider = previewView.surfaceProvider
            val cameraSelector = if (useFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }
            imageAnalysis.targetRotation = currentDisplayRotation(context)
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                context as ComponentActivity,
                cameraSelector,
                preview,
                imageCapture,
                videoCapture,
                imageAnalysis
            )
        }, ContextCompat.getMainExecutor(context))
    }

    val onSaveClick = {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Toast.makeText(
                context,
                "Saving requires Android 10+",
                Toast.LENGTH_SHORT
            ).show()
        } else if (asciiFrame == null) {
            Toast.makeText(
                context,
                "No ASCII frame yet",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            val name = "NeoCRT_ASCII_${System.currentTimeMillis()}"

            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NeoCRT")
            }

            val uri = context.contentResolver.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                contentValues
            )

            if (uri == null) {
                Toast.makeText(
                    context,
                    "Save failed: no URI",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                val currentFrame = asciiFrame
                if (currentFrame == null) {
                    Toast.makeText(
                        context,
                        "No ASCII frame yet",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    val currentGrid = gridState.value
                    val bitmap = renderAsciiBitmap(
                        frame = currentFrame,
                        fontPx = currentGrid.fontPx,
                        paddingPx = (6f * context.resources.displayMetrics.density).toInt(),
                        settings = renderSettings
                    )

                    val saved = context.contentResolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    } ?: false

                    if (saved) {
                        Toast.makeText(
                            context,
                            "Saved ASCII to Gallery",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            "Save failed",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    }

    var activeRecording by remember {
        mutableStateOf<Recording?>(null)
    }

    val onRecordToggle = {
        if (activeRecording != null) {
            activeRecording?.stop()
            activeRecording = null
        } else if (!hasAudioPermission) {
            requestAudioPermission()
            Toast.makeText(
                context,
                "Grant microphone permission to record audio",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            val name = "NeoCRT_${System.currentTimeMillis()}"

            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "Pictures/NeoCRT")
            }

            val mediaStoreOutputOptions = MediaStoreOutputOptions.Builder(
                context.contentResolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            )
                .setContentValues(contentValues)
                .build()

            activeRecording = videoCapture.output
                .prepareRecording(context, mediaStoreOutputOptions)
                .apply {
                    val canRecordAudio = hasAudioPermission &&
                        ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                    if (canRecordAudio) {
                        withAudioEnabled()
                    }
                }
                .start(executor) { event ->
                    if (event is VideoRecordEvent.Finalize) {
                        if (event.hasError()) {
                            Toast.makeText(
                                context,
                                "Video save failed",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(
                                context,
                                "Video saved",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                        activeRecording = null
                    }
                }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { previewView.apply {
                scaleX = 1f
                scaleY = 1f
            } }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.TopStart
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize()
            ) {
                val density = LocalDensity.current
                val fontPx = 10.sp.value * density.density * density.fontScale
                val paint = remember(fontPx) {
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.WHITE
                        textSize = fontPx
                        typeface = Typeface.MONOSPACE
                    }
                }
                val fontMetrics = paint.fontMetrics
                val lineHeight = fontMetrics.descent - fontMetrics.ascent
                val charWidth = paint.measureText("M")
                val maxWidthPx = maxWidth.value * density.density
                val maxHeightPx = maxHeight.value * density.density
                val cols = (maxWidthPx / charWidth).toInt().coerceAtLeast(1)
                val rows = (maxHeightPx / lineHeight).toInt().coerceAtLeast(1)

                LaunchedEffect(cols, rows, fontPx) {
                    grid = AsciiGrid(cols = cols, rows = rows, fontPx = fontPx)
                }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val frame = asciiFrame
                    if (frame != null) {
                        val nativeCanvas = drawContext.canvas.nativeCanvas
                        val backgroundColor = if (renderSettings.colorMode) {
                            android.graphics.Color.BLACK
                        } else if (renderSettings.invert) {
                            renderSettings.phosphorColor
                        } else {
                            android.graphics.Color.BLACK
                        }
                        nativeCanvas.drawColor(backgroundColor)
                        var y = -fontMetrics.ascent
                        var index = 0

                        for (row in 0 until frame.rows) {
                            var x = 0f
                            for (col in 0 until frame.cols) {
                                val char = frame.chars[index]
                                if (char != ' ') {
                                    paint.color = frame.colors[index]
                                    nativeCanvas.drawText(char.toString(), x, y, paint)
                                }
                                index += 1
                                x += charWidth
                            }
                            y += lineHeight
                        }
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(20.dp)
        ) {
            FloatingActionButton(
                onClick = onSaveClick,
                modifier = Modifier.combinedClickable(
                    onClick = onSaveClick,
                    onLongClick = onRecordToggle
                )
            ) {
                if (activeRecording == null) {
                    Icon(
                        imageVector = Icons.Filled.PhotoCamera,
                        contentDescription = "Shutter"
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.FiberManualRecord,
                        contentDescription = "Recording"
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            FloatingActionButton(
                onClick = { useFrontCamera = !useFrontCamera }
            ) {
                Icon(
                    imageVector = Icons.Filled.Cameraswitch,
                    contentDescription = "Switch camera"
                )
            }
        }
    }
}

private fun ImageProxy.toBitmap(): Bitmap? {
    val yBuffer = planes[0].buffer
    val uBuffer = planes[1].buffer
    val vBuffer = planes[2].buffer

    val ySize = yBuffer.remaining()
    val uSize = uBuffer.remaining()
    val vSize = vBuffer.remaining()

    val nv21 = ByteArray(ySize + uSize + vSize)
    yBuffer.get(nv21, 0, ySize)
    vBuffer.get(nv21, ySize, vSize)
    uBuffer.get(nv21, ySize + vSize, uSize)

    val yuvImage = YuvImage(
        nv21,
        ImageFormat.NV21,
        width,
        height,
        null
    )
    val out = ByteArrayOutputStream()
    if (!yuvImage.compressToJpeg(
            Rect(0, 0, width, height),
            50,
            out
        )
    ) {
        return null
    }

    val imageBytes = out.toByteArray()
    return BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
}

private fun Bitmap.rotate(degrees: Int): Bitmap {
    if (degrees % 360 == 0) {
        return this
    }
    val matrix = android.graphics.Matrix().apply {
        preScale(1f, 1f)
        postRotate(degrees.toFloat())
    }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}

private fun renderAsciiBitmap(
    frame: AsciiFrame,
    fontPx: Float,
    paddingPx: Int,
    settings: AsciiSettings
): Bitmap {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = fontPx
        typeface = Typeface.MONOSPACE
    }

    val fontMetrics = paint.fontMetrics
    val lineHeight = fontMetrics.descent - fontMetrics.ascent
    val charWidth = paint.measureText("M")

    val width = (frame.cols * charWidth + paddingPx * 2).toInt().coerceAtLeast(1)
    val height = (frame.rows * lineHeight + paddingPx * 2).toInt().coerceAtLeast(1)

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val backgroundColor = if (settings.colorMode) {
        android.graphics.Color.BLACK
    } else if (settings.invert) {
        settings.phosphorColor
    } else {
        android.graphics.Color.BLACK
    }
    canvas.drawColor(backgroundColor)

    var y = paddingPx - fontMetrics.ascent
    var index = 0
    for (row in 0 until frame.rows) {
        var x = paddingPx.toFloat()
        for (col in 0 until frame.cols) {
            val char = frame.chars[index]
            if (char != ' ') {
                paint.color = frame.colors[index]
                canvas.drawText(char.toString(), x, y, paint)
            }
            index += 1
            x += charWidth
        }
        y += lineHeight
    }

    return bitmap
}

data class AsciiGrid(
    val cols: Int,
    val rows: Int,
    val fontPx: Float
)

private fun currentDisplayRotation(context: Context): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        context.display?.rotation ?: Surface.ROTATION_0
    } else {
        @Suppress("DEPRECATION")
        val activity = context as? Activity
        @Suppress("DEPRECATION")
        activity?.windowManager?.defaultDisplay?.rotation ?: Surface.ROTATION_0
    }
}
