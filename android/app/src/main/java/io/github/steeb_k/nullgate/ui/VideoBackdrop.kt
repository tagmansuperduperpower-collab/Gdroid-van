package io.github.steeb_k.nullgate.ui

import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Muted, looping, full-screen "cover" video backdrop. The video keeps its own
 * aspect ratio and is centred; the parts outside the screen are clipped. It
 * fills the whole phone screen, including behind the status bar and dock.
 */
@Composable
fun VideoBackdrop(uriString: String, modifier: Modifier = Modifier, alpha: Float = 0.35f) {
    var aspect by remember(uriString) { mutableFloatStateOf(16f / 9f) }
    BoxWithConstraints(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        val containerAspect = if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else 1f
        val targetWidth: androidx.compose.ui.unit.Dp
        val targetHeight: androidx.compose.ui.unit.Dp
        if (aspect > containerAspect) {
            targetWidth = maxHeight * aspect
            targetHeight = maxHeight
        } else {
            targetWidth = maxWidth
            targetHeight = maxWidth / aspect
        }
        AndroidView(
            // requiredSize lets the video stay larger than the screen so the
            // centre crop works; the parent Box clips the overflowing edges.
            modifier = Modifier.requiredSize(targetWidth, targetHeight),
            factory = { context ->
                VideoView(context).apply {
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                    setOnPreparedListener { mp ->
                        if (mp.videoWidth > 0 && mp.videoHeight > 0) {
                            aspect = mp.videoWidth.toFloat() / mp.videoHeight.toFloat()
                        }
                        mp.isLooping = true
                        mp.setVolume(0f, 0f)
                        mp.start()
                    }
                }
            },
            update = { view ->
                view.alpha = alpha
                if (view.tag != uriString) {
                    view.tag = uriString
                    runCatching { view.setVideoURI(Uri.parse(uriString)) }
                        .onFailure { view.setBackgroundColor(android.graphics.Color.TRANSPARENT) }
                }
            },
            onRelease = { view -> runCatching { view.stopPlayback() } },
        )
    }
}
