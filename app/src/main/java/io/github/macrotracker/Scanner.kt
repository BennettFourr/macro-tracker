package io.github.macrotracker

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.NotFoundException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** Opens the saved food for a barcode, or asks for the label's nutrition the first time. */
private fun onBarcode(nav: Nav, code: String, date: String, meal: Int) {
    val food = Store.foodByBarcode(code)
    nav.replace(if (food != null) Screen.Amount(food.id, date, meal) else Screen.EditFood(null, barcode = code, logDate = date, logMeal = meal))
}

@Composable
fun ScanScreen(nav: Nav, date: String, meal: Int) {
    val ctx = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it; asked = true }
    // Asked here, when you chose to scan, and nowhere else.
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }
    var torch by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf("") }

    Scaffold(topBar = {
        BackTopBar("Scan barcode", nav) {
            if (granted) IconButton(onClick = { torch = !torch }) {
                Icon(if (torch) Icons.Default.FlashlightOff else Icons.Default.FlashlightOn, if (torch) "Light off" else "Light on")
            }
        }
    }) { pad ->
        Column(Modifier.padding(screenPadding(pad))) {
            if (granted) {
                Box(Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(16.dp))) {
                    CameraScanner(torch) { code -> onBarcode(nav, code, date, meal) }
                    Canvas(Modifier.fillMaxSize()) {
                        val w = size.width * 0.8f; val h = size.height * 0.45f
                        drawRoundRect(
                            Color.White, Offset((size.width - w) / 2, (size.height - h) / 2), GSize(w, h),
                            CornerRadius(16.dp.toPx()), style = Stroke(3.dp.toPx()),
                        )
                    }
                }
                Hint("Hold the barcode inside the frame. It's decoded on the phone and matched against your saved foods only.", Modifier.padding(top = 8.dp))
            } else {
                Text(
                    if (asked) "Camera access was not allowed. You can allow it in the phone's app settings, or type the barcode below."
                    else "Waiting for camera permission…",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (asked) Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }, modifier = Modifier.padding(top = 8.dp)) { Text("Ask again") }
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                manual, { manual = it.filter(Char::isDigit) }, label = { Text("Or type the barcode number") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth(),
            )
            Button(enabled = manual.length >= 6, onClick = { onBarcode(nav, manual, date, meal) }, modifier = Modifier.align(Alignment.End).padding(top = 8.dp)) {
                Text("Look up")
            }
        }
    }
}

@Composable
private fun CameraScanner(torch: Boolean, onResult: (String) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(ctx).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // TextureView, so the preview is clipped to its frame instead of drawing over the screen.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        } }
    var camera by remember { mutableStateOf<Camera?>(null) }
    val done = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }
    val mainExecutor = remember { ContextCompat.getMainExecutor(ctx) }

    LaunchedEffect(Unit) {
        val provider = ProcessCameraProvider.awaitInstance(ctx)
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(
                ResolutionSelector.Builder().setResolutionStrategy(
                    ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                ).build()
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        val decoder = BarcodeDecoder()
        analysis.setAnalyzer(executor) { image ->
            val code = if (done.get()) null else decoder.decode(image)
            image.close()
            if (code != null && done.compareAndSet(false, true)) mainExecutor.execute { onResult(code) }
        }
        provider.unbindAll()
        camera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
    }
    LaunchedEffect(camera, torch) { camera?.cameraControl?.enableTorch(torch) }
    DisposableEffect(Unit) {
        onDispose {
            ProcessCameraProvider.getInstance(ctx).addListener({ ProcessCameraProvider.getInstance(ctx).get().unbindAll() }, mainExecutor)
            executor.shutdown()
        }
    }
    AndroidView({ previewView }, Modifier.fillMaxSize())
}

/** ZXing on the camera's greyscale plane. Tries the frame as-is and turned 90°, so it works whichever way you hold the phone. */
private class BarcodeDecoder {
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to listOf(
                    BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
                    BarcodeFormat.CODE_128, BarcodeFormat.ITF,
                ),
                DecodeHintType.TRY_HARDER to true,
            )
        )
    }

    fun decode(image: ImageProxy): String? {
        val plane = image.planes[0]
        val w = image.width; val h = image.height
        val stride = plane.rowStride
        val buf = plane.buffer.also { it.rewind() }
        val y = ByteArray(w * h)
        for (row in 0 until h) {
            buf.position(row * stride)
            buf.get(y, row * w, w)
        }
        tryDecode(y, w, h)?.let { return it }
        val r = ByteArray(w * h)
        for (row in 0 until h) for (col in 0 until w) r[col * h + (h - 1 - row)] = y[row * w + col]
        return tryDecode(r, h, w)
    }

    private fun tryDecode(data: ByteArray, w: Int, h: Int): String? = try {
        val src = PlanarYUVLuminanceSource(data, w, h, 0, 0, w, h, false)
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(src))).text
    } catch (_: NotFoundException) {
        null
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }
}
