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
    /** Usage access (needed by payment mode) is still off, so its switch must stay reachable. */
    val usageAccessMissing: Boolean = false,
    /** "Appear on top" (needed by payment mode without the computer command) is still off. */
    val overlayAccessMissing: Boolean = false,
)

/** Ordered weakest → strongest; [Policy.decideAll] keeps the strongest. */
enum class Verdict { ALLOW, BLOCK_NIGHT, BLOCK_CLOCK, BLOCK_GUARD, BLOCK_LEND }

object Policy {
    const val APP_NAME = "Force Sleep"
    const val SETTINGS = "com.android.settings"
    const val LAUNCHER = "com.sec.android.app.launcher"

    val ALWAYS_ALLOWED: Set<String> = setOf(
        "com.samsung.android.dialer",
        "com.samsung.android.incallui",
        "com.android.server.telecom",
        "com.whatsapp",
        "com.whatsapp.w4b",
        "com.forcesleep",
        LAUNCHER,
        "com.android.systemui",
        // Camera (gallery stays blocked)
        "com.sec.android.app.camera",
        "com.google.android.GoogleCamera",
    )

    private val INSTALLERS = setOf("com.google.android.packageinstaller", "com.android.packageinstaller")

    /** Packages whose screens can switch off or remove Force Sleep. */
    val GUARDED_PACKAGES: Set<String> = setOf(SETTINGS, "com.samsung.accessibility") + INSTALLERS

    /** System PIN / fingerprint prompts. */
    private val PIN_PROMPTS = setOf("com.samsung.android.biometrics.app.setting")

    /** Android's own "confirm your PIN / pattern / password" screens; they live in Settings but can't change anything. */
    private const val SETTINGS_PIN_PROMPT = "$SETTINGS.password.Confirm"

    /** The one Settings page that holds only Force Sleep's usage access switch. */
    private const val USAGE_ACCESS_PAGE = "$SETTINGS.Settings\$AppUsageAccessSettingsActivity"

    /** The "Appear on top" list. */
    private const val OVERLAY_ACCESS_PAGE = "$SETTINGS.Settings\$OverlaySettingsActivity"

    /**
     * The installer's screens for a new version of Force Sleep. Android only accepts one signed with the same key, so they
     * can't remove the protection. Uninstall screens, and any screen we can't name, stay guarded.
     */
    private val UPDATE_SCREENS = setOf("InstallStart", "InstallStaging", "PackageInstallerActivity", "InstallInstalling",
        "InstallSuccess", "InstallFailed", "v2.ui.InstallLaunch").map { "com.android.packageinstaller.$it" }.toSet()

    /** The phone asking for its PIN or fingerprint, for example for a payment app's lock. */
    fun isPinPrompt(pkg: String, className: String?): Boolean =
        pkg in PIN_PROMPTS || (pkg == SETTINGS && className?.startsWith(SETTINGS_PIN_PROMPT) == true)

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
            return if (allowed || w.pkg in PaymentApps.APPS || isPinPrompt(w.pkg, w.className)) Verdict.ALLOW
            else Verdict.BLOCK_NIGHT
        }
        return Verdict.ALLOW
    }

    private fun isGuardScreen(w: Window, c: PolicyContext): Boolean {
        if (c.usageAccessMissing && w.pkg == SETTINGS && w.className == USAGE_ACCESS_PAGE) return false
        if (c.overlayAccessMissing && w.pkg == SETTINGS && w.className == OVERLAY_ACCESS_PAGE) return false
        if (w.pkg in INSTALLERS && w.className in UPDATE_SCREENS) return false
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
