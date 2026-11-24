package org.melos.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.melos.music.core.scanner.MediaStoreScanner
import org.melos.music.ui.navigation.MelosAppScaffold
import org.melos.music.ui.theme.MelosTheme

class MainActivity : ComponentActivity() {

    private val mediaStoreScanner by lazy {
        MediaStoreScanner(this)
    }

    private val audioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.entries.any { it.value }
        if (granted) {
            scanLocalMusic()
        } else {
            Toast.makeText(this, "Storage permission is needed to scan your music", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as MelosApplication

        // Handle intent if user opened an audio file from external file manager
        handleIncomingIntent(intent, app)

        setContent {
            val isOledDark by app.container.userPreferencesRepository.isOledDarkTheme.collectAsState(initial = true)
            val isSystemDark = isSystemInDarkTheme()
            val useDarkTheme = isOledDark || isSystemDark

            MelosTheme(darkTheme = useDarkTheme) {
                MelosAppScaffold(
                    app = app,
                    onScanMusic = { requestPermissionsAndScan() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val app = application as MelosApplication
        handleIncomingIntent(intent, app)
    }

    private fun handleIncomingIntent(intent: Intent?, app: MelosApplication) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            val uri = intent.data ?: return
            lifecycleScope.launch {
                val track = mediaStoreScanner.parseSingleUri(uri)
                if (track != null) {
                    app.container.audioEngine.playTrack(track)
                }
            }
        }
    }

    private fun requestPermissionsAndScan() {
        val permissions = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions.add(Manifest.permission.READ_MEDIA_AUDIO)
            permissions.add(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            permissions.add(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        val missing = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isEmpty()) {
            scanLocalMusic()
        } else {
            audioPermissionLauncher.launch(missing.toTypedArray())
        }
    }

    private fun scanLocalMusic() {
        val app = application as MelosApplication
        lifecycleScope.launch {
            Toast.makeText(this@MainActivity, "Scanning for music files...", Toast.LENGTH_SHORT).show()
            val tracks = mediaStoreScanner.scanAllAudio()
            if (tracks.isNotEmpty()) {
                app.container.musicRepository.insertOrUpdateTracks(tracks)
                Toast.makeText(this@MainActivity, "Found and loaded ${tracks.size} tracks", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this@MainActivity, "No audio files detected on storage", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
