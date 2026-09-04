package com.azurgames.pulsefind.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.azurgames.pulsefind.data.AppDatabase
import com.azurgames.pulsefind.data.Detection
import com.azurgames.pulsefind.ui.theme.PulseSurface
import com.azurgames.pulsefind.ui.theme.PulseTextSecondary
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
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(
                text = "История",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (detections.isEmpty()) {
            Text(
                text = "Пока нет ни одной сохранённой точки. Она появится, когда сопряжённое устройство разорвёт связь.",
                style = MaterialTheme.typography.bodyMedium,
                color = PulseTextSecondary,
            )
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
            .padding(14.dp),
    ) {
        Text(
            text = detection.deviceName,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(modifier = Modifier.height(4.dp))
        val formatted = remember(detection.timestampMillis) {
            SimpleDateFormat("dd MMM yyyy, HH:mm", Locale("ru")).format(Date(detection.timestampMillis))
        }
        Text(
            text = "$formatted",
            style = MaterialTheme.typography.bodyMedium,
            color = PulseTextSecondary,
        )
        Text(
            text = "%.5f, %.5f".format(detection.latitude, detection.longitude),
            style = MaterialTheme.typography.bodyMedium,
            color = PulseTextSecondary,
        )
    }
}
