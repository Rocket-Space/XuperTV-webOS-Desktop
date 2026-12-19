package com.supertv.mobile.update

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.supertv.mobile.tvRemoteClickable
import kotlin.math.PI
import kotlin.math.sin

private val UpCard = Color(0xFF141926)
private val UpTeal = Color(0xFF5EEAD4)
private val UpGold = Color(0xFFFFB36B)
private val UpMuted = Color(0xFF9AA4B2)

internal fun ChangeKind.color(): Color = when (this) {
    ChangeKind.ADDED -> Color(0xFF4ADE80)
    ChangeKind.IMPROVED -> UpTeal
    ChangeKind.FIXED -> UpGold
    ChangeKind.REMOVED -> Color(0xFFF87171)
}

@Composable
fun LiquidProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    indeterminate: Boolean = false,
    height: Dp = 16.dp,
) {
    val transition = rememberInfiniteTransition(label = "liquid")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(400),
        label = "progress",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(Color.White.copy(alpha = 0.08f)),
    ) {
        val fillWidth = if (indeterminate) size.width else size.width * animatedProgress
        if (fillWidth <= 0f) return@Canvas
        val amplitude = (size.height * 0.16f) * minOf(1f, fillWidth / (size.height * 2.5f))
        val middle = size.height * 0.58f
        val wavelength = (size.width / 2.4f).coerceAtLeast(48f)

        fun wave(phaseOffset: Float, amp: Float, alphaScale: Float) {
            val path = Path().apply {
                moveTo(0f, size.height)
                lineTo(0f, middle)
                var x = 0f
                while (x <= fillWidth) {
                    val y = middle + sin((x / wavelength) * 2f * PI.toFloat() + phase + phaseOffset) * amp
                    lineTo(x, y)
                    x += 2f
                }
                lineTo(fillWidth, size.height)
                close()
            }
            drawPath(
                path = path,
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        UpTeal.copy(alpha = alphaScale),
                        Color(0xFF38BDF8).copy(alpha = alphaScale),
                        UpGold.copy(alpha = alphaScale),
                    ),
                    startX = 0f,
                    endX = size.width.coerceAtLeast(1f),
                ),
            )
        }

        wave(phaseOffset = 0f, amp = amplitude, alphaScale = if (indeterminate) 0.55f else 0.95f)
        wave(phaseOffset = 1.9f, amp = amplitude * 0.75f, alphaScale = if (indeterminate) 0.35f else 0.45f)
        drawLine(
            color = Color.White.copy(alpha = 0.35f),
            start = Offset(0f, size.height * 0.22f),
            end = Offset(fillWidth, size.height * 0.22f),
            strokeWidth = 1.5f,
        )
    }
}

