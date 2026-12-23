package com.hes0yam.pulsefind.history

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hes0yam.pulsefind.R
import com.hes0yam.pulsefind.data.AppDatabase
import com.hes0yam.pulsefind.data.Detection
import com.hes0yam.pulsefind.ui.theme.PulseSurface
import com.hes0yam.pulsefind.ui.theme.PulseBackground
import com.hes0yam.pulsefind.ui.theme.PulseGreen
import com.hes0yam.pulsefind.ui.theme.PulseSurfaceVariant
import com.hes0yam.pulsefind.ui.theme.PulseTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val detections by db.detectionDao().observeAll().collectAsStateWithLifecycle(initialValue = emptyList())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(PulseBackground, Color(0xFF101D28))))
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
            }
            Column {
                Text(stringResource(R.string.history_label), style = MaterialTheme.typography.labelLarge, color = PulseGreen, letterSpacing = 1.6.sp)
                Text(stringResource(R.string.history_title), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (detections.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PulseSurface, RoundedCornerShape(22.dp))
                    .border(BorderStroke(1.dp, PulseSurfaceVariant), RoundedCornerShape(22.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = PulseGreen, modifier = Modifier.size(34.dp))
                Spacer(modifier = Modifier.height(12.dp))
                Text(stringResource(R.string.history_empty_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.history_empty_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PulseTextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(detections, key = { it.id }) { detection ->
                    DetectionRow(detection)
                }
            }
        }
    }
}

@Composable
private fun DetectionRow(detection: Detection) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PulseSurface, RoundedCornerShape(14.dp))
            .border(BorderStroke(1.dp, PulseSurfaceVariant), RoundedCornerShape(14.dp))
            .padding(16.dp),
    ) {
        val locale = Locale(stringResource(R.string.ui_language))
        val formatted = remember(detection.timestampMillis, locale) {
            SimpleDateFormat("dd MMM yyyy, HH:mm", locale).format(Date(detection.timestampMillis))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(PulseSurfaceVariant, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.LocationOn, contentDescription = null, tint = PulseGreen, modifier = Modifier.size(21.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(detection.deviceName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Spacer(modifier = Modifier.height(2.dp))
                Text(formatted, style = MaterialTheme.typography.bodySmall, color = PulseTextSecondary)
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(stringResource(R.string.history_coordinates), style = MaterialTheme.typography.labelSmall, color = PulseTextSecondary, letterSpacing = 1.sp)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "%.5f, %.5f".format(locale, detection.latitude, detection.longitude),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}
