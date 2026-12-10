package com.forcesleep.core

import java.time.Instant
import java.time.LocalDateTime

/** A foreground window as seen by the accessibility service. */
data class Window(
    val pkg: String,
    val className: String?,
    val texts: List<String>,
    /** Preinstalled (system) app — such apps can suspend, stop or remove Force Sleep. */
    val isSystemApp: Boolean = false,
)

data class PolicyContext(
    val now: LocalDateTime,
    val nowInstant: Instant,
    val autoTime: Boolean,
    val autoTimeZone: Boolean,
    val unlockUntil: Instant?,
    val protection: Protection,
    /** Found on the phone at runtime: default dialer, home screen, camera, clock. */
    val extraAllowed: Set<String>,
    val settingsPassUntil: Instant?,
    val adminActive: Boolean = true,
    val setupDone: Boolean = true,
    /** A phone or WhatsApp call is ringing: the block screen must not hide its answer button. */
    val callAlert: Boolean = false,
)

/** Ordered weakest → strongest; [Policy.decideAll] keeps the strongest. */
enum class Verdict { ALLOW, BLOCK_NIGHT, BLOCK_CLOCK, BLOCK_GUARD }

object Policy {
    const val APP_NAME = "Force Sleep"
    const val SETTINGS = "com.android.settings"
    const val SELF = "com.forcesleep.lite"

    /** Always usable. Phone, home screen, camera and clock are also added at runtime (see [PolicyContext.extraAllowed]). */
    val ALWAYS_ALLOWED: Set<String> = setOf(
        SELF,
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.android.systemui",
        "com.android.server.telecom",
        "com.google.android.dialer",
        "com.android.dialer",
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.android.incallui",
        // Clock / alarm
        "com.google.android.deskclock",
        "com.android.deskclock",
        "com.transsion.deskclock",
        "com.sec.android.app.clockpackage",
        // Camera (gallery stays blocked)
        "com.transsion.camera",
        "com.google.android.GoogleCamera",
        "com.sec.android.app.camera",
    )

    /** Packages whose screens can switch off or remove Force Sleep. */
    val GUARDED_PACKAGES: Set<String> = setOf(
        SETTINGS,
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.transsion.phonemaster",
        "com.samsung.accessibility",
        // Realme / OPPO (ColorOS) security and cleaner apps can stop or restrict us
        "com.coloros.safecenter",
        "com.coloros.phonemanager",
        "com.coloros.securitypermission",
        "com.oplus.safecenter",
        "com.oplus.phonemanager",
    )

    /** Launcher long-press menu items that lead to stopping or removing an app. */
    private val LAUNCHER_DANGER = listOf("App info", "Uninstall", "Pause app", "App details")

    /** Every app window on screen (split screen, pop-ups) must pass; the strongest block wins. */
    fun decideAll(ws: List<Window>, c: PolicyContext): Verdict =
        ws.map { decide(it, c) }.maxOrNull() ?: Verdict.ALLOW

    fun decide(w: Window, c: PolicyContext): Verdict {
        if (!c.protection.isActive(c.nowInstant)) return Verdict.ALLOW
        if (c.setupDone && isGuardScreen(w, c)) return Verdict.BLOCK_GUARD
        if (c.callAlert) return Verdict.ALLOW
        if (c.unlockUntil != null && c.nowInstant.isBefore(c.unlockUntil)) return Verdict.ALLOW

        val allowed = w.pkg in ALWAYS_ALLOWED || w.pkg in c.extraAllowed
        if (!c.autoTime || !c.autoTimeZone) {
            val pass = w.pkg == SETTINGS && c.settingsPassUntil != null && c.nowInstant.isBefore(c.settingsPassUntil)
            return if (allowed || pass) Verdict.ALLOW else Verdict.BLOCK_CLOCK
        }
        if (Schedule.isBlockTime(c.now)) return if (allowed) Verdict.ALLOW else Verdict.BLOCK_NIGHT
        return Verdict.ALLOW
    }

    private fun isGuardScreen(w: Window, c: PolicyContext): Boolean {
        val mentionsUs = w.texts.any { it.contains(APP_NAME, ignoreCase = true) }
        if (w.pkg in GUARDED_PACKAGES) {
            if (c.adminActive && w.className?.contains("DeviceAdmin") == true) return true
            return mentionsUs
        }
        if (!w.isSystemApp || !mentionsUs) return false
        // Allowed system apps (home screen) show our name as a normal icon label; only their
        // long-press menu is dangerous.
        if (w.pkg in ALWAYS_ALLOWED || w.pkg in c.extraAllowed)
            return w.texts.any { t -> LAUNCHER_DANGER.any { t.equals(it, ignoreCase = true) } }
        return true
    }
}
