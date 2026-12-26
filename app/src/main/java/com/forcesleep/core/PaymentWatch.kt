package com.forcesleep.core

import java.time.Instant

/** The rules of payment mode: when the blocker pauses by itself, when the pause ends, and what is covered after it. */
object PaymentWatch {
    /** A screen that came to the front, as usage stats report it. */
    data class Screen(val pkg: String, val className: String?)

    /** Settings pages for switching accessibility back on (Samsung has its own app for some of them). */
    private val ACCESSIBILITY_SETTINGS = setOf(Policy.SETTINGS, "com.samsung.accessibility")

    /**
     * The windows to judge. Some payment apps hide theirs from accessibility services, so [ws] is empty; then the [last]
     * screen that opened tells which one it is.
     */
    fun onScreen(ws: List<Window>, last: Screen?): List<Window> =
        ws.ifEmpty { listOfNotNull(last?.takeIf { it.pkg in PaymentApps.APPS }?.let { Window(it.pkg, it.className, emptyList()) }) }

    /** Nothing blocked is on screen next to the payment app (split screen, pop-up); it must not get a pause too. */
    fun mayPause(ws: List<Window>): Boolean = ws.all { PaymentApps.allows(it.pkg, it.className) }

    /**
     * The payment app that should pause the blocker now, or null. [pausedFor] already had its pause since it was
     * opened.
     */
    fun autoPauseFor(ws: List<Window>, pausedFor: String?): String? {
        if (!mayPause(ws)) return null
        return ws.firstOrNull { it.pkg in PaymentApps.APPS }?.pkg?.takeIf { it != pausedFor }
    }

    /** [pausedFor] while it is still on screen; null once it was left, so opening it again pauses again. */
    fun stillOpen(ws: List<Window>, pausedFor: String?): String? = pausedFor?.takeIf { p -> ws.any { it.pkg == p } }

    /** The time is up, or something other than a payment app was [opened]. */
    fun isOver(now: Instant, until: Instant, opened: List<Screen>): Boolean =
        !until.isAfter(now) || opened.any { !PaymentApps.allows(it.pkg, it.className) }

    /**
     * Without the computer command only the owner can switch the blocker back on. Until then this says if the screen in
     * [front] is covered: everything but a payment still running, calls, WhatsApp, Camera and our own screens.
     * [settingsPass]: the owner just tapped "Turn on", so accessibility settings may open.
     */
    fun covers(front: Screen?, settingsPass: Boolean, phoneApps: Set<String> = emptySet()): Boolean {
        if (front == null) return true
        if (front.pkg in PaymentApps.APPS || Policy.isPinPrompt(front.pkg, front.className)) return false
        if (front.pkg in Policy.ALWAYS_ALLOWED && front.pkg != Policy.LAUNCHER || front.pkg in phoneApps) return false
        val turningOn = settingsPass && front.pkg in ACCESSIBILITY_SETTINGS &&
            front.className?.contains("DeviceAdmin") != true
        return !turningOn
    }

    /**
     * Some apps, Samsung's Settings for one, hide other apps' windows, so the cover would not be seen there. A covered
     * app is therefore left for the [home] screen, where the cover shows.
     */
    fun leavesFor(front: Screen?, home: String?): Boolean = front != null && front.pkg != home
}
