package com.figzap.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.IntentCompat
import com.figzap.app.data.PackStore
import com.figzap.app.ui.CreateScreen
import com.figzap.app.ui.FigZapTheme
import com.figzap.app.ui.HomeScreen
import com.figzap.app.ui.PackScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val shared: Uri? = if (savedInstanceState == null && intent?.action == Intent.ACTION_SEND) {
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            null
        }
        setContent {
            FigZapTheme { App(shared) }
        }
    }
}

private sealed interface Screen {
    data object Home : Screen
    data class PackDetail(val id: String) : Screen
    data class Create(val uri: Uri, val packId: String?) : Screen
}

@Composable
private fun App(sharedUri: Uri?) {
    val ctx = LocalContext.current
    var screen by remember { mutableStateOf<Screen>(if (sharedUri != null) Screen.Create(sharedUri, null) else Screen.Home) }
    var refresh by remember { mutableIntStateOf(0) }
    var pickForPack by remember { mutableStateOf<String?>(null) }

    val packs = remember(refresh, screen) { PackStore.list(ctx) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) screen = Screen.Create(uri, pickForPack)
    }

    fun pickMedia(packId: String?) {
        pickForPack = packId
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
    }

    BackHandler(enabled = screen != Screen.Home) {
        val s = screen
        screen = if (s is Screen.Create && s.packId != null) Screen.PackDetail(s.packId) else Screen.Home
    }

    when (val s = screen) {
        Screen.Home -> HomeScreen(
            packs = packs,
            onOpenPack = { screen = Screen.PackDetail(it.id) },
            onNewSticker = { pickMedia(null) },
            onNewPack = { name, animated ->
                val p = PackStore.create(ctx, name, animated)
                refresh++
                screen = Screen.PackDetail(p.id)
            },
        )

        is Screen.PackDetail -> {
            val pack = packs.firstOrNull { it.id == s.id }
            if (pack == null) {
                screen = Screen.Home
            } else {
                PackScreen(
                    pack = pack,
                    onBack = { screen = Screen.Home },
                    onAddSticker = { pickMedia(pack.id) },
                    onChanged = { refresh++ },
                    onDeleted = {
                        refresh++
                        screen = Screen.Home
                    },
                )
            }
        }

        is Screen.Create -> CreateScreen(
            uri = s.uri,
            packs = packs,
            preselectedPackId = s.packId,
            onBack = { screen = if (s.packId != null) Screen.PackDetail(s.packId) else Screen.Home },
            onSaved = { id ->
                refresh++
                screen = Screen.PackDetail(id)
            },
        )
    }
}
