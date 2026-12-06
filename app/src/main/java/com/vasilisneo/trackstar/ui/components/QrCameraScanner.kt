package com.vasilisneo.trackstar.ui.components

// Live QR scanner used by the Scan tab of the QR connect sheet. Ports iOS's QRScannerView
// (AVCaptureSession + Vision) onto CameraX + ZXing: a full-bleed camera preview whose frames are
// decoded on a background executor, firing onCode for each successfully-read QR. The caller
// decides what a scanned string means (a coach reads an athlete's email; an athlete reads a
// trackstar://invite/{token} link) and guards against acting on it twice.

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import com.vasilisneo.trackstar.ui.i18n.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors

@Composable
fun QrCameraScanner(
    onCode: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** Product barcodes (EAN / UPC) instead of QR codes — food search. */
    barcodes: Boolean = false,
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
    }
    // Ask on first entry if we don't already hold the permission.
    LaunchedEffect(Unit) {
        if (!hasPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (hasPermission) {
            CameraPreview(onCode = onCode, barcodes = barcodes, modifier = Modifier.fillMaxSize())
        } else {
            PermissionPrompt(barcodes = barcodes, onEnable = { launcher.launch(Manifest.permission.CAMERA) })
        }
    }
}

@Composable
private fun CameraPreview(onCode: (String) -> Unit, barcodes: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    // Latest callback, so the long-lived analyzer always calls through to the current lambda
    // without rebinding the camera on every recomposition.
    val latestOnCode by androidx.compose.runtime.rememberUpdatedState(onCode)

    DisposableEffect(Unit) {
        onDispose { analysisExecutor.shutdown() }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            bindCamera(ctx, lifecycleOwner, previewView, analysisExecutor, barcodes) { latestOnCode(it) }
            previewView
        },
    )
}

private fun bindCamera(
    context: Context,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
    previewView: PreviewView,
    executor: java.util.concurrent.Executor,
    barcodes: Boolean,
    onCode: (String) -> Unit,
) {
    val future = ProcessCameraProvider.getInstance(context)
    future.addListener({
        val provider = future.get()
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(executor, QrAnalyzer(barcodes, onCode))
        provider.unbindAll()
        runCatching {
            provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
        }
    }, ContextCompat.getMainExecutor(context))
}

// Decodes the luminance plane of each frame with ZXing. Fires onCode for every successful read;
// the caller debounces/guards acting on it. Frames with no QR (the common case) are cheap misses.
private class QrAnalyzer(private val barcodes: Boolean, private val onCode: (String) -> Unit) : ImageAnalysis.Analyzer {
    private val reader = MultiFormatReader().apply {
        setHints(mapOf(
            DecodeHintType.POSSIBLE_FORMATS to if (barcodes) listOf(BarcodeFormat.EAN_13, BarcodeFormat.EAN_8,
                BarcodeFormat.UPC_A, BarcodeFormat.UPC_E) else listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to barcodes,
        ))
    }

    override fun analyze(image: ImageProxy) {
        try {
            val buffer = image.planes[0].buffer
            // Rows can be padded past the image's width (and the last one not), so make it whole.
            val stride = image.planes[0].rowStride
            val data = ByteArray(buffer.remaining()).also { buffer.get(it) }
                .let { if (it.size < stride * image.height) it.copyOf(stride * image.height) else it }
            val source = PlanarYUVLuminanceSource(
                data, stride, image.height, 0, 0, image.width, image.height, false
            )
            // Trackstar's QRs are white-on-dark (inverted). ZXing only reads dark-on-light, so try
            // the normal frame first, then the inverted one — otherwise the app's own codes never scan.
            val text = if (barcodes) {
                // A barcode reads across its bars. The camera's frames lie sideways to a phone held
                // upright, so try the frame turned a quarter too (a code held level, or turned).
                decode(source) ?: decode(PlanarYUVLuminanceSource(rotate(data, stride, image.width, image.height),
                    image.height, image.width, 0, 0, image.height, image.width, false))
            } else decode(source) ?: decode(source.invert())
            text?.let(onCode)
        } catch (_: Exception) {
            // Ignore undecodable frames.
        } finally {
            image.close()
        }
    }

    /** The luminance plane turned 90° clockwise. */
    private fun rotate(data: ByteArray, stride: Int, width: Int, height: Int): ByteArray {
        val out = ByteArray(width * height)
        for (y in 0 until height) for (x in 0 until width) out[x * height + (height - 1 - y)] = data[y * stride + x]
        return out
    }

    private fun decode(source: com.google.zxing.LuminanceSource): String? {
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        return try {
            reader.decodeWithState(bitmap).text
        } catch (_: Exception) {
            null
        } finally {
            reader.reset()
        }
    }
}

@Composable
private fun PermissionPrompt(barcodes: Boolean = false, onEnable: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Camera access needed", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(
                if (barcodes) "Allow camera access to scan barcodes." else "Allow camera access to scan a QR code.",
                fontSize = 14.sp,
                color = Color.White.copy(alpha = 0.55f),
                textAlign = TextAlign.Center,
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(Color.White)
                    .clickable(onClick = onEnable)
                    .padding(horizontal = 24.dp, vertical = 12.dp),
            ) {
                Text("Enable Camera", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color.Black)
            }
        }
    }
}
