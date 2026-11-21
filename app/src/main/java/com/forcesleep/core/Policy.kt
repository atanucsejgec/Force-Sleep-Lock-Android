package com.forcesleep.core

import java.time.Instant
import java.time.LocalDateTime

/** A foreground window as seen by the accessibility service. */
data class Window(val pkg: String, val className: String?, val texts: List<String>)

data class PolicyContext(
    val now: LocalDateTime,
    val nowInstant: Instant,
    val autoTime: Boolean,
    val autoTimeZone: Boolean,
    val unlockUntil: Instant?,
    val protection: Protection,
    /** Default dialer role holder and current keyboard, resolved at runtime. */
    val extraAllowed: Set<String>,
    val settingsPassUntil: Instant?,
    val adminActive: Boolean = true,
    val setupDone: Boolean = true,
    /** Debug-only: pretend it is block time. */
    val forceNight: Boolean = false,
)

enum class Verdict { ALLOW, BLOCK_NIGHT, BLOCK_CLOCK, BLOCK_GUARD }

object Policy {
    const val APP_NAME = "Force Sleep"
    const val SETTINGS = "com.android.settings"

    val ALWAYS_ALLOWED: Set<String> = setOf(
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.android.server.telecom",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.forcesleep",
        "com.sec.android.app.launcher",
        "com.android.systemui",
    )

    /** Packages whose screens can switch off or remove Force Sleep. */
    val GUARDED_PACKAGES: Set<String> = setOf(
        SETTINGS,
        "com.samsung.accessibility",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
    )

    fun decide(w: Window, c: PolicyContext): Verdict {
        if (!c.protection.isActive(c.nowInstant)) return Verdict.ALLOW
        if (c.setupDone && isGuardScreen(w, c)) return Verdict.BLOCK_GUARD
        if (c.unlockUntil != null && c.nowInstant.isBefore(c.unlockUntil)) return Verdict.ALLOW

        val allowed = w.pkg in ALWAYS_ALLOWED || w.pkg in c.extraAllowed
        if (!c.autoTime || !c.autoTimeZone) {
            val pass = w.pkg == SETTINGS && c.settingsPassUntil != null && c.nowInstant.isBefore(c.settingsPassUntil)
            return if (allowed || pass) Verdict.ALLOW else Verdict.BLOCK_CLOCK
        }
        if (c.forceNight || Schedule.isBlockTime(c.now)) {
            return if (allowed) Verdict.ALLOW else Verdict.BLOCK_NIGHT
        }
        return Verdict.ALLOW
    }

    private fun isGuardScreen(w: Window, c: PolicyContext): Boolean {
        if (w.pkg !in GUARDED_PACKAGES) return false
        if (c.adminActive && w.className?.contains("DeviceAdmin") == true) return true
        return w.texts.any { it.contains(APP_NAME, ignoreCase = true) }
    }
}
