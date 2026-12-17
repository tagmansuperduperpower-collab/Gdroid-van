package io.github.steeb_k.nullgate

import android.Manifest
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import android.view.Choreographer
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import io.github.steeb_k.nullgate.engine.EngineHolder
import io.github.steeb_k.nullgate.engine.NullgateVpnService
import io.github.steeb_k.nullgate.engine.VoiceChat
import io.github.steeb_k.nullgate.ui.AppScreen
import io.github.steeb_k.nullgate.ui.GvanIntro
import io.github.steeb_k.nullgate.ui.NullgateTheme

class MainActivity : ComponentActivity() {

    private var pendingScan: ((String?) -> Unit)? = null
    private var incomingInvite by mutableStateOf<String?>(null)
    private var pendingMicAction: (() -> Unit)? = null

    private val scanLauncher = registerForActivityResult(ScanContract()) { res ->
        val cb = pendingScan
        pendingScan = null
        cb?.invoke(res.contents)
    }

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* best effort */ }

    private val requestMicrophone =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val action = pendingMicAction
            pendingMicAction = null
            if (granted) action?.invoke() else if (action != null) VoiceChat.reportPermissionDenied()
        }

    private val vpnConsent =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            if (res.resultCode == RESULT_OK) {
                EngineHolder.onVpnConsentGranted(applicationContext)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        incomingInvite = intent?.dataString
        // API 30+: adjustNothing + Compose IME insets (no resize, no double inset).
        // API < 30: legacy resize mode so the keyboard still pushes the composer up.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        enableEdgeToEdge()
        enterFullscreen()

        setContent {
            NullgateTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    var introDone by remember { mutableStateOf(false) }
                    Box(Modifier.fillMaxSize()) {
                        AppScreen(
                            onScanTicket = ::scanTicket,
                            onEnableRouting = ::requestVpnConsent,
                            onVoiceChat = ::toggleVoiceChat,
                            incomingInvite = incomingInvite,
                            onInviteConsumed = { incomingInvite = null },
                        )
                        if (!introDone) {
                            GvanIntro(onFinished = { introDone = true })
                        }
                    }
                }
            }
        }

        // Everything that isn't needed for the first frame waits for it: the
        // notification-permission dialog used to pop over the splash (and its
        // window-resume work competed with the first composition), and the
        // service start boots the engine. The Compose tree paints, then they run.
        Choreographer.getInstance().postFrameCallback {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }
            NullgateVpnService.start(applicationContext)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        incomingInvite = intent?.dataString
    }

    override fun onResume() {
        super.onResume()
        // Foreground: run the engine at its interactive cadence (see EngineHolder).
        EngineHolder.setActivityResumed(true)
    }

    override fun onPause() {
        super.onPause()
        EngineHolder.setActivityResumed(false)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterFullscreen()
    }

    private fun enterFullscreen() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun scanTicket(onResult: (String?) -> Unit) {
        pendingScan = onResult
        val opts = ScanOptions()
            .setOrientationLocked(false)
            .setCaptureActivity(PortraitCaptureActivity::class.java)
            .setBeepEnabled(false)
            .setPrompt("Scan a GVAN join ticket")
        scanLauncher.launch(opts)
    }

    /** Show the system VPN consent dialog if needed, then establish routing. */
    private fun requestVpnConsent() {
        val intent = VpnService.prepare(this)
        if (intent != null) {
            vpnConsent.launch(intent)
        } else {
            EngineHolder.onVpnConsentGranted(applicationContext)
        }
    }

    private fun toggleVoiceChat() {
        if (VoiceChat.active.value || VoiceChat.starting.value) {
            VoiceChat.stop()
            return
        }
        val status = EngineHolder.status.value
        if (status?.online != true) {
            Toast.makeText(this, "Join a network to use voice chat", Toast.LENGTH_SHORT).show()
            return
        }
        if (VoiceChat.hasPermission(this)) {
            VoiceChat.startAsync(applicationContext)
        } else {
            pendingMicAction = { VoiceChat.startAsync(applicationContext) }
            requestMicrophone.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}
