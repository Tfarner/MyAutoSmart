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
import com.twentyfourseven.myautosmart.radio.HondaRadio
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
    Button(onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text(text) }

@Composable fun SafetyScreen(alreadyAcked: Boolean, onAck: () -> Unit) {
    var checked by remember { mutableStateOf(false) }
    Page("Safety & Disclaimer") {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            VerificationBanner(VerificationStatus.UNVERIFIED)
            Text("LockTechTools is a reference aid only. Pinouts, key data and procedures may be incomplete or wrong.")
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
@Composable fun HomeScreen(
    vm: AppViewModel, onVehicle: (Long) -> Unit,
    onScanVin: () -> Unit, onScanEcu: () -> Unit,
    onHonda: () -> Unit, onJobs: () -> Unit, onSafety: () -> Unit,
) {
    val q by vm.query.collectAsStateWithLifecycle(); val y by vm.year.collectAsStateWithLifecycle()
    val results by vm.results.collectAsStateWithLifecycle()
    val grouped = remember(results) { groupVehiclesByMake(results) }
    var vin by remember { mutableStateOf("") }
    // Single LazyColumn for the whole home screen: menu, search and vehicle
    // list all scroll together (previously the fixed header + nested list
    // left the top of the screen unscrollable and clipped on small screens).
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().systemBarsPadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "title") {
                Text("LockTechTools", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
            item(key = "menu") {
                Column {
                    MenuRow("Scan VIN", "Barcode or dash plate, damaged-VIN correction", onScanVin)
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    MenuRow("Scan ECU Sticker", "Identify module from its label", onScanEcu)
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    MenuRow("Honda Radio Code", "Serial lookup helper", onHonda)
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    MenuRow("Jobs", "Customers, payment, codes — on this phone only", onJobs)
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    MenuRow("Safety & Disclaimer", "Read before bench work", onSafety)
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
            item(key = "quicklinks") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val context = LocalContext.current
                    OutlinedButton(onClick = { ExternalApps.launch(context, ExternalApps.XHORSE_PACKAGE) }, Modifier.weight(1f)) { Text("Open Xhorse") }
                    OutlinedButton(onClick = { ExternalApps.launch(context, ExternalApps.MYAUTOSMART_PACKAGE) }, Modifier.weight(1f)) { Text("Open MyAutoSmart") }
                }
            }
            item(key = "search") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Search vehicle — pinouts, keys & procedures", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(q, { vm.query.value = it }, label = { Text("Make / model") }, singleLine = true, modifier = Modifier.weight(2f))
                        OutlinedTextField(y?.toString() ?: "", { vm.year.value = it.toIntOrNull() }, label = { Text("Year") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(vin, { vin = it.uppercase().take(17) }, label = { Text("Check a VIN (17 chars)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters), modifier = Modifier.fillMaxWidth())
                    if (vin.length == 17) {
                        val d = Vin.decode(vin)
                        Column(Modifier.fillMaxWidth()) {
                            Text(if (d.valid) "Check digit OK" else "CHECK DIGIT INVALID (or non-North-American VIN)", fontWeight = FontWeight.Bold)
                            Text("WMI: ${d.wmi} — ${d.manufacturer ?: "unknown manufacturer"} (${d.region ?: "?"})")
                            Text("Model year (likely): ${d.modelYear ?: "?"}")
                        }
                    } else if (vin.isNotEmpty()) Text("${vin.length}/17 characters")
                    Text("${results.size} vehicle${if (results.size == 1) "" else "s"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            grouped.forEach { (make, vehicles) ->
                stickyHeader(key = "make-$make") {
                    Text(make, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 6.dp))
                }
                items(vehicles, key = { it.id }) { v ->
                    Column(Modifier.fillMaxWidth().clickable { onVehicle(v.id) }.padding(vertical = 8.dp)) {
                        Text(v.model, fontWeight = FontWeight.Bold); Text("${v.yearFrom}–${v.yearTo}")
                        if (v.isDemo) Text("DEMO DATA — NOT REAL", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                    }
                }
            }
            item(key = "bottom-spacer") { Spacer(Modifier.navigationBarsPadding().height(24.dp)) }
        }
    }
}

@Composable private fun MenuRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable fun HondaRadioScreen(vm: AppViewModel? = null) {
    var serial by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    val openUrl = rememberOpenExternalUrl()
    Page("Honda Radio Code") {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Honda/Acura codes are a manufacturer database lookup by radio serial — there is no generator formula. Verify ownership/authorization, then use Honda's official lookup.")
            HondaRadio.serialDisplaySteps.forEach { Text("• $it") }
            OutlinedTextField(serial, { serial = it.uppercase() }, label = { Text("Radio serial") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            HondaRadio.formatSerial(serial)?.let { Text("Serial: $it", fontWeight = FontWeight.Bold) }
                ?: if (serial.isNotEmpty()) Text("Serial should be 6–12 characters with digits.", color = MaterialTheme.colorScheme.error) else Unit
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ openUrl(HondaRadio.OFFICIAL_LOOKUP_URL) }, Modifier.weight(1f)) { Text("Honda lookup") }
                OutlinedButton({ openUrl(HondaRadio.ACURA_LOOKUP_URL) }, Modifier.weight(1f)) { Text("Acura lookup") }
            }
            OutlinedTextField(code, { code = it.filter { c -> c.isDigit() }.take(5) }, label = { Text("Code from Honda (check before entering)") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            if (code.isNotEmpty()) Text(
                if (HondaRadio.isPlausibleCode(code)) "Plausible ${code.length}-digit code" +
                    if (HondaRadio.usesPresetDigitsOnly(code)) " (preset digits 1–6)" else ""
                else "Codes are 4 or 5 digits.", fontWeight = FontWeight.Bold)
            if (code.isNotEmpty() && HondaRadio.isPlausibleCode(code)) {
                OutlinedButton(onClick = { vm?.updateSession { it.copy(radioCode = code) } }) {
                    Text("Save code to next job")
                }
            }
            Text("Wrong entries lock the radio (often ~1 hour with ignition on). Record serial + code on the invoice.")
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
                Column(Modifier.fillMaxWidth().clickable { onModule(m.id) }.padding(vertical = 8.dp)) {
                    Column( verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Column( verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Column( verticalArrangement = Arrangement.spacedBy(6.dp)) {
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

