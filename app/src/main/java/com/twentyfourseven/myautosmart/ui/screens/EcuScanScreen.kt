package com.twentyfourseven.myautosmart.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.twentyfourseven.myautosmart.data.Module
import com.twentyfourseven.myautosmart.label.EcuLabel
import com.twentyfourseven.myautosmart.label.ScanText
import com.twentyfourseven.myautosmart.ui.AppViewModel
import com.twentyfourseven.myautosmart.ui.MinTouch
import java.util.concurrent.Executors

/**
 * Live ECU sticker scan (camera permission approved by Traver 2026-12-29).
 * CameraX preview + ML Kit bundled (on-device/offline) text recognition and
 * barcode scanning. Frames are analyzed in memory only — nothing is saved,
 * stored, or uploaded, and CAMERA is the app's only permission.
 * OCR/barcode text feeds [EcuLabel.parse]; matches are candidates only and
 * never verify a pinout — confirm the label by eye before wiring.
 */
@Composable
fun EcuScanScreen(vm: AppViewModel, onModule: (Long) -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted = it }

    var scanned by remember { mutableStateOf("") }
    var manual by remember { mutableStateOf("") }
    var paused by remember { mutableStateOf(false) }
    val modules by vm.allModules().collectAsStateWithLifecycle(initialValue = emptyList())

    val combined = remember(scanned, manual) { ScanText.merge(scanned, manual) }
    val result = remember(combined) { EcuLabel.parse(combined) }
    val matches = remember(result, modules) { rankMatches(result, modules) }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Scan ECU sticker",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "Point the camera at the ECU label. On-device only — nothing is saved or uploaded. " +
                    "A match is a candidate, not proof: confirm the label by eye before wiring.",
            )
            if (!granted) {
                Button(
                    onClick = { launcher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch),
                ) { Text("Allow camera to scan sticker") }
                Text("No camera? Type the label text below instead — same parser.")
            } else {
                CameraPreview(
                    paused = paused,
                    onText = { ocr, barcodes ->
                        scanned = ScanText.accumulate(scanned, ocr, barcodes)
                    },
                    modifier = Modifier.fillMaxWidth().height(300.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { paused = !paused },
                        modifier = Modifier.weight(1f).heightIn(min = MinTouch),
                    ) { Text(if (paused) "Resume scan" else "Freeze") }
                    OutlinedButton(
                        onClick = { scanned = "" },
                        modifier = Modifier.weight(1f).heightIn(min = MinTouch),
                    ) { Text("Clear") }
                }
            }
            OutlinedTextField(
                manual, { manual = it },
                label = { Text("Or type label text (e.g. 0 261 203 582 MED17)") },
                modifier = Modifier.fillMaxWidth(),
            )
            ScanResults(result, matches, onModule, Modifier.weight(1f))
        }
    }
}

/** Rank modules by [EcuLabel.matchScore]; only positive scores, best first. */
internal fun rankMatches(result: EcuLabel.Result, modules: List<Module>): List<Pair<Module, Int>> =
    modules.map { it to EcuLabel.matchScore(result, it.type, it.partNumbers, it.locationNotes) }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .take(10)

@Composable
private fun ScanResults(
    result: EcuLabel.Result,
    matches: List<Pair<Module, Int>>,
    onModule: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (result.candidates.isEmpty() && result.familyTokens.isEmpty()) {
            item { Text("No part number or ECU family read yet — fill the frame with the sticker, avoid glare.") }
        }
        if (result.candidates.isNotEmpty()) {
            item { Text("Part-number candidates", fontWeight = FontWeight.Bold) }
            items(result.candidates, key = { it.normalized }) { c ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(c.raw, fontWeight = FontWeight.Bold)
                        Text("${c.kind} • confidence ${c.confidence}")
                    }
                }
            }
        }
        if (result.familyTokens.isNotEmpty()) {
            item {
                Text(
                    "ECU family: ${result.familyTokens.joinToString(", ")}",
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (matches.isNotEmpty()) {
            item {
                Text("Possible matches in app data (verify before wiring)", fontWeight = FontWeight.Bold)
            }
            items(matches, key = { it.first.id }) { (module, score) ->
                Card(
                    Modifier.fillMaxWidth().heightIn(min = MinTouch)
                        .clickable { onModule(module.id) }
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(module.type, fontWeight = FontWeight.Bold)
                        Text("Part numbers: ${module.partNumbers}")
                        Text("Match score $score", color = Color(0xFFFFA000))
                    }
                }
            }
        } else if (result.candidates.isNotEmpty() || result.familyTokens.isNotEmpty()) {
            item {
                Text(
                    "Read the sticker, but no module in the app data matches yet " +
                        "(most part numbers are not recorded). Family above is still your ID."
                )
            }
        }
    }
}

@OptIn(androidx.camera.core.ExperimentalGetImage::class)
@Composable
private fun CameraPreview(
    paused: Boolean,
    onText: (String, List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val pausedState = rememberUpdatedState(paused)
    val onTextState = rememberUpdatedState(onText)

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val executor = Executors.newSingleThreadExecutor()
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val barcodeScanner = BarcodeScanning.getClient()
            var lastAnalyzedMs = 0L

            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor) { proxy ->
                val now = System.currentTimeMillis()
                if (!ScanText.shouldAnalyze(now, lastAnalyzedMs, pausedState.value)) {
                    proxy.close(); return@setAnalyzer
                }
                lastAnalyzedMs = now
                analyzeFrame(proxy, recognizer, barcodeScanner) { ocr, barcodes ->
                    if (ocr.isNotBlank() || barcodes.isNotEmpty()) {
                        onTextState.value(ocr, barcodes)
                    }
                }
            }

            val future = ProcessCameraProvider.getInstance(ctx)
            future.addListener({
                val provider = future.get()
                val preview = Preview.Builder().build()
                    .also { it.setSurfaceProvider(previewView.surfaceProvider) }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis,
                    )
                }
            }, ContextCompat.getMainExecutor(ctx))
            previewView
        },
    )
}

/** Run bundled ML Kit OCR + barcode on one frame; always closes the proxy. */
@androidx.camera.core.ExperimentalGetImage
private fun analyzeFrame(
    proxy: ImageProxy,
    recognizer: com.google.mlkit.vision.text.TextRecognizer,
    barcodeScanner: com.google.mlkit.vision.barcode.BarcodeScanner,
    done: (String, List<String>) -> Unit,
) {
    val mediaImage = proxy.image
    if (mediaImage == null) { proxy.close(); return }
    val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
    var ocr: String? = null
    var barcodes: List<String>? = null
    fun finishIfReady() {
        val o = ocr; val b = barcodes
        if (o != null && b != null) { done(o, b); proxy.close() }
    }
    recognizer.process(image)
        .addOnSuccessListener { ocr = it.text; finishIfReady() }
        .addOnFailureListener { ocr = ""; finishIfReady() }
    barcodeScanner.process(image)
        .addOnSuccessListener { found ->
            barcodes = found.mapNotNull { it.rawValue }; finishIfReady()
        }
        .addOnFailureListener { barcodes = emptyList(); finishIfReady() }
}
