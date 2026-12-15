package io.github.steeb_k.nullgate.ui

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Muted, looping, full-screen "cover" video backdrop: the video always fills
 * the available space (cropped, aspect preserved) and loops forever.
 */
@Composable
fun VideoBackdrop(uriString: String, modifier: Modifier = Modifier, alpha: Float = 0.35f) {
    var aspect by remember(uriString) { mutableFloatStateOf(16f / 9f) }
    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val w = maxWidth.value
        val h = maxHeight.value
        val containerAspect = if (h > 0f) w / h else 1f
        val targetWidth = if (aspect > containerAspect) (h * aspect).dp else maxWidth
        val targetHeight = if (aspect > containerAspect) maxHeight else (w / aspect).dp
        AndroidView(
            modifier = Modifier.size(targetWidth, targetHeight),
            factory = { context ->
                VideoView(context).apply {
                    setOnPreparedListener { mp ->
                        if (mp.videoWidth > 0 && mp.videoHeight > 0) {
                            aspect = mp.videoWidth.toFloat() / mp.videoHeight.toFloat()
                        }
                        mp.isLooping = true
                        mp.setVolume(0f, 0f)
                        start()
                    }
                    setVideoURI(Uri.parse(uriString))
                }
            },
            update = { view -> view.alpha = alpha },
            onRelease = { view -> runCatching { view.stopPlayback() } },
        )
    }
}
