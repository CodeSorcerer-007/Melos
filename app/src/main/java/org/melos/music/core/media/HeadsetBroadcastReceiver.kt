package org.melos.music.core.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.util.Log

class HeadsetBroadcastReceiver(
    private val onAudioBecomingNoisy: () -> Unit = {}
) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
            Log.d("HeadsetReceiver", "Headset unplugged or Bluetooth audio route disconnected. Pausing playback.")
            onAudioBecomingNoisy()
        }
    }
}