@Composable
private fun KindBadge(kind: ChangeKind) {
    Box(
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(kind.color().copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(kind.symbol, color = kind.color(), fontSize = 12.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun NotesList(notes: List<ChangeEntry>, maxHeight: Dp = 260.dp) {
    if (notes.isEmpty()) {
        Text(
            "Esta versión no trae notas publicadas.",
            color = UpMuted,
            fontSize = 13.sp,
            modifier = Modifier.padding(vertical = 8.dp),
        )
        return
    }
    LazyColumn(
        modifier = Modifier.heightIn(max = maxHeight),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ChangeKind.entries.forEach { kind ->
            val group = notes.filter { it.kind == kind }
            if (group.isEmpty()) return@forEach
            item(key = "header-${kind.name}") {
                Row(
                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KindBadge(kind)
                    Text(
                        kind.label.uppercase(),
                        color = kind.color(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                    )
                }
            }
            itemsIndexed(group, key = { index, _ -> "${kind.name}-$index" }) { _, entry ->
                Row(
                    modifier = Modifier.padding(start = 3.dp, end = 4.dp, bottom = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 6.dp)
                            .size(4.dp)
                            .clip(CircleShape)
                            .background(kind.color().copy(alpha = 0.7f)),
                    )
                    Text(
                        entry.text,
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun TvButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
) {
    val shape = RoundedCornerShape(12.dp)
    val base = if (primary) {
        Modifier.background(Brush.horizontalGradient(listOf(UpTeal, Color(0xFF38BDF8))), shape)
    } else {
        Modifier.background(Color.White.copy(alpha = 0.07f), shape)
    }
    val focusModifier = if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier
    Box(
        modifier = modifier
            .then(focusModifier)
            .then(base)
            .tvRemoteClickable(shape, onClick)
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (primary) Color(0xFF06121A) else Color.White.copy(alpha = 0.9f),
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun UpdateDialog(
    visible: Boolean,
    state: UpdateState,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onCancelDownload: () -> Unit,
    onLater: () -> Unit,
    onSkip: (UpdateInfo) -> Unit,
    onRetry: () -> Unit,
    onOpenRelease: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    if (!visible) return

    val info: UpdateInfo? = when (state) {
        is UpdateState.Available -> state.info
        is UpdateState.Downloading -> state.info
        is UpdateState.ReadyToInstall -> state.info
        is UpdateState.Installing -> state.info
        is UpdateState.NeedsPermission -> state.info
        is UpdateState.Failed -> state.info
        else -> null
    }

    val title = when (state) {
        UpdateState.Checking -> "Buscando actualizaciones…"
        is UpdateState.UpToDate -> "Estás al día"
        is UpdateState.Available -> "Actualización disponible"
        is UpdateState.Downloading -> "Descargando actualización"
        is UpdateState.ReadyToInstall -> "Lista para instalar"
        is UpdateState.Installing -> "Instalando…"
        is UpdateState.NeedsPermission -> "Permiso necesario"
        is UpdateState.Installed -> "¡Actualizado!"
        is UpdateState.Failed -> "No se pudo actualizar"
        UpdateState.Idle -> "Actualizaciones"
    }

    val subtitle = when (state) {
        is UpdateState.Available -> "Super TV ${state.info.versionName} · ${formatBytes(state.info.apkSize)}"
        is UpdateState.Downloading ->
            "Super TV ${state.info.versionName} · ${formatBytes(state.bytes)} de ${formatBytes(state.total)}"
        is UpdateState.ReadyToInstall -> "Super TV ${state.info.versionName} · ${formatBytes(state.file.length())}"
        is UpdateState.Installing -> "Super TV ${state.info.versionName}"
        is UpdateState.NeedsPermission -> "Super TV ${state.info.versionName}"
        is UpdateState.UpToDate -> "Super TV ${state.versionName}"
        is UpdateState.Installed -> "Super TV ${state.versionName}"
        else -> "Super TV"
    }

    val primaryFocus = remember { FocusRequester() }
    LaunchedEffect(visible, state::class) {
        if (visible) runCatching { primaryFocus.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.verticalGradient(listOf(Color(0xFF172033), UpCard)))
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.linearGradient(listOf(UpTeal, Color(0xFF6366F1)))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("ST", color = Color(0xFF081214), fontWeight = FontWeight.Black, fontSize = 15.sp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
                        Text(subtitle, color = UpMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                when (state) {
                    UpdateState.Checking -> {
                        LiquidProgressBar(progress = 1f, indeterminate = true)
                        Text("Conectando con GitHub Releases…", color = UpMuted, fontSize = 12.sp)
                    }
                    is UpdateState.Downloading -> {
                        LiquidProgressBar(progress = state.progress / 100f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                if (state.progress >= 0) "${state.progress}%" else "Descargando…",
                                color = UpTeal,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                            )
                            Text(formatBytes(state.bytes), color = UpMuted, fontSize = 12.sp)
                        }
                    }
                    is UpdateState.Installing, is UpdateState.NeedsPermission -> {
                        LiquidProgressBar(progress = 1f, indeterminate = true)
                    }
                    else -> Unit
                }

                when (state) {
                    is UpdateState.Available -> NotesList(state.info.notes)
                    is UpdateState.Downloading -> NotesList(state.info.notes, maxHeight = 160.dp)
                    is UpdateState.ReadyToInstall -> NotesList(state.info.notes, maxHeight = 160.dp)
                    is UpdateState.NeedsPermission -> {
                        Text(
                            "Para instalar la actualización encima de la app, activa «Instalar apps desconocidas» " +
                                "para Super TV. Después toca Instalar de nuevo.",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        )
                        NotesList(state.info.notes, maxHeight = 140.dp)
                    }
                    is UpdateState.Installed -> NotesList(state.notes, maxHeight = 240.dp)
                    is UpdateState.UpToDate -> Text(
                        "Ya tienes la última versión publicada.",
                        color = UpMuted,
                        fontSize = 13.sp,
                    )
                    is UpdateState.Failed -> Text(
                        state.message,
                        color = Color(0xFFFFB4AB),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                    )
                    else -> Unit
                }

                if (info != null && info.notes.isNotEmpty() &&
                    state !is UpdateState.Available && state !is UpdateState.Downloading &&
                    state !is UpdateState.ReadyToInstall && state !is UpdateState.NeedsPermission
                ) {
                    NotesList(info.notes, maxHeight = 140.dp)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    when (state) {
                        is UpdateState.Available -> {
                            TvButton("Más tarde", primary = false, onClick = onLater)
                            Spacer(Modifier.width(10.dp))
                            TvButton("Actualizar", primary = true, onClick = onDownload, focusRequester = primaryFocus)
                        }
                        is UpdateState.Downloading -> {
                            TvButton("Cancelar", primary = false, onClick = onCancelDownload)
                        }
                        is UpdateState.ReadyToInstall -> {
                            TvButton("Después", primary = false, onClick = onLater)
                            Spacer(Modifier.width(10.dp))
                            TvButton("Instalar", primary = true, onClick = onInstall, focusRequester = primaryFocus)
                        }
                        is UpdateState.NeedsPermission -> {
                            TvButton("Más tarde", primary = false, onClick = onLater)
                            Spacer(Modifier.width(10.dp))
                            TvButton("Instalar", primary = true, onClick = onInstall, focusRequester = primaryFocus)
                        }
                        is UpdateState.Failed -> {
                            TvButton("Cerrar", primary = false, onClick = onDismiss)
                            if (state.info != null) {
                                Spacer(Modifier.width(10.dp))
                                TvButton("Reintentar", primary = true, onClick = onRetry, focusRequester = primaryFocus)
                            }
                        }
                        is UpdateState.UpToDate, is UpdateState.Installed -> {
                            TvButton("Genial", primary = true, onClick = onDismiss, focusRequester = primaryFocus)
                        }
                        UpdateState.Checking, is UpdateState.Installing -> Unit
                        UpdateState.Idle -> TvButton("Cerrar", primary = false, onClick = onDismiss)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (info != null) {
                        Text(
                            "Ver release en GitHub",
                            color = UpTeal,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .tvRemoteClickable(RoundedCornerShape(8.dp)) { onOpenRelease(info.releaseUrl) }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                        )
                    } else {
                        Spacer(Modifier.width(1.dp))
                    }
                    if (state is UpdateState.Available) {
                        Text(
                            "No volver a preguntar",
                            color = UpMuted,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .tvRemoteClickable(RoundedCornerShape(8.dp)) { onSkip(state.info) }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                        )
                    }
                }
            }
        }
    }
}
