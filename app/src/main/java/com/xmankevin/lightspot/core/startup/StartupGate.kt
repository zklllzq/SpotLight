package com.xmankevin.lightspot.core.startup

import kotlinx.coroutines.delay

class StartupReadyToken private constructor(val nonce: Long) {
    companion object {
        internal fun issue(nonce: Long): StartupReadyToken = StartupReadyToken(nonce)
    }
}

class StartupGate {
    @Volatile
    var ready: Boolean = false
        private set
    private var token: StartupReadyToken? = null

    @Synchronized
    fun markReady(): StartupReadyToken {
        token?.let { return it }
        val issued = StartupReadyToken.issue(System.nanoTime())
        token = issued
        ready = true
        return issued
    }

    fun requireReady(): StartupReadyToken {
        return token ?: error("StartupGate.Ready 前不得访问 DeferredRuntime")
    }

    suspend fun awaitReady() {
        while (!ready) {
            delay(16)
        }
        requireReady()
    }
}
