@file:OptIn(ExperimentalMaterial3Api::class)

package com.figzap.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.figzap.app.data.Pack
import com.figzap.app.data.PackStore
import com.figzap.app.data.Sticker
import com.figzap.app.data.StickerContentProvider
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PackScreen(
    pack: Pack,
    onBack: () -> Unit,
    onAddSticker: () -> Unit,
    onChanged: () -> Unit,
    onDeleted: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var stickerToDelete by remember { mutableStateOf<Sticker?>(null) }
    var confirmDeletePack by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }

    val waLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val msg = if (r.resultCode == Activity.RESULT_CANCELED) {
            r.data?.getStringExtra("validation_error")?.let { "O WhatsApp recusou: $it" }
        } else {
            "Pacote enviado pro WhatsApp!"
        }
        if (msg != null) scope.launch { snackbar.showSnackbar(msg) }
    }

    fun addToWhatsApp() {
        val intent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
            putExtra("sticker_pack_id", pack.id)
            putExtra("sticker_pack_authority", StickerContentProvider.authority(ctx))
            putExtra("sticker_pack_name", pack.name)
        }
        try {
            waLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar("WhatsApp não encontrado neste celular") }
        }
    }

    val count = pack.stickers.size
    val missing = (PackStore.MIN_STICKERS - count).coerceAtLeast(0)
    val dir = PackStore.dir(ctx, pack.id)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (!pack.isFull) {
                FloatingActionButton(onClick = onAddSticker, containerColor = WaGreen, contentColor = Color.White) {
                    Icon(Icons.Filled.Add, contentDescription = "Adicionar figurinha")
                }
            }
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 8.dp) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (missing > 0) {
                        Text(
                            "Faltam $missing para liberar (o WhatsApp pede no mínimo 3).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Button(
                        onClick = { addToWhatsApp() },
                        enabled = missing == 0,
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = WaGreen, contentColor = Color.White),
                    ) {
                        Text("Adicionar ao WhatsApp", fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(bottom = pad.calculateBottomPadding())) {
            GradientHeader(
                title = pack.name,
                subtitle = "$count/${PackStore.MAX_STICKERS} · ${packTypeLabel(pack.animated)}",
                onBack = onBack,
            ) {
                IconButton(onClick = { renaming = true }) {
                    Icon(Icons.Filled.Edit, contentDescription = "Renomear", tint = Color.White)
                }
                IconButton(onClick = { confirmDeletePack = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Apagar pacote", tint = Color.White)
                }
            }
            if (count == 0) {
                Text(
                    "Pacote vazio. Toque no + para criar a primeira figurinha.",
                    modifier = Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(pack.stickers, key = { it.file }) { s ->
                    StickerImage(
                        File(dir, s.thumb),
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clickable { stickerToDelete = s },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }

    stickerToDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { stickerToDelete = null },
            title = { Text("Remover figurinha?") },
            text = { Text("Ela sai deste pacote. Se o pacote já está no WhatsApp, toque em Adicionar de novo para atualizar.") },
            confirmButton = {
                TextButton(onClick = {
                    PackStore.removeSticker(ctx, pack.id, s)
                    stickerToDelete = null
                    onChanged()
                }) { Text("Remover") }
            },
            dismissButton = { TextButton(onClick = { stickerToDelete = null }) { Text("Cancelar") } },
        )
    }

    if (confirmDeletePack) {
        AlertDialog(
            onDismissRequest = { confirmDeletePack = false },
            title = { Text("Apagar pacote?") },
            text = { Text("Todas as figurinhas de \"${pack.name}\" serão apagadas do app. Não dá para desfazer.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeletePack = false
                    PackStore.delete(ctx, pack.id)
                    onDeleted()
                }) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { confirmDeletePack = false }) { Text("Cancelar") } },
        )
    }

    if (renaming) {
        var name by remember { mutableStateOf(pack.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Renomear pacote") },
            text = {
                OutlinedTextField(value = name, onValueChange = { name = it.take(60) }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    PackStore.rename(ctx, pack.id, name)
                    renaming = false
                    onChanged()
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancelar") } },
        )
    }
}
