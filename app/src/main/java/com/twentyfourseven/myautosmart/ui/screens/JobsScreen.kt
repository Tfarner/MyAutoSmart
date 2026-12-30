package com.twentyfourseven.myautosmart.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.twentyfourseven.myautosmart.data.JobRecord
import com.twentyfourseven.myautosmart.data.Money
import com.twentyfourseven.myautosmart.ui.AppViewModel
import com.twentyfourseven.myautosmart.vin.Vin
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Last known GPS fix (fine or coarse), or null. Local only — never uploaded. */
@SuppressLint("MissingPermission")
fun lastKnownLocation(context: Context): Location? {
    val granted = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    if (!granted) return null
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
}

private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")

@Composable
fun JobsScreen(vm: AppViewModel, onJob: (Long) -> Unit, onNew: () -> Unit) {
    val jobs by vm.allJobs().collectAsStateWithLifecycle(initialValue = emptyList())
    val owed by vm.totalOwedCents().collectAsStateWithLifecycle(initialValue = 0L)
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Jobs", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("${jobs.size} jobs • owed ${Money.format(owed)} • stored on this phone only")
            Button(onNew, Modifier.fillMaxWidth()) { Text("New job") }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(jobs, key = { it.id }) { job ->
                    Column(Modifier.fillMaxWidth().clickable { onJob(job.id) }.padding(vertical = 10.dp)) {
                        Text(
                            listOf(job.customerName.ifBlank { "(no name)" }, job.vehicle).filter { it.isNotBlank() }.joinToString(" — "),
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            listOf(
                                LocalDate.ofEpochDay(job.dateEpochDay).format(DATE_FMT),
                                job.jobType, job.vin,
                                if (job.oweCents > 0) "owes ${Money.format(job.oweCents)}" else "paid ${Money.format(job.paidCents)}",
                            ).filter { it.isNotBlank() }.joinToString(" • "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
    }
}

/** New/edit job. New jobs auto-fill from the scan session (VIN/ECU/radio/GPS/photos) + today. */
@Composable
fun JobFormScreen(vm: AppViewModel, jobId: Long, onDone: () -> Unit) {
    val context = LocalContext.current
    val existing by vm.job(jobId).collectAsStateWithLifecycle(initialValue = null)
    val session by vm.session.collectAsStateWithLifecycle()
    var loaded by remember { mutableStateOf(jobId == 0L) }
    var form by remember { mutableStateOf(JobRecord(dateEpochDay = LocalDate.now().toEpochDay())) }
    var paidText by remember { mutableStateOf("") }
    var oweText by remember { mutableStateOf("") }

    LaunchedEffect(existing, session) {
        if (!loaded && existing != null) {
            form = existing!!; paidText = Money.editText(form.paidCents); oweText = Money.editText(form.oweCents); loaded = true
        } else if (jobId == 0L && form.vin.isEmpty() && session.vin.isNotEmpty()) {
            form = form.copy(
                vin = session.vin, vehicle = session.vehicle, ecuLabel = session.ecuLabel,
                radioCode = session.radioCode, latitude = session.latitude, longitude = session.longitude,
                photoRefs = session.photoRefs.joinToString("\n"),
            )
        }
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) lastKnownLocation(context)?.let {
            form = form.copy(latitude = it.latitude, longitude = it.longitude)
        }
    }
    val photoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        val refs = (form.photoRefs.lines().filter { it.isNotBlank() } + uris.map { it.toString() }).distinct()
        form = form.copy(photoRefs = refs.joinToString("\n"))
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (jobId == 0L) "New job" else "Job", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field("Customer name", form.customerName) { form = form.copy(customerName = it) }
                Field("Phone", form.phone, KeyboardType.Phone) { form = form.copy(phone = it) }
                Field("Date (yyyy-mm-dd)", LocalDate.ofEpochDay(form.dateEpochDay).toString()) { text ->
                    runCatching { LocalDate.parse(text) }.getOrNull()?.let { form = form.copy(dateEpochDay = it.toEpochDay()) }
                }
                Field("VIN", form.vin) { form = form.copy(vin = it.uppercase().take(17)) }
                if (form.vin.length == 17) Text(
                    if (Vin.isValid(form.vin)) "✓ VIN check digit OK" else "✗ VIN check digit invalid — verify",
                    fontWeight = FontWeight.Bold,
                )
                Field("Vehicle (year make model)", form.vehicle) { form = form.copy(vehicle = it) }
                Field("ECU / module label", form.ecuLabel) { form = form.copy(ecuLabel = it) }
                Field("Job type (AKL, spare, lockout…)", form.jobType) { form = form.copy(jobType = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Keys programmed", form.keysProgrammed.toString(), KeyboardType.Number, Modifier.weight(1f)) {
                        form = form.copy(keysProgrammed = it.toIntOrNull() ?: 0)
                    }
                    Field("Key type", form.keyType, modifier = Modifier.weight(1f)) { form = form.copy(keyType = it) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Key cut code", form.keyCutCode, modifier = Modifier.weight(1f)) { form = form.copy(keyCutCode = it) }
                    Field("Radio code", form.radioCode, modifier = Modifier.weight(1f)) { form = form.copy(radioCode = it) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Paid $", paidText, KeyboardType.Decimal, Modifier.weight(1f)) { paidText = it }
                    Field("Owe $", oweText, KeyboardType.Decimal, Modifier.weight(1f)) { oweText = it }
                }
                Field("Payment type (cash, card, Venmo…)", form.paymentType) { form = form.copy(paymentType = it) }
                Field("Address", form.address) { form = form.copy(address = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val loc = lastKnownLocation(context)
                        if (loc != null) form = form.copy(latitude = loc.latitude, longitude = loc.longitude)
                        else locationLauncher.launch(arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }, modifier = Modifier.weight(1f)) { Text("Save GPS here") }
                    OutlinedButton(onClick = {
                        photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, modifier = Modifier.weight(1f)) { Text("Add photos") }
                }
                Text(
                    listOfNotNull(
                        form.latitude?.let { "GPS %.5f, %.5f".format(it, form.longitude ?: 0.0) },
                        form.photoRefs.lines().count { it.isNotBlank() }.takeIf { it > 0 }?.let { "$it photo(s) attached" },
                    ).joinToString(" • ").ifBlank { "No GPS/photos yet — saved locally only" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Field("Notes", form.notes) { form = form.copy(notes = it) }
            }
            Button(onClick = {
                vm.saveJob(form.copy(paidCents = Money.parseToCents(paidText), oweCents = Money.parseToCents(oweText))) { onDone() }
            }, modifier = Modifier.fillMaxWidth()) { Text("Save job") }
            if (jobId != 0L) OutlinedButton(onClick = { existing?.let { vm.deleteJob(it) }; onDone() },
                modifier = Modifier.fillMaxWidth()) { Text("Delete job") }
        }
    }
}

@Composable
private fun Field(
    label: String, value: String, keyboard: KeyboardType = KeyboardType.Text,
    modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit,
) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard), modifier = modifier)
}
