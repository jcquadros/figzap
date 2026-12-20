@file:OptIn(ExperimentalMaterial3Api::class)

package com.figzap.app.ui

import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.widget.ImageView
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.figzap.app.data.Pack
import com.figzap.app.data.PackStore
import com.figzap.app.media.AudioClip
import com.figzap.app.media.Fit
import com.figzap.app.media.Kind
import com.figzap.app.media.MediaFrames
import com.figzap.app.media.MediaInfo
import com.figzap.app.media.StickerMaker
import com.figzap.app.media.StickerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.min

private const val MAX_ANIMATED_MS = 8_000L
private const val MAX_AUDIO_MS = 10_000L
private const val MIN_LEN_MS = 500L

@Composable
fun CreateScreen(
    uri: Uri,
    packs: List<Pack>,
    preselectedPackId: String?,
    onBack: () -> Unit,
    onSaved: (packId: String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    val probe by produceState<Result<MediaInfo>?>(null, uri) {
        value = withContext(Dispatchers.IO) { runCatching { MediaFrames.probe(ctx, uri) } }
    }

    val available = packs.filter { !it.isFull }
    var withAudio by remember { mutableStateOf(false) }
    var startMs by remember { mutableFloatStateOf(0f) }
    var lengthMs by remember { mutableFloatStateOf(3_000f) }
    var fps by remember { mutableIntStateOf(10) }
    var fit by remember { mutableStateOf(Fit.CROP) }
    var emoji by remember { mutableStateOf("😂") }
    var targetId by remember { mutableStateOf(preselectedPackId?.takeIf { id -> available.any { it.id == id } }) }
    var newPackName by remember { mutableStateOf("") }
    var newPackAnimated by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf<String?>(null) }
    var clipUri by remember { mutableStateOf<Uri?>(null) }
    var initialized by remember { mutableStateOf(false) }

    val info = probe?.getOrNull()

    // Ajustes iniciais quando a mídia é lida.
    LaunchedEffect(info) {
        if (info != null && !initialized) {
            initialized = true
            val animatedMedia = info.kind != Kind.IMAGE
            newPackAnimated = animatedMedia
            if (info.durationMs > 0) lengthMs = min(3_000L, info.durationMs).toFloat().coerceAtLeast(MIN_LEN_MS.toFloat())
            if (targetId == null) {
                targetId = available.firstOrNull { it.animated == animatedMedia }?.id
            }
        }
    }

    val target = available.firstOrNull { it.id == targetId }
    val targetAnimated = target?.animated ?: newPackAnimated

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(bottom = pad.calculateBottomPadding())
        ) {
            GradientHeader("Nova figurinha", kindLabel(info?.kind), onBack = { if (!busy) onBack() })

            when {
                probe == null -> Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                info == null -> Text(
                    "Não consegui abrir esse arquivo. Tente outra foto, GIF ou vídeo.",
                    modifier = Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.error,
                )

                else -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Preview(uri, info, startMs.toLong(), fit)

                    // Com ou sem áudio
                    Section("Tipo de figurinha") {
                        val audioPossible = info.kind == Kind.VIDEO
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ModeCard(
                                "🔇", "Sem áudio", "Entra num pacote do app",
                                selected = !withAudio, enabled = true, modifier = Modifier.weight(1f),
                            ) { withAudio = false }
                            ModeCard(
                                "🔊", "Com áudio", "Finaliza no WhatsApp",
                                selected = withAudio, enabled = audioPossible && !busy, modifier = Modifier.weight(1f),
                            ) { withAudio = true }
                        }
                        if (!audioPossible) {
                            Hint("Com áudio funciona a partir de vídeo. Para foto ou GIF com som, use o editor de figurinhas do WhatsApp e grave ou escolha o áudio lá.")
                        } else if (withAudio && !info.hasAudio) {
                            Hint("Esse vídeo não tem som. Dá para gravar a voz ou escolher um áudio no editor do WhatsApp depois.")
                        }
                    }

                    // Trecho
                    if (info.kind != Kind.IMAGE) {
                        val limit = if (withAudio) MAX_AUDIO_MS else MAX_ANIMATED_MS
                        val maxStart = (info.durationMs - MIN_LEN_MS).coerceAtLeast(0L).toFloat()
                        val showLength = withAudio || targetAnimated
                        Section("Trecho") {
                            if (maxStart > 0f) {
                                LabeledSlider("Começa em", secs(startMs), startMs, 0f..maxStart) {
                                    startMs = it
                                    val room = (info.durationMs - it.toLong()).coerceAtLeast(MIN_LEN_MS).toFloat()
                                    if (lengthMs > room) lengthMs = room
                                }
                            }
                            if (showLength) {
                                val maxLen = min(limit, info.durationMs - startMs.toLong()).toFloat()
                                if (maxLen > MIN_LEN_MS) {
                                    if (lengthMs > maxLen) lengthMs = maxLen
                                    LabeledSlider("Duração", secs(lengthMs), lengthMs, MIN_LEN_MS.toFloat()..maxLen) {
                                        lengthMs = it
                                    }
                                }
                            } else {
                                Hint("Pacote de figurinhas paradas: vai usar só o quadro do ponto de início.")
                            }
                            if (!withAudio && targetAnimated) {
                                Text("Quadros por segundo", style = MaterialTheme.typography.labelLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(8, 10, 15).forEach { f -> GreenChip(fps == f, "$f fps") { fps = f } }
                                }
                            }
                        }
                    } else if (targetAnimated && !withAudio) {
                        Hint("Imagem parada num pacote animado vira uma figurinha animada de 2 quadros, porque o WhatsApp não mistura os tipos.")
                    }

                    Section("Enquadramento") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GreenChip(fit == Fit.CROP, "Preencher (corta)") { fit = Fit.CROP }
                            GreenChip(fit == Fit.FIT, "Inteira (bordas transparentes)") { fit = Fit.FIT }
                        }
                    }

                    if (!withAudio) {
                        Section("Pacote") {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                available.forEach { p ->
                                    GreenChip(targetId == p.id, "${p.name} · ${packTypeLabel(p.animated)}") { targetId = p.id }
                                }
                                GreenChip(targetId == null, "+ Novo pacote") { targetId = null }
                            }
                            if (targetId == null) {
                                OutlinedTextField(
                                    value = newPackName,
                                    onValueChange = { newPackName = it.take(60) },
                                    label = { Text("Nome do novo pacote") },
                                    placeholder = { Text("Minhas figurinhas") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GreenChip(newPackAnimated, "Animadas") { newPackAnimated = true }
                                    GreenChip(!newPackAnimated, "Paradas") { newPackAnimated = false }
                                }
                            }
                            OutlinedTextField(
                                value = emoji,
                                onValueChange = { emoji = it.take(8) },
                                label = { Text("Emoji da figurinha") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }

                    if (busy) {
                        if (withAudio) {
                            LinearProgressIndicator(Modifier.fillMaxWidth(), color = WaGreen)
                        } else {
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(), color = WaGreen)
                        }
                    }

                    Button(
                        onClick = {
                            error = null
                            busy = true
                            progress = 0f
                            scope.launch {
                                try {
                                    if (withAudio) {
                                        val file = AudioClip.makeSquareClip(
                                            ctx, uri, startMs.toLong(), lengthMs.toLong(), fit,
                                        )
                                        clipUri = withContext(Dispatchers.IO) { AudioClip.saveToGallery(ctx, file) }
                                    } else {
                                        val packId = targetId ?: withContext(Dispatchers.IO) {
                                            PackStore.create(ctx, newPackName, newPackAnimated).id
                                        }
                                        val animated = target?.animated ?: newPackAnimated
                                        val opt = StickerOptions(startMs.toLong(), lengthMs.toLong(), fps, fit)
                                        val result = withContext(Dispatchers.Default) {
                                            StickerMaker.make(ctx, uri, info, opt, animated) { p -> progress = p }
                                        }
                                        val emojis = listOf(emoji.trim()).filter { it.isNotEmpty() }
                                            .ifEmpty { listOf("😀") }
                                        withContext(Dispatchers.IO) {
                                            PackStore.addSticker(ctx, packId, result.webp, result.thumb, emojis)
                                        }
                                        onSaved(packId)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: OutOfMemoryError) {
                                    error = "Faltou memória. Use um trecho mais curto ou menos fps."
                                } catch (e: Exception) {
                                    error = e.message ?: "Algo deu errado"
                                } finally {
                                    busy = false
                                }
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().height(58.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color.White),
                    ) {
                        Text(
                            if (withAudio) "Preparar vídeo com som" else "Criar figurinha",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.navigationBarsPadding().height(8.dp))
                }
            }
        }
    }

    clipUri?.let { saved ->
        AlertDialog(
            onDismissRequest = { clipUri = null },
            title = { Text("Vídeo pronto 🔊") },
            text = {
                Text(
                    "Salvei em Filmes/FigZap, já quadrado e cortado.\n\n" +
                        "No WhatsApp: abra uma conversa › figurinhas › Criar › escolha o vídeo do FigZap › " +
                        "toque no ícone de som e mantenha o áudio original › Enviar.\n\n" +
                        "A figurinha com som depende da sua versão do WhatsApp, que ainda está liberando o recurso aos poucos."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    clipUri = null
                    if (!AudioClip.openWhatsApp(ctx)) error = "WhatsApp não encontrado neste celular"
                }) { Text("Abrir WhatsApp") }
            },
            dismissButton = {
                TextButton(onClick = {
                    clipUri = null
                    AudioClip.share(ctx, saved)
                }) { Text("Compartilhar") }
            },
        )
    }
}

