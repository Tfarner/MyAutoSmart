package com.twentyfourseven.myautosmart.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twentyfourseven.myautosmart.data.*
import com.twentyfourseven.myautosmart.order.AksOrdering
import com.twentyfourseven.myautosmart.ui.*
import com.twentyfourseven.myautosmart.vin.Vin

@Composable private fun Page(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable private fun BigButton(text: String, onClick: () -> Unit, enabled: Boolean = true) =
    Button(onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch)) { Text(text) }

@Composable fun SafetyScreen(alreadyAcked: Boolean, onAck: () -> Unit) {
    var checked by remember { mutableStateOf(false) }
    Page("Safety & Disclaimer") {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VerificationBanner(VerificationStatus.UNVERIFIED)
            Text("My ECU Auto Smart is a reference aid only. Pinouts, key data and procedures may be incomplete or wrong.")
            Text("• Always confirm every pin with a meter and the OEM wiring diagram before connecting power, ground or a programmer.")
            Text("• Disconnect the battery when bench-working modules. Use a fused, current-limited supply.")
            Text("• Data not marked CROSS VERIFIED (green) must never be relied on.")
            Text("• You accept full responsibility for any damage to vehicles, modules or persons.")
        }
        if (!alreadyAcked) {
            Row(Modifier.fillMaxWidth().heightIn(min = MinTouch).clickable { checked = !checked }) {
                Checkbox(checked, { checked = it }); Text("I understand and accept these terms", Modifier.padding(top = 12.dp))
            }
            BigButton("Acknowledge & Continue", onAck, enabled = checked)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable fun HomeScreen(vm: AppViewModel, onVehicle: (Long) -> Unit, onOcr: () -> Unit, onSafety: () -> Unit) {
    val q by vm.query.collectAsStateWithLifecycle(); val y by vm.year.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val grouped = remember(results) { groupVehiclesByMake(results) }
    var vin by remember { mutableStateOf("") }
    Page("My ECU Auto Smart") {
        OutlinedTextField(q, { vm.query.value = it }, label = { Text("Make / model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(y?.toString() ?: "", { vm.year.value = it.toIntOrNull() }, label = { Text("Year") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        OutlinedTextField(vin, { vin = it.uppercase().take(17) }, label = { Text("VIN (17 chars)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters), modifier = Modifier.fillMaxWidth())
        if (vin.length == 17) {
            val d = Vin.decode(vin)
            Column(Modifier.fillMaxWidth().border(2.dp, if (d.valid) Color(0xFF00C853) else Color(0xFFD50000)).padding(8.dp)) {
                Text(if (d.valid) "Check digit OK" else "CHECK DIGIT INVALID (or non-North-American VIN)", fontWeight = FontWeight.Bold)
                Text("WMI: ${d.wmi} — ${d.manufacturer ?: "unknown manufacturer"} (${d.region ?: "?"})")
                Text("Model year (likely): ${d.modelYear ?: "?"}")
            }
        } else if (vin.isNotEmpty()) Text("${vin.length}/17 characters")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onOcr, Modifier.weight(1f).heightIn(min = MinTouch)) { Text("OCR scan") }
            OutlinedButton(onSafety, Modifier.weight(1f).heightIn(min = MinTouch)) { Text("Safety") }
        }
        Text("${results.size} vehicle${if (results.size == 1) "" else "s"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            grouped.forEach { (make, vehicles) ->
                stickyHeader(key = "make-$make") {
                    Text(
                        make,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 6.dp),
                    )
                }
                items(vehicles, key = { it.id }) { v ->
                    Card(Modifier.fillMaxWidth().heightIn(min = MinTouch).clickable { onVehicle(v.id) }) {
                        Column(Modifier.padding(12.dp)) {
                            Text(v.model, fontWeight = FontWeight.Bold); Text("${v.yearFrom}–${v.yearTo}")
                            if (v.isDemo) Text("DEMO DATA — NOT REAL", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun rememberOpenExternalUrl(): (String) -> Unit {
    val context = LocalContext.current
    return { url ->
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // No browser installed; the locksmith can still copy identifiers from the card.
        }
    }
}

@Composable fun VehicleScreen(vm: AppViewModel, id: Long, onModule: (Long) -> Unit, onKeys: () -> Unit, onProcedures: () -> Unit) {
    val v by vm.vehicle(id).collectAsStateWithLifecycle(null)
    val modules by vm.modules(id).collectAsStateWithLifecycle(emptyList())
    val openUrl = rememberOpenExternalUrl()
    Page(v?.let { "${it.make} ${it.model}" } ?: "Vehicle") {
        v?.let { vehicle ->
            Text("${vehicle.yearFrom}–${vehicle.yearTo}")
            BigButton(
                "Browse AKS for ${vehicle.make} ${vehicle.model}",
                onClick = { openUrl(AksOrdering.vehicleBrowseUrl(vehicle.make, vehicle.model, vehicle.yearTo)) },
            )
            Text(AksOrdering.REMINDER, style = MaterialTheme.typography.bodyMedium)
        }
        BigButton("Key blanks", onKeys); BigButton("Procedures", onProcedures)
        Text("Modules", fontWeight = FontWeight.Bold)
        if (modules.isEmpty()) Text("No pinout modules in the reference dataset for this vehicle.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(modules, key = { it.id }) { m ->
                Card(Modifier.fillMaxWidth().heightIn(min = MinTouch).clickable { onModule(m.id) }) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(m.type, fontWeight = FontWeight.Bold)
                        Text("P/N: ${m.partNumbers}")
                        LocationNotesBox(m.locationNotes)
                    }
                }
            }
        }
    }
}

@Composable fun PinoutScreen(vm: AppViewModel, moduleId: Long) {
    val m by vm.module(moduleId).collectAsStateWithLifecycle(null)
    val pins by vm.pins(moduleId).collectAsStateWithLifecycle(emptyList())
    Page("${m?.type ?: "Module"} pinout") {
        m?.let { LocationNotesBox(it.locationNotes) }
        if (pins.isNotEmpty()) VerificationBanner(worstStatus(pins.map { it.pin.verificationStatus }), pins.map { it.source.sourceName }.distinct().joinToString())
        LazyColumn(Modifier.horizontalScroll(rememberScrollState())) {
            item { Row(Modifier.background(MaterialTheme.colorScheme.surfaceVariant)) { listOf("Conn", "Pin", "Function", "Wire", "Status", "Notes").forEachIndexed { i, h -> Cell(h, i, bold = true) } } }
            items(pins, key = { it.pin.id }) { p ->
                val (bg, fg) = pinColors(p.pin.function)
                Row(Modifier.heightIn(min = MinTouch)) {
                    Cell(p.pin.connector, 0); Cell(p.pin.pinNumber, 1)
                    Box(Modifier.width(colW[2]).heightIn(min = MinTouch).background(bg).border(1.dp, Color.White).padding(8.dp)) {
                        Text(p.pin.function.name.replace('_', '-').replace("B-PLUS", "B+"), color = fg, fontWeight = FontWeight.Bold)
                    }
                    Cell(p.pin.wireColor, 3)
                    Box(Modifier.width(colW[4]).padding(4.dp)) { StatusChip(p.pin.verificationStatus, p.pin.verificationCount) }
                    Cell(p.pin.notes, 5)
                }
            }
            item {
                val urls = pins.flatMap { Verification.splitPipeUrls(it.pin.sourceUrls ?: it.source.sourceUrl) }.distinct()
                if (urls.isNotEmpty()) SourceLinks(urls)
            }
        }
    }
}
private val colW = listOf(80.dp, 60.dp, 120.dp, 90.dp, 160.dp, 280.dp)
@Composable private fun Cell(t: String, i: Int, bold: Boolean = false) =
    Text(t, Modifier.width(colW[i]).border(1.dp, Color(0xFF424242)).padding(8.dp), fontWeight = if (bold) FontWeight.Bold else null)

@Composable private fun KeyField(label: String, value: String, fact: FieldVerification?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("$label: $value", fontWeight = FontWeight.Bold)
        if (Verification.isStated(value) && fact != null) {
            if (fact.verificationStatus != VerificationStatus.CROSS_VERIFIED) VerificationBanner(fact.verificationStatus)
            StatusChip(fact.verificationStatus, fact.verificationCount)
            SourceLinks(fact.sourceUrls, prefix = "Sources for $label")
        }
    }
}

@Composable fun KeyBlanksScreen(vm: AppViewModel, vehicleId: Long) {
    val vehicle by vm.vehicle(vehicleId).collectAsStateWithLifecycle(null)
    val list by vm.keyBlanks(vehicleId).collectAsStateWithLifecycle(emptyList())
    val openUrl = rememberOpenExternalUrl()
    Page("Key blanks") {
        Text(AksOrdering.REMINDER, fontWeight = FontWeight.Bold)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.keyBlank.id }) { k ->
                val kb = k.keyBlank
                val fields = Verification.parseFieldVerification(kb.fieldVerificationJson)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        // Per-field counts are authoritative. A row-level warning would hide verified fields.
                        KeyField("Blank/keyway", kb.blankKeyway, fields["blankKeyway"])
                        KeyField("Transponder", kb.transponderChip, fields["transponderChip"])
                        KeyField("Remote", kb.remoteFreq, fields["remoteFreq"])
                        kb.fccId?.let { KeyField("FCC ID", it, fields["fccId"]) }
                        kb.oemPartNumbers?.let { KeyField("OEM part numbers", it, fields["oemPartNumbers"]) }
                        kb.immobilizerSystem?.let { KeyField("Immobilizer system", it, fields["immobilizerSystem"]) }
                        val sourceUrls = (
                            fields.values.flatMap { it.sourceUrls } +
                                Verification.splitPipeUrls(k.source.sourceUrl)
                            ).distinct()
                        val plan = AksOrdering.plan(
                            AksOrdering.Card(
                                blankKeyway = kb.blankKeyway,
                                transponderChip = kb.transponderChip,
                                remoteFreq = kb.remoteFreq,
                                fccId = kb.fccId,
                                oemPartNumbers = kb.oemPartNumbers,
                                sourceName = k.source.sourceName,
                                sourceUrls = sourceUrls,
                                make = vehicle?.make ?: "",
                                model = vehicle?.model ?: "",
                                yearFrom = vehicle?.yearFrom,
                                yearTo = vehicle?.yearTo,
                            )
                        )
                        plan.actions.forEach { action ->
                            if (action.primary) {
                                Button(
                                    onClick = { openUrl(action.url) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch),
                                ) { Text(action.label) }
                            } else {
                                OutlinedButton(
                                    onClick = { openUrl(action.url) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = MinTouch),
                                ) { Text(action.label) }
                            }
                        }
                        Text(AksOrdering.REMINDER, style = MaterialTheme.typography.bodyMedium)
                        Text(listOfNotNull(k.source.verifiedBy, k.source.verifiedDate).joinToString(" · "))
                    }
                }
            }
        }
    }
}

@Composable fun ProceduresScreen(vm: AppViewModel, vehicleId: Long) {
    val list by vm.procedures(vehicleId).collectAsStateWithLifecycle(emptyList())
    Page("Procedures") { LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) { items(list, key = { it.procedure.id }) { p ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                VerificationBanner(p.procedure.verificationStatus, p.source.sourceName)
                Text(p.procedure.title, fontWeight = FontWeight.Bold)
                Text("Tools: ${p.procedure.toolsRequired}")
                Text(p.procedure.steps)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip(p.procedure.verificationStatus, p.procedure.verificationCount)
                    Text(listOfNotNull(p.source.verifiedBy, p.source.verifiedDate).joinToString(" · "))
                }
                SourceLinks(Verification.splitPipeUrls(p.procedure.sourceUrls ?: p.source.sourceUrl))
            }
        }
    } } }
}

@Composable fun OcrScreen() = Page("OCR scan") {
    Text("TODO: OCR scanning (VIN plates, part-number labels) is not implemented yet.")
    Text("Planned: CameraX + on-device ML Kit text recognition, results always shown for manual confirmation.")
}
