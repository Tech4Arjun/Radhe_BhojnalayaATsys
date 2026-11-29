package com.tech4arjun.messattendance

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun ScanScreen() {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCam by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCam = it }
    LaunchedEffect(Unit) { if (!hasCam) launcher.launch(Manifest.permission.CAMERA) }

    var meal by remember { mutableStateOf(Meals.current()) }
    val mealNow by rememberUpdatedState(meal)
    var result by remember { mutableStateOf<ScanResult?>(null) }
    val busy = remember { AtomicBoolean(false) }

    Box(Modifier.fillMaxSize()) {
        if (hasCam) {
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                val previewView = PreviewView(c)
                val future = ProcessCameraProvider.getInstance(c)
                future.addListener({
                    val provider = future.get()
                    val preview = Preview.Builder().build()
                        .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                    val scanner = BarcodeScanning.getClient(
                        BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
                    )
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
                    analysis.setAnalyzer(ContextCompat.getMainExecutor(c)) { proxy ->
                        val media = proxy.image
                        if (media == null) { proxy.close(); return@setAnalyzer }
                        val image = InputImage.fromMediaImage(media, proxy.imageInfo.rotationDegrees)
                        scanner.process(image)
                            .addOnSuccessListener { codes ->
                                val raw = codes.firstOrNull()?.rawValue
                                if (raw != null && busy.compareAndSet(false, true)) {
                                    scope.launch {
                                        result = checkInQr(ctx, dao, raw, mealNow)
                                        delay(2000)
                                        result = null
                                        busy.set(false)
                                    }
                                }
                            }
                            .addOnCompleteListener { proxy.close() }
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }, ContextCompat.getMainExecutor(c))
                previewView
            })
        } else {
            Text("Camera permission is needed", Modifier.align(Alignment.Center))
        }

        Surface(Modifier.align(Alignment.TopCenter).padding(8.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)) {
            Row(Modifier.padding(4.dp)) {
                Meals.all.forEach { m ->
                    FilterChip(selected = meal == m, onClick = { meal = m },
                        label = { Text(m) }, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
        }

        result?.let { r ->
            val ok = r is ScanResult.Ok
            Column(
                Modifier.fillMaxSize().background(if (ok) Color(0xFF2E7D32) else Color(0xFFC62828)),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(if (ok) "OK" else "DENIED", color = Color.White, fontSize = 48.sp)
                when (r) {
                    is ScanResult.Ok -> {
                        Text(r.name, color = Color.White, fontSize = 28.sp)
                        Text("${r.daysLeft} days left", color = Color.White, fontSize = 20.sp)
                    }
                    is ScanResult.Fail -> {
                        r.name?.let { Text(it, color = Color.White, fontSize = 28.sp) }
                        Text(r.reason, color = Color.White, fontSize = 20.sp)
                    }
                }
            }
        }
    }
}
