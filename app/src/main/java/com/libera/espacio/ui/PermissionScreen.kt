package com.libera.espacio.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.libera.espacio.data.Category

@Composable
fun PermissionScreen(onGrant: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val demo = listOf(
        0.30f to Palette.of(Category.VIDEOS),
        0.20f to Palette.of(Category.IMAGES),
        0.10f to Palette.of(Category.AUDIO),
        0.12f to Palette.of(Category.DOCS),
        0.08f to Palette.apps,
    )
    val hint = if (Build.VERSION.SDK_INT >= 30) {
        "Se abrirá Ajustes. Activa «Permitir acceso a todos los archivos» y regresa a Libera."
    } else {
        "Android te pedirá permiso para acceder a tus archivos."
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(cs.background)
            .systemBarsPadding()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        RingChart(parts = demo, modifier = Modifier.size(170.dp), thickness = 0.13f)
        Spacer(Modifier.height(32.dp))
        Text(
            "Para medir qué pesa más necesito ver tus archivos",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "Libera revisa carpetas, fotos, videos y descargas de tu memoria y de tu tarjeta SD para mostrarte lo más pesado. Todo se queda en tu teléfono: la app no usa internet.",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onGrant,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            Text("Dar acceso a los archivos")
        }
        Spacer(Modifier.height(12.dp))
        Text(
            hint,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
