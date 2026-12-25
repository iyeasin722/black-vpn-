package com.tahmidx.vpn.ui.components

import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.tahmidx.vpn.R
import com.tahmidx.vpn.ui.theme.LocalRewireAccent
import com.tahmidx.vpn.ui.theme.TahmidxSpacing
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Full-screen offline QR scanner powered by CameraX and ZXing Core.
 * Decodes QR payloads locally without requiring Play Services or network access.
 */
@Composable
fun QrScannerScreen(
    hasCameraPermission: Boolean,
    onRequestPermission: () -> Unit,
    onDismiss: () -> Unit,
    onQrDecoded: (String) -> Unit,
) {
    BackHandler(onBack = onDismiss)

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val accent = LocalRewireAccent.current
    var cameraError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("qr_scanner_screen"),
    ) {
        if (hasCameraPermission && cameraError == null) {
            CameraQrPreview(
                onError = { cameraError = it },
                onQrDecoded = onQrDecoded,
            )

            // Crisp viewfinder frame overlay.
            Canvas(Modifier.fillMaxSize()) {
                val boxSize = size.minDimension * 0.64f
                val left = (size.width - boxSize) / 2f
                val top = (size.height - boxSize) / 2f
                drawRoundRect(
                    color = accent.fill,
                    topLeft = Offset(left, top),
                    size = androidx.compose.ui.geometry.Size(boxSize, boxSize),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                    style = Stroke(width = 2.5.dp.toPx()),
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = TahmidxSpacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(TahmidxSpacing.sm),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_privacy_shield),
                    contentDescription = null,
                    tint = accent.fill,
                    modifier = Modifier.size(36.dp),
                )
                Text(
                    text = cameraError ?: "Camera permission required",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = if (cameraError != null) {
                        "Use file import or paste text to add your OpenVPN profile."
                    } else {
                        "Allow camera access to scan a Black VPN profile QR code offline on this device."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                )
                if (cameraError == null) {
                    Spacer(Modifier.height(4.dp))
                    RewirePrimaryButton(
                        text = "Allow camera",
                        onClick = onRequestPermission,
                        modifier = Modifier.testTag("qr_request_permission_button"),
                    )
                }
            }
        }

        // Top header bar.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topInset + 8.dp, start = 12.dp, end = 12.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.9f))
                .padding(horizontal = 4.dp, vertical = 2.dp),
        ) {
            RewirePageHeader(
                title = "Scan QR code",
                subtitle = "Point at an OpenVPN profile QR code",
                onBack = onDismiss,
            )
        }

        if (hasCameraPermission && cameraError == null) {
            Text(
                text = "Scanning locally · no images leave this device",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = bottomInset + 28.dp, start = 24.dp, end = 24.dp),
            )
        }
    }
}

@Composable
private fun CameraQrPreview(
    onError: (String) -> Unit,
    onQrDecoded: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val decoded = remember { AtomicBoolean(false) }
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    DisposableEffect(Unit) {
        onDispose {
            analyzerExecutor.shutdown()
        }
    }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener({
                try {
                    val provider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    val analysis = ImageAnalysis.Builder()
                        .setTargetResolution(Size(1280, 720))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    val reader = MultiFormatReader().apply {
                        setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
                    }
                    analysis.setAnalyzer(analyzerExecutor) { image ->
                        try {
                            if (!decoded.get()) {
                                val text = decodeQrFrame(image, reader)
                                if (!text.isNullOrBlank() && decoded.compareAndSet(false, true)) {
                                    mainExecutor.execute { onQrDecoded(text) }
                                }
                            }
                        } finally {
                            image.close()
                        }
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                } catch (_: Exception) {
                    onError("Could not start the camera on this device.")
                }
            }, mainExecutor)
            previewView
        },
    )
}

private fun decodeQrFrame(image: ImageProxy, reader: MultiFormatReader): String? {
    val plane = image.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val data = ByteArray(buffer.remaining())
    buffer.get(data)
    return runCatching {
        val source = PlanarYUVLuminanceSource(
            data,
            plane.rowStride,
            image.height,
            0,
            0,
            image.width,
            image.height,
            false,
        )
        val bitmap = BinaryBitmap(HybridBinarizer(source))
        reader.decodeWithState(bitmap).text
    }.getOrNull().also {
        reader.reset()
    }
}
