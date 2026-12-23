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
    /** WhatsApp: name of the open chat, if a chat is open. */
    val chatTitle: String? = null,
    /** WhatsApp: the chat list is on screen. */
    val showsChatList: Boolean = false,
)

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
    /** A phone or WhatsApp call is ringing: the block screen must not hide its answer button. */
    val callAlert: Boolean = false,
    /** Lend mode: the phone is lent and locked to this app/chat. */
    val lend: LendTarget? = null,
    /** The wake-up alarm is ringing or being read. */
    val wakeActive: Boolean = false,
)

/** Ordered weakest → strongest; [Policy.decideAll] keeps the strongest. */
enum class Verdict { ALLOW, BLOCK_NIGHT, BLOCK_CLOCK, BLOCK_GUARD, BLOCK_LEND }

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
        // Camera (gallery stays blocked)
        "com.sec.android.app.camera",
        "com.google.android.GoogleCamera",
    )

    /** Packages whose screens can switch off or remove Force Sleep. */
    val GUARDED_PACKAGES: Set<String> = setOf(
        SETTINGS,
        "com.samsung.accessibility",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
    )

    /** System PIN / fingerprint prompts. */
    private val PIN_PROMPTS = setOf("com.samsung.android.biometrics.app.setting")

    /** Launcher long-press menu items that lead to stopping or removing an app. */
    private val LAUNCHER_DANGER = listOf("App info", "Uninstall", "Pause app")

    /** Every app window on screen (split screen, pop-ups) must pass; the strongest block wins. */
    fun decideAll(ws: List<Window>, c: PolicyContext): Verdict =
        ws.map { decide(it, c) }.maxOrNull() ?: Verdict.ALLOW

    fun decide(w: Window, c: PolicyContext): Verdict {
        // Lend mode only ever restricts further; it is checked first and ignores protection state.
        if (c.lend != null && !Lend.allows(c.lend, w, c.wakeActive)) return Verdict.BLOCK_LEND
        if (!c.protection.isActive(c.nowInstant)) return Verdict.ALLOW
        if (c.setupDone && isGuardScreen(w, c)) return Verdict.BLOCK_GUARD
        if (c.callAlert) return Verdict.ALLOW
        if (c.unlockUntil != null && c.nowInstant.isBefore(c.unlockUntil)) return Verdict.ALLOW

        val allowed = w.pkg in ALWAYS_ALLOWED || w.pkg in c.extraAllowed
        if (!c.autoTime || !c.autoTimeZone) {
            val pass = w.pkg == SETTINGS && c.settingsPassUntil != null && c.nowInstant.isBefore(c.settingsPassUntil)
            return if (allowed || pass) Verdict.ALLOW else Verdict.BLOCK_CLOCK
        }
        if (c.forceNight || Schedule.isBlockTime(c.now)) {
            return if (allowed || w.pkg in PaymentApps.APPS) Verdict.ALLOW else Verdict.BLOCK_NIGHT
        }
        return Verdict.ALLOW
    }

    private fun isGuardScreen(w: Window, c: PolicyContext): Boolean {
        val mentionsUs = w.texts.any { it.contains(APP_NAME, ignoreCase = true) }
        if (w.pkg in GUARDED_PACKAGES) {
            if (c.adminActive && w.className?.contains("DeviceAdmin") == true) return true
            return mentionsUs
        }
        if (!w.isSystemApp || !mentionsUs) return false
        if (w.pkg in PIN_PROMPTS) return false // shows our name when we ask for the owner's PIN; can't change anything
        // Allowed system apps (launcher) show our name as a normal icon label; only their
        // long-press menu is dangerous.
        if (w.pkg in ALWAYS_ALLOWED) return w.texts.any { t -> LAUNCHER_DANGER.any { t.equals(it, ignoreCase = true) } }
        return true
    }
}
