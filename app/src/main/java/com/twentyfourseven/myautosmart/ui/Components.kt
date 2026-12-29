package com.twentyfourseven.myautosmart.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.twentyfourseven.myautosmart.data.*

val MinTouch = 56.dp

fun statusColor(s: VerificationStatus) = when (s) {
    VerificationStatus.UNVERIFIED -> Color(0xFFD50000)
    VerificationStatus.SINGLE_SOURCE -> Color(0xFFFF6D00)
    VerificationStatus.CROSS_VERIFIED -> Color(0xFF00C853)
}

/** Background/foreground per pin function. B+ red, ground black (outlined), CAN-H yellow, CAN-L green. */
fun pinColors(f: PinFunction): Pair<Color, Color> = when (f) {
    PinFunction.B_PLUS -> Color(0xFFD50000) to Color.White
    PinFunction.IGNITION -> Color(0xFFFF6D00) to Color.Black
    PinFunction.GROUND -> Color(0xFF000000) to Color.White
    PinFunction.CAN_H -> Color(0xFFFFD600) to Color.Black
    PinFunction.CAN_L -> Color(0xFF00C853) to Color.Black
    PinFunction.K_LINE -> Color(0xFF7C4DFF) to Color.White
    PinFunction.OTHER -> Color(0xFF616161) to Color.White
}

@Composable fun StatusChip(s: VerificationStatus, count: Int? = null) {
    val label = if (count != null) Verification.label(count, s) else s.name.replace('_', ' ')
    Text(label, color = Color.White, fontWeight = FontWeight.Bold,
        modifier = Modifier.background(statusColor(s)).padding(horizontal = 8.dp, vertical = 4.dp))
}

/** Mandatory warning for anything not CROSS_VERIFIED. */
@Composable fun VerificationBanner(s: VerificationStatus, sourceName: String? = null) {
    if (s == VerificationStatus.CROSS_VERIFIED) return
    val msg = when (s) {
        VerificationStatus.UNVERIFIED -> "⚠ UNVERIFIED DATA — DO NOT USE ON A VEHICLE. Wrong connections can short or destroy modules."
        else -> "⚠ SINGLE SOURCE ONLY — confirm with a second source and a meter before connecting anything."
    }
    Column(Modifier.fillMaxWidth().background(statusColor(s)).border(3.dp, Color.White).padding(12.dp)) {
        Text(msg, color = Color.White, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.bodyLarge)
        if (sourceName != null) Text("Source: $sourceName", color = Color.White)
    }
}

@Composable fun SourceLinks(urls: List<String>, prefix: String = "Sources") {
    if (urls.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(prefix, fontWeight = FontWeight.Bold)
        urls.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable fun LocationNotesBox(notes: String) {
    if (notes.isBlank()) return
    Column(
        Modifier.fillMaxWidth().border(2.dp, MaterialTheme.colorScheme.primary).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text("Applies to", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        Text(notes)
    }
}

fun worstStatus(list: List<VerificationStatus>) = list.minByOrNull { it.ordinal } ?: VerificationStatus.UNVERIFIED
