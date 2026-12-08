package com.espe.arlenguadesenas.ui.components

import androidx.compose.runtime.Composable

@Composable
fun ConfidenceBadge(confidence: Float) {
    val percentage = (confidence * 100).toInt()
    val text = when {
        confidence >= 0.80f -> "Certeza alta · $percentage %"
        confidence >= 0.60f -> "Certeza media · $percentage %"
        else -> "Ajusta el encuadre"
    }
    LsecBadge(text, emphasis = confidence >= 0.80f)
}
