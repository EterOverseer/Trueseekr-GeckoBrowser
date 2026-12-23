package com.example.browser.engine

import org.mozilla.geckoview.GeckoSession
import java.nio.charset.StandardCharsets

/**
 * Serializes and restores Mozilla GeckoView [GeckoSession.SessionState]
 * as UTF-8 bytes so tab navigation history persists cleanly in Room.
 */
object GeckoSessionStateCodec {
    fun encode(state: GeckoSession.SessionState?): ByteArray? {
        if (state == null) return null
        return runCatching {
            val raw = state.toString()
            if (raw.isBlank()) null else raw.toByteArray(StandardCharsets.UTF_8)
        }.getOrNull()
    }

    fun decode(bytes: ByteArray?): GeckoSession.SessionState? {
        if (bytes == null || bytes.isEmpty()) return null
        return runCatching {
            val raw = String(bytes, StandardCharsets.UTF_8)
            if (raw.isBlank()) null else GeckoSession.SessionState.fromString(raw)
        }.getOrNull()
    }
}
