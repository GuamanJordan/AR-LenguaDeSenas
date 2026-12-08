package com.espe.arlenguadesenas.ui.screens

import com.espe.arlenguadesenas.ui.components.LsecIcon
import com.espe.arlenguadesenas.ui.components.AvatarCameraInfo
import com.espe.arlenguadesenas.ui.components.rememberAvatarCameraSupport
import com.espe.arlenguadesenas.ui.components.LsecPanelShape
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.annotation.DrawableRes
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalDensity
import com.espe.arlenguadesenas.R

private val Ink = Color(0xFF141B31)
private val RaisedInk = Color(0xFF202943)
private val Paper = Color(0xFFFCF8F4)
private val Muted = Color(0xFFD4D9E8)
private val Lilac = Color(0xFFD8CBFF)
private val Outline = Color(0xFF65738F)
private val CardShape = androidx.compose.foundation.shape.RoundedCornerShape(22.dp)

@Composable
fun HomeScreen(
    onNavigateToSignToText: () -> Unit,
    onNavigateToTextToSign: () -> Unit,
    onNavigateToCamera: () -> Unit,
    onNavigateToDictionary: () -> Unit,
    onNavigateToSettings: () -> Unit,
    animateEntrance: Boolean,
    onEntranceStarted: () -> Unit
) {
    val cameraSupport by rememberAvatarCameraSupport()
    var showCameraInfo by remember { mutableStateOf(false) }
    val entrance = remember { Animatable(if (animateEntrance) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animateEntrance) {
            onEntranceStarted()
            // Compose scales this tween with the Android animation preference.
            entrance.animateTo(1f, tween(540, easing = FastOutSlowInEasing))
        }
    }

    Box(
        modifier = Modifier.fillMaxSize().background(Ink),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_lsec_mark),
                    contentDescription = null,
                    modifier = Modifier.size(38.dp).graphicsLayer {
                        val progress = entrance.value
                        rotationZ = -18f * (1f - progress)
                        scaleX = 0.8f + 0.2f * progress
                        scaleY = scaleX
                    }
                )
                Text(
                    text = "LSEC Comunica",
                    color = Paper,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Lengua de Señas\nEcuatoriana",
                    color = Paper,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (LocalDensity.current.fontScale <= 1.25f) {
                    Image(
                        painter = painterResource(R.drawable.ic_lsec_mark),
                        contentDescription = null,
                        modifier = Modifier.size(72.dp).graphicsLayer {
                            val progress = entrance.value
                            rotationZ = -18f * (1f - progress)
                            alpha = 0.65f + 0.35f * progress
                        }
                    )
                }
            }

            Column(
                modifier = Modifier.graphicsLayer {
                    val progress = entrance.value
                    alpha = 0.74f + 0.26f * progress
                    translationY = 14.dp.toPx() * (1f - progress)
                },
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HomeAction(
                    title = "Señas a texto",
                    description = "Reconoce una seña con la cámara",
                    icon = R.drawable.lsec_ic_camera,
                    primary = true,
                    onClick = onNavigateToSignToText
                )
                HomeAction(
                    title = "Texto o voz a señas",
                    description = "Escribe o dicta para ver el avatar",
                    showAvatar = true,
                    icon = R.drawable.lsec_ic_studio,
                    onClick = onNavigateToTextToSign
                )
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val horizontal = maxWidth >= 310.dp && LocalDensity.current.fontScale <= 1.25f
                    if (horizontal) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            HomeAction("Diccionario", R.drawable.lsec_ic_dictionary, onNavigateToDictionary, modifier = Modifier.weight(1f))
                            HomeAction("Ajustes", R.drawable.lsec_ic_settings, onNavigateToSettings, modifier = Modifier.weight(1f))
                        }
                    } else {
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            HomeAction("Diccionario", R.drawable.lsec_ic_dictionary, onNavigateToDictionary)
                            HomeAction("Ajustes", R.drawable.lsec_ic_settings, onNavigateToSettings)
                        }
                    }
                }
                Surface(
                    onClick = { showCameraInfo = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
                    shape = CardShape,
                    border = BorderStroke(1.dp, Outline),
                    color = RaisedInk,
                    contentColor = Paper
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LsecIcon(R.drawable.lsec_ic_camera_permission, null, tint = Lilac)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Avatar sobre la cámara", style = MaterialTheme.typography.titleMedium)
                            Text(cameraSupport.label, style = MaterialTheme.typography.bodyMedium, color = Muted)
                        }
                        LsecIcon(R.drawable.lsec_ic_next, null, Modifier.size(18.dp))
                    }
                }
            }
        }
    }
    if (showCameraInfo) {
        AvatarCameraInfo(cameraSupport, onDismiss = { showCameraInfo = false }) {
            showCameraInfo = false
            onNavigateToCamera()
        }
    }
}

@Composable
private fun HomeAction(
    title: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    description: String? = null,
    primary: Boolean = false,
    showAvatar: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = if (description == null) 56.dp else 98.dp),
        shape = CardShape,
        color = if (primary) Lilac else RaisedInk,
        contentColor = if (primary) Ink else Paper,
        border = if (primary) null else BorderStroke(1.dp, Outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (showAvatar) {
                Image(
                    painter = painterResource(R.drawable.lsec_avatar_thumbnail),
                    contentDescription = null,
                    modifier = Modifier.size(42.dp).clip(LsecPanelShape)
                )
            } else {
                LsecIcon(
                    icon = icon,
                    contentDescription = null,
                    tint = if (primary) Ink else Lilac,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (description != null) {
                    Text(
                        text = description,
                        color = if (primary) Ink else Muted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            if (description != null) LsecIcon(
                icon = R.drawable.lsec_ic_next,
                contentDescription = null,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}
