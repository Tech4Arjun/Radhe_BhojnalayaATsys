package com.tech4arjun.messattendance

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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


class PickState(val customer: Customer, val taken: List<String>)

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
fun ScanScreen() {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val cs = MaterialTheme.colorScheme

    var hasCam by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCam = it }
    LaunchedEffect(Unit) { if (!hasCam) launcher.launch(Manifest.permission.CAMERA) }

    var result by remember { mutableStateOf<ScanResult?>(null) }
    var pick by remember { mutableStateOf<PickState?>(null) }
    val busy = remember { AtomicBoolean(false) }
    val providerHolder = remember { arrayOfNulls<ProcessCameraProvider>(1) }

    // stop the camera when you leave this tab
    DisposableEffect(Unit) {
        onDispose { providerHolder[0]?.unbindAll() }
    }

    suspend fun flash(r: ScanResult) {
        result = r
        delay(2000)
        result = null
        busy.set(false)
    }

    Box(Modifier.fillMaxSize()) {
        if (hasCam) {
            AndroidView(modifier = Modifier.fillMaxSize(), factory = { c ->
                val previewView = PreviewView(c)
                val future = ProcessCameraProvider.getInstance(c)
                future.addListener({
                    val provider = future.get()
                    providerHolder[0] = provider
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
                                        val id = QrCodec.decode(ctx, raw)
                                        val cust = if (id != null) dao.customer(id) else null
                                        if (id == null) {
                                            flash(ScanResult.Fail("Invalid QR"))
                                        } else if (cust == null) {
                                            flash(ScanResult.Fail("Customer not found"))
                                        } else {
                                            val denied = entryDenied(cust)
                                            if (denied != null) {
                                                flash(ScanResult.Fail(denied, cust.name))
                                            } else if (cust.plan == "DOUBLE") {
                                                pick = PickState(cust, dao.mealsOnDate(cust.id, todayStr()))
                                            } else {
                                                flash(markMeal(dao, cust, "MEAL", false))
                                            }
                                        }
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

        // title pill + scan frame
        Surface(
            Modifier.align(Alignment.TopCenter).padding(top = 14.dp),
            shape = RoundedCornerShape(50),
            color = cs.surface.copy(alpha = 0.92f),
            shadowElevation = 4.dp
        ) {
            Text(
                "Scan customer QR",
                Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                fontWeight = FontWeight.SemiBold, fontSize = 13.sp
            )
        }
        Box(
            Modifier.align(Alignment.Center).size(240.dp)
                .border(3.dp, Color.White.copy(alpha = 0.9f), RoundedCornerShape(24.dp))
        )

        // double-meal customer: choose which meal (big tiles)
        pick?.let { p ->
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                AppCard(Modifier.padding(24.dp).fillMaxWidth()) {
                    Column(
                        Modifier.padding(20.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(p.customer.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                        Text("${daysLeft(p.customer.endDate)} days left", color = cs.onSurfaceVariant)
                        Text("Which meal?", fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            mealOptions(p.customer.plan).forEach { m ->
                                val done = m in p.taken
                                BigTile(
                                    emoji = if (m == "EVENING") "🌙" else "🌅",
                                    label = mealLabel(m) + (if (done) " ✓" else ""),
                                    color = if (m == "EVENING") AccentTeal else cs.primary,
                                    enabled = !done,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        pick = null
                                        scope.launch { flash(markMeal(dao, p.customer, m, false)) }
                                    }
                                )
                            }
                        }
                        PillButton("Cancel", { pick = null; busy.set(false) }, Modifier.fillMaxWidth(), kind = "SOFT")
                    }
                }
            }
        }

        // result card
        result?.let { r ->
            val ok = r is ScanResult.Ok
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                AppCard(Modifier.padding(32.dp).fillMaxWidth()) {
                    Column(
                        Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            Modifier.size(72.dp).clip(CircleShape).background(if (ok) AccentTeal else AccentPink),
                            contentAlignment = Alignment.Center
                        ) { Text(if (ok) "✓" else "✕", color = Color.White, fontSize = 36.sp) }
                        Text(
                            if (ok) "ALLOWED" else "DENIED",
                            fontSize = 13.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold,
                            color = if (ok) AccentTeal else AccentPink
                        )
                        when (r) {
                            is ScanResult.Ok -> {
                                Text(r.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                                Text(r.mealText)
                                Text("${r.daysLeft} days left", color = cs.onSurfaceVariant)
                            }
                            is ScanResult.Fail -> {
                                r.name?.let {
                                    Text(it, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                                }
                                Text(r.reason, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}
