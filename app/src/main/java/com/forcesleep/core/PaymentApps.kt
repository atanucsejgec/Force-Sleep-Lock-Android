package com.forcesleep.core

/**
 * What may be in front while payment mode has the blocker switched off. Anything else ends it.
 * The list is fixed in code (popular Indian UPI + bank apps); the phone shows only installed ones.
 */
object PaymentApps {
    /** Package → display name. Shopping/super-apps (Amazon, MyJio) are left out on purpose. */
    val APPS: Map<String, String> = linkedMapOf(
        // UPI apps, by market share
        "com.phonepe.app" to "PhonePe",
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "net.one97.paytm" to "Paytm",
        "com.naviapp" to "Navi",
        "money.super.payments" to "super.money",
        "in.org.npci.upiapp" to "BHIM",
        "com.dreamplug.androidapp" to "CRED",
        "com.mobikwik_new" to "MobiKwik",
        "com.freecharge.android" to "Freecharge",
        "in.jfs.jiofinance" to "Jio Finance",
        // Bank apps
        "com.sbi.lotusintouch" to "YONO SBI",
        "com.sbi.upi" to "BHIM SBI Pay",
        "com.csam.icici.bank.imobile" to "ICICI iMobile",
        "com.snapwork.hdfc" to "HDFC Bank",
        "com.axis.mobile" to "Axis Mobile",
        "com.msf.kbank.mobile" to "Kotak",
        "com.canarabank.mobility" to "Canara ai1",
        "com.canarabhim.upiapp.mobility" to "Canara BHIM",
        "com.bankofbaroda.mconnect" to "bob World",
    )

    /** Needed around a payment: calls, home screen, OTP SMS, Android's own pop-ups. */
    val SUPPORT: Set<String> = Policy.ALWAYS_ALLOWED + setOf(
        "android",
        "com.android.intentresolver",
        "com.google.android.permissioncontroller",
        "com.samsung.android.messaging",
        "com.google.android.apps.messaging",
    )

    /** [className]: the screen that opened. Payment apps ask for the phone's PIN through a screen of Settings. */
    fun allows(pkg: String, className: String? = null): Boolean =
        pkg in SUPPORT || pkg in APPS || Policy.isPinPrompt(pkg, className)

    /**
     * The payment app whose home screen icon was tapped. [labels]: package → name under the icon; [texts]: what the tapped
     * icon says, which can end in ", 2 notifications". [SHORTCUT] for a payment shortcut that doesn't name its app.
     */
    fun tapped(labels: Map<String, String>, texts: List<String>): String? =
        labels.entries.firstOrNull { (_, name) -> texts.any { it == name || it.startsWith("$name,") } }?.key
            ?: SHORTCUT.takeIf { texts.any { it.lowercase() in SHORTCUT_NAMES } }

    const val SHORTCUT = "shortcut"
    private val SHORTCUT_NAMES = setOf("scan & pay", "scan and pay")
}