@Composable
private fun Preview(uri: Uri, info: MediaInfo, startMs: Long, fit: Fit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(28.dp))
            .checkerboard(scheme.surfaceVariant, scheme.surfaceVariant.copy(alpha = 0.5f), 36f)
    ) {
        if (info.kind == Kind.VIDEO) {
            val frame by produceState<ImageBitmap?>(null, uri, startMs) {
                delay(150)
                value = withContext(Dispatchers.IO) { MediaFrames.videoFrame(ctx, uri, startMs)?.asImageBitmap() }
            }
            frame?.let {
                Image(
                    it,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = if (fit == Fit.CROP) ContentScale.Crop else ContentScale.Fit,
                )
            }
        } else {
            val drawable by produceState<Drawable?>(null, uri) {
                value = withContext(Dispatchers.IO) {
                    runCatching {
                        ImageDecoder.decodeDrawable(ImageDecoder.createSource(ctx.contentResolver, uri))
                    }.getOrNull()
                }
            }
            AndroidView(
                factory = { c -> ImageView(c) },
                modifier = Modifier.fillMaxSize(),
                update = { iv ->
                    iv.scaleType = if (fit == Fit.CROP) ImageView.ScaleType.CENTER_CROP else ImageView.ScaleType.FIT_CENTER
                    val d = drawable
                    if (iv.drawable !== d) {
                        iv.setImageDrawable(d)
                        (d as? AnimatedImageDrawable)?.start()
                    }
                },
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun ModeCard(
    icon: String,
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(shape)
            .border(2.dp, if (selected) WaGreen else scheme.outline.copy(alpha = 0.4f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp),
    ) {
        Text(icon, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(4.dp))
        Text(
            title,
            fontWeight = FontWeight.Bold,
            color = if (enabled) scheme.onSurface else scheme.onSurface.copy(alpha = 0.4f),
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.5f),
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(valueText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = WaTeal, activeTrackColor = WaGreen),
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun secs(ms: Float) = String.format(Locale.US, "%.1fs", ms / 1000f)

private fun kindLabel(kind: Kind?) = when (kind) {
    Kind.IMAGE -> "Foto"
    Kind.GIF -> "GIF"
    Kind.VIDEO -> "Vídeo"
    null -> "Lendo arquivo…"
}
