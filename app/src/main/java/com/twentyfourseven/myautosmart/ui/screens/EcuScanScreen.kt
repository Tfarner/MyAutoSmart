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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import android.annotation.SuppressLint
import android.content.Context
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import java.util.concurrent.Executors as JavaExecutors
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
import com.twentyfourseven.myautosmart.vin.Vin
import com.twentyfourseven.myautosmart.vin.VinScan
import java.util.concurrent.Executors

/**
 * Live ECU sticker scan (camera permission approved by Traver 2026-12-29).
 * CameraX preview + ML Kit bundled (on-device/offline) text recognition and
 * barcode scanning. Frames are analyzed in memory only - nothing is saved,
 * stored, or uploaded, and CAMERA is the app's only permission.
 * OCR/barcode text feeds [EcuLabel.parse]; matches are candidates only and
 * never verify a pinout - confirm the label by eye before wiring.
 */
@Composable
fun EcuScanScreen(vm: AppViewModel, initialVin: Boolean = false, onModule: (Long) -> Unit) {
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
    var rawOcr by remember { mutableStateOf("") }
    var rawBarcodes by remember { mutableStateOf<List<String>>(emptyList()) }
    var frames by remember { mutableStateOf(0) }
    var gpsStatus by remember { mutableStateOf("") }
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            gpsStatus = "Getting GPS fix..."
            requestCurrentLocation(context) { loc ->
                if (loc != null) { vm.updateSession { it.copy(latitude = loc.latitude, longitude = loc.longitude) }
                    gpsStatus = "GPS saved %.5f, %.5f".format(loc.latitude, loc.longitude) }
                else gpsStatus = "No GPS fix yet - try outdoors, then tap GPS again"
            }
        } else gpsStatus = "GPS permission denied"
    }

    var mode by remember { mutableStateOf(if (initialVin) ScanMode.VIN else ScanMode.ECU) }
    var scanned by remember { mutableStateOf("") }
    var voter by remember { mutableStateOf(VinScan.Voter()) }
    // Auto-snap: max ~45 analyzed frames, then freeze on the best match.
    val snapper = remember { ScanText.AutoSnap() }
    var scanDone by remember { mutableStateOf(false) }
    var snapText by remember { mutableStateOf("") }
    var vinCandidates by remember { mutableStateOf<List<VinScan.Candidate>>(emptyList()) }
    var vinPartial by remember { mutableStateOf<VinScan.Partial?>(null) }
    var vinEdit by remember { mutableStateOf("") }
    var vinEditTouched by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf("") }
    var paused by remember { mutableStateOf(false) }
    val modules by vm.allModules().collectAsStateWithLifecycle(initialValue = emptyList())

    val combined = remember(scanned, manual) { ScanText.merge(scanned, manual) }
    val result = remember(combined) { EcuLabel.parse(combined) }
    val matches = remember(result, modules) { rankMatches(result, modules) }

    fun resetScan() {
        snapper.reset(); scanDone = false; snapText = ""; frames = 0
        scanned = ""; rawOcr = ""; rawBarcodes = emptyList()
        vinCandidates = emptyList(); vinPartial = null; voter = VinScan.Voter()
        if (!vinEditTouched) vinEdit = ""
        paused = false
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (mode == ScanMode.ECU) "Scan ECU sticker" else "Scan VIN",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(mode == ScanMode.ECU, { if (mode != ScanMode.ECU) { mode = ScanMode.ECU; resetScan() } }, label = { Text("ECU sticker") })
                FilterChip(mode == ScanMode.VIN, { if (mode != ScanMode.VIN) { mode = ScanMode.VIN; resetScan() } }, label = { Text("VIN") })
            }
            Text(
                if (mode == ScanMode.ECU)
                    "Point the camera at the ECU label. On-device only - nothing is saved or uploaded. " +
                        "A match is a candidate, not proof: confirm the label by eye before wiring."
                else
                    "Point at the door-jamb barcode or dash VIN plate. Damaged VINs: hold steady - " +
                        "multiple frames vote, and look-alike corrections are only offered when the " +
                        "check digit validates. Confirm every character before use.",
            )
            if (!granted) {
                Button(
                    onClick = { launcher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch),
                ) { Text("Allow camera to scan sticker") }
                Text("No camera? Type the label text below instead - same parser.")
            } else {
                CameraPreview(
                    paused = paused || scanDone,
                    onText = { ocr, barcodes ->
                        if (scanDone) return@CameraPreview
                        if (ocr.isNotBlank()) rawOcr = ocr
                        if (barcodes.isNotEmpty()) rawBarcodes = barcodes
                        scanned = ScanText.accumulate(scanned, ocr, barcodes)
                        voter.addFrame(ocr, barcodes)
                        val found = (VinScan.extract(ocr, barcodes) +
                            listOfNotNull(voter.candidate()))
                            .groupBy { it.vin }.map { (_, v) -> v.maxBy { it.confidence } }
                            .sortedByDescending { it.confidence }
                        if (found.isNotEmpty()) {
                            vinCandidates = (found + vinCandidates)
                                .groupBy { it.vin }.map { (_, v) -> v.maxBy { it.confidence } }
                                .sortedByDescending { it.confidence }.take(5)
                            if (!vinEditTouched) vinEdit = vinCandidates.first().vin
                        }
                        VinScan.partial(ocr, barcodes)?.let { vinPartial = it }
                        // Score THIS frame's best match for auto-snap.
                        val (frameKey, frameScore) = if (mode == ScanMode.VIN) {
                            val best = found.firstOrNull()
                            if (best != null) best.vin to best.confidence
                            else vinPartial?.let { it.text to 40 } ?: (null to 0)
                        } else {
                            val frameResult = EcuLabel.parse(
                                ScanText.merge(ocr, barcodes.joinToString("\n")))
                            val best = frameResult.candidates.firstOrNull()
                            if (best != null) best.normalized to
                                (best.confidence + if (frameResult.familyTokens.isNotEmpty()) 5 else 0)
                                    .coerceAtMost(100)
                            else frameResult.familyTokens.firstOrNull()?.let { it to 50 } ?: (null to 0)
                        }
                        if (snapper.onFrame(frameKey, frameScore)) {
                            scanDone = true
                            snapText = when {
                                snapper.bestKey == null ->
                                    "Stopped after ${snapper.frames} frames - no match read. " +
                                        "Get closer / less glare, then Rescan."
                                snapper.snappedEarly ->
                                    "📸 Snapped best match after ${snapper.frames} frames " +
                                        "(seen ${snapper.bestSightings}x, confidence ${snapper.bestScore})"
                                else ->
                                    "📸 Stopped at ${snapper.frames} frames - best match below " +
                                        "(seen ${snapper.bestSightings}x, confidence ${snapper.bestScore})"
                            }
                        }
                        frames = snapper.frames
                    },
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                )
                Text("Fill the frame with the sticker, avoid glare, hold steady. " +
                    "Auto-snaps to the best match, max ${ScanText.FRAME_BUDGET} frames.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (scanDone) {
                    Text(snapText, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary)
                    Button(onClick = { resetScan() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch)) {
                        Text("Rescan")
                    }
                } else {
                    Text("Scanning frame $frames/${ScanText.FRAME_BUDGET}" +
                        (snapper.bestKey?.let { " - best so far: $it (${snapper.bestScore})" } ?: ""),
                        fontWeight = FontWeight.Bold)
                }
                Text("Reading ($frames frames): " + rawOcr.replace("\n", " | ").ifBlank { "nothing yet" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (rawBarcodes.isNotEmpty()) Text("Barcode: ${rawBarcodes.joinToString()}")
                if (gpsStatus.isNotBlank()) Text(gpsStatus, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val hasPerm = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                            .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
                        if (!hasPerm) { gpsStatus = "Asking GPS permission..."; locationLauncher.launch(arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
                        else { gpsStatus = "Getting GPS fix..."
                            requestCurrentLocation(context) { loc ->
                                if (loc != null) { vm.updateSession { it.copy(latitude = loc.latitude, longitude = loc.longitude) }
                                    gpsStatus = "GPS saved %.5f, %.5f".format(loc.latitude, loc.longitude) }
                                else gpsStatus = "No GPS fix yet - try outdoors, then tap GPS again" } }
                    }, modifier = Modifier.weight(1f).heightIn(min = MinTouch)) { Text("GPS", maxLines = 1) }
                    OutlinedButton(
                        onClick = { paused = !paused },
                        modifier = Modifier.weight(1f).heightIn(min = MinTouch),
                    ) { Text(if (paused) "Resume" else "Freeze", maxLines = 1) }
                    OutlinedButton(
                        onClick = { resetScan() },
                        modifier = Modifier.weight(1f).heightIn(min = MinTouch),
                    ) { Text("Clear", maxLines = 1) }
                }
            }
            if (mode == ScanMode.VIN) {
                VinResults(vinCandidates, vinPartial, vinEdit,
                    onEdit = { vinEdit = it.uppercase().take(17); vinEditTouched = true },
                    onPick = { vinEdit = it; vinEditTouched = true },
                    onSaveToJob = {
                        val d = Vin.decode(vinEdit)
                        vm.updateSession { it.copy(vin = vinEdit,
                            vehicle = listOfNotNull(d.modelYear?.toString(), d.manufacturer).joinToString(" ")) }
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 600.dp))
            }
            OutlinedTextField(
                manual, {
                    manual = it
                    if (mode == ScanMode.VIN && !vinEditTouched) {
                        VinScan.extract(it, emptyList()).firstOrNull()?.let { c -> vinEdit = c.vin }
                    }
                },
                label = { Text("Or type label text (e.g. 0 261 203 582 MED17)") },
                modifier = Modifier.fillMaxWidth(),
            )
            if (mode == ScanMode.ECU) {
                if (result.candidates.isNotEmpty() || result.familyTokens.isNotEmpty()) {
                    OutlinedButton(onClick = {
                        vm.updateSession { it.copy(ecuLabel = listOf(
                            result.candidates.joinToString { c -> c.raw },
                            result.familyTokens.joinToString(),
                        ).filter { t -> t.isNotBlank() }.joinToString(" ")) }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Save ECU to next job") }
                }
                ScanResults(result, matches, onModule, Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 600.dp))
            }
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
            item { Text("No part number or ECU family read yet - fill the frame with the sticker, avoid glare.") }
        }
        if (result.candidates.isNotEmpty()) {
            item { Text("★ Best match", fontWeight = FontWeight.Bold, color = Color(0xFFD50000)) }
            items(result.candidates, key = { it.normalized }) { c ->
                Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Text(c.raw, fontWeight = FontWeight.Bold)
                        Text("${c.kind} • confidence ${c.confidence}")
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
                Column(Modifier.fillMaxWidth().clickable { onModule(module.id) }.padding(vertical = 8.dp)) {
                        Text(module.type, fontWeight = FontWeight.Bold)
                        Text("Part numbers: ${module.partNumbers}")
                        Text("Match score $score", color = Color(0xFFFFA000))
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
                .setTargetResolution(android.util.Size(1920, 1080))
                .build()
            analysis.setAnalyzer(executor) { proxy ->
                val now = System.currentTimeMillis()
                if (!ScanText.shouldAnalyze(now, lastAnalyzedMs, pausedState.value)) {
                    proxy.close(); return@setAnalyzer
                }
                lastAnalyzedMs = now
                // Report every analyzed frame (even blank) so the 45-frame
                // auto-snap budget counts real frames and always stops.
                analyzeFrame(proxy, recognizer, barcodeScanner) { ocr, barcodes ->
                    onTextState.value(ocr, barcodes)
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


private enum class ScanMode { ECU, VIN }

/** VIN candidates + manual correction: editable field always wins, check digit shown live. */
@Composable
private fun VinResults(
    candidates: List<VinScan.Candidate>,
    partial: VinScan.Partial?,
    edit: String,
    onEdit: (String) -> Unit,
    onPick: (String) -> Unit,
    onSaveToJob: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (candidates.isEmpty()) {
            item {
                Text(
                    if (partial != null)
                        "Partial VIN read: ${partial.text} (${partial.missing} chars missing) - " +
                            "keep scanning or complete it below."
                    else "No VIN read yet - barcode first if the label has one, else fill frame with the plate."
                )
            }
        }
        if (candidates.isNotEmpty()) item {
            Text("★ Best match", fontWeight = FontWeight.Bold, color = Color(0xFFD50000))
        }
        items(candidates, key = { it.vin }) { c ->
            Column(Modifier.fillMaxWidth().clickable { onPick(c.vin) }.padding(vertical = 8.dp)) {
                    Text(c.vin, fontWeight = FontWeight.Bold)
                    Text(
                        "${c.source} • confidence ${c.confidence} • check digit OK" +
                            if (c.corrections.isEmpty()) "" else "\nCorrected: ${c.corrections.joinToString()}"
                    )
            }
        }
        item {
            OutlinedTextField(
                edit, onEdit,
                label = { Text("VIN - confirm/correct every character") },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            when {
                edit.length == 17 && Vin.isValid(edit) -> {
                    val d = Vin.decode(edit)
                    Text("✓ Check digit OK", color = Color(0xFF00C853), fontWeight = FontWeight.Bold)
                    Text("WMI ${d.wmi} - ${d.manufacturer ?: "unknown maker"} (${d.region ?: "?"}) • year ~${d.modelYear ?: "?"}")
                }
                edit.length == 17 -> Text(
                    "✗ Check digit INVALID - a character is wrong (or non-North-American VIN). " +
                        "Expected check digit: ${Vin.computeCheckDigit(edit) ?: "?"}",
                    color = Color(0xFFD50000), fontWeight = FontWeight.Bold,
                )
                edit.isNotEmpty() -> Text("${edit.length}/17 characters")
            }
            if (edit.length == 17) OutlinedButton(onSaveToJob, Modifier.fillMaxWidth()) {
                Text("Save VIN to next job")
            }
        }
    }
}

/** One-shot current location (API 30+ getCurrentLocation, else last-known). Local only. */
@SuppressLint("MissingPermission")
internal fun requestCurrentLocation(context: Context, done: (android.location.Location?) -> Unit) {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    if (lm == null) { done(null); return }
    val provider = when {
        runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false) -> LocationManager.GPS_PROVIDER
        runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false) -> LocationManager.NETWORK_PROVIDER
        else -> null
    }
    if (provider == null) { done(lastKnownLocation(context)); return }
    if (Build.VERSION.SDK_INT >= 30) {
        runCatching {
            lm.getCurrentLocation(provider, CancellationSignal(), JavaExecutors.newSingleThreadExecutor()) { loc ->
                android.os.Handler(android.os.Looper.getMainLooper()).post { done(loc ?: lastKnownLocation(context)) }
            }
        }.onFailure { done(lastKnownLocation(context)) }
    } else done(lastKnownLocation(context))
}
