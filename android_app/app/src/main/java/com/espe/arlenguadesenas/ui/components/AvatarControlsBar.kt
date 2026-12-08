package com.espe.arlenguadesenas.ui.components

import com.espe.arlenguadesenas.R
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.annotation.DrawableRes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun AvatarControlsBar(
    isPlaying: Boolean,
    currentSpeed: Float,
    onTogglePlay: () -> Unit,
    onRepeat: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AvatarControl(
            if (isPlaying) "Pausar" else "Reproducir",
            if (isPlaying) R.drawable.lsec_ic_pause else R.drawable.lsec_ic_play,
            onTogglePlay,
            Modifier.weight(1f)
        )
        AvatarControl("Repetir", R.drawable.lsec_ic_repeat, onRepeat, Modifier.weight(1f))
        val speedLabel = if (currentSpeed == 0.5f) "0,5×" else "1×"
        AvatarControl(
            speedLabel,
            R.drawable.lsec_ic_speed,
            { onSpeedChange(if (currentSpeed == 1f) 0.5f else 1f) },
            Modifier.weight(1f).semantics { contentDescription = "Velocidad $speedLabel" }
        )
    }
}

@Composable
private fun AvatarControl(label: String, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = LsecPanelShape
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LsecIcon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}
