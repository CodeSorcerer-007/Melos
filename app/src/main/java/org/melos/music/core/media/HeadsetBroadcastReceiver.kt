package org.melos.music.core.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.util.Log
import org.melos.music.MelosApplication

class HeadsetBroadcastReceiver(
    private val onAudioBecomingNoisy: (() -> Unit)? = null
) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
            Log.d("HeadsetReceiver", "Audio route became noisy; pausing playback.")
            val customHandler = onAudioBecomingNoisy
            if (customHandler != null) {
                customHandler.invoke()
            } else {
                (context?.applicationContext as? MelosApplication)?.container?.audioEngine?.pause()
            }
        }
    }
}
