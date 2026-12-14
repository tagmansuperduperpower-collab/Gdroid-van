package io.github.steeb_k.nullgate

import android.app.Application
import android.util.Log

class NullgateApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Wire up the Android trust store + DNS context for iroh before any engine
        // component (service / activity) can start a connection.
        //
        // This loads libipn_mobile and runs its JNI init. Doing that inline here (on
        // the main thread, before the first frame) was a visible part of the
        // "opening the app is laggy" startup: a ~20 MB .so load plus its JNI work.
        // Run it on a worker instead; `ensureInitialized` is synchronized and
        // idempotent, and EngineHolder calls it again on its IO thread before the
        // engine starts, so the engine can never race ahead of this.
        Thread({
            runCatching { RustlsSetup.ensureInitialized(this) }
                .onFailure { Log.w("NullgateApp", "rustls init failed; retried before engine start", it) }
        }, "rustls-init").start()
    }
}
