package com.forcesleep.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneOffset

class PolicyTest {
    private val night = LocalDateTime.parse("2026-11-23T00:30")
    private val day = LocalDateTime.parse("2026-11-23T14:00")

    private fun ctx(
        now: LocalDateTime,
        autoTime: Boolean = true,
        autoTimeZone: Boolean = true,
        unlockFor: Duration? = null,
        protection: Protection = Protection.On,
        settingsPassFor: Duration? = null,
        adminActive: Boolean = true,
        setupDone: Boolean = true,
        forceNight: Boolean = false,
        callAlert: Boolean = false,
        lend: LendTarget? = null,
        usageAccessMissing: Boolean = false,
        overlayAccessMissing: Boolean = false,
    ): PolicyContext {
        val instant = now.toInstant(ZoneOffset.UTC)
        return PolicyContext(
            now = now,
            nowInstant = instant,
            autoTime = autoTime,
            autoTimeZone = autoTimeZone,
            unlockUntil = unlockFor?.let { instant + it },
            protection = protection,
            extraAllowed = setOf("com.example.keyboard"),
            settingsPassUntil = settingsPassFor?.let { instant + it },
            adminActive = adminActive,
            setupDone = setupDone,
            forceNight = forceNight,
            callAlert = callAlert,
            lend = lend,
            usageAccessMissing = usageAccessMissing,
            overlayAccessMissing = overlayAccessMissing,
        )
    }

    private fun w(pkg: String, cls: String? = null, vararg texts: String) = Window(pkg, cls, texts.toList())

    @Test fun `night blocks entertainment apps and settings`() {
        for (p in listOf("com.google.android.youtube", "com.instagram.android", "com.facebook.katana", "com.android.settings"))
            assertEquals(p, Verdict.BLOCK_NIGHT, Policy.decide(w(p), ctx(night)))
    }

    @Test fun `night allows calls whatsapp launcher and ime`() {
        for (p in listOf("com.whatsapp", "com.samsung.android.dialer", "com.samsung.android.incallui",
                "com.android.server.telecom", "com.sec.android.app.launcher", "com.example.keyboard"))
            assertEquals(p, Verdict.ALLOW, Policy.decide(w(p), ctx(night)))
    }

    @Test fun `active unlock allows youtube at night`() =
        assertEquals(Verdict.ALLOW, Policy.decide(w("com.google.android.youtube"), ctx(night, unlockFor = Duration.ofMinutes(5))))

    @Test fun `expired unlock blocks youtube at night`() =
        assertEquals(Verdict.BLOCK_NIGHT, Policy.decide(w("com.google.android.youtube"), ctx(night, unlockFor = Duration.ofSeconds(-1))))

    @Test fun `day allows youtube`() =
        assertEquals(Verdict.ALLOW, Policy.decide(w("com.google.android.youtube"), ctx(day)))

    @Test fun `force night blocks youtube in the day`() =
        assertEquals(Verdict.BLOCK_NIGHT, Policy.decide(w("com.google.android.youtube"), ctx(day, forceNight = true)))

    @Test fun `app info of force sleep is guarded in the day`() =
        assertEquals(Verdict.BLOCK_GUARD, Policy.decide(w("com.android.settings", null, "App info", "Force Sleep"), ctx(day)))

    @Test fun `app info of other apps is allowed in the day`() =
        assertEquals(Verdict.ALLOW, Policy.decide(w("com.android.settings", null, "App info", "Chrome"), ctx(day)))

    @Test fun `device admin screen is guarded`() =
        assertEquals(Verdict.BLOCK_GUARD, Policy.decide(w("com.android.settings", "com.android.settings.DeviceAdminAdd"), ctx(day)))

    @Test fun `device admin screen allowed while admin not yet active`() =
        assertEquals(Verdict.ALLOW, Policy.decide(w("com.android.settings", "com.android.settings.DeviceAdminAdd"), ctx(day, adminActive = false)))

    @Test fun `guard is off until setup is done`() =
        assertEquals(Verdict.ALLOW, Policy.decide(w("com.android.settings", null, "Force Sleep"), ctx(day, setupDone = false)))

    @Test fun `uninstall dialog is guarded even during an unlock`() =
        assertEquals(Verdict.BLOCK_GUARD, Policy.decide(
            w("com.google.android.packageinstaller", null, "Do you want to uninstall Force Sleep?"),
            ctx(day, unlockFor = Duration.ofMinutes(5))))

    @Test fun `guard matches app name case-insensitively in samsung accessibility`() =
        assertEquals(Verdict.BLOCK_GUARD, Policy.decide(w("com.samsung.accessibility", null, "FORCE SLEEP"), ctx(day)))

    @Test fun `manual time zone blocks youtube in the day`() =
        assertEquals(Verdict.BLOCK_CLOCK, Policy.decide(w("com.google.android.youtube"), ctx(day, autoTimeZone = false)))

    @Test fun `manual time blocks youtube in the day`() =
        assertEquals(Verdict.BLOCK_CLOCK, Policy.decide(w("com.google.android.youtube"), ctx(day, autoTime = false)))

    @Test fun `settings pass allows date settings while clock is manual`() =
        assertEquals(Verdict.ALLOW, Policy.decide(w("com.android.settings", null, "Date and time"),
            ctx(day, autoTimeZone = false, settingsPassFor = Duration.ofMinutes(1))))

    @Test fun `manual clock without pass blocks settings`() =
        assertEquals(Verdict.BLOCK_CLOCK, Policy.decide(w("com.android.settings", null, "Date and time"), ctx(day, autoTime = false)))

    @Test fun `manual clock still allows phone`() =
        assertEquals(Verdict.ALLOW, Policy.decide(w("com.samsung.android.dialer"), ctx(day, autoTime = false)))

    @Test fun `protection off allows youtube at night`() =
        assertEquals(Verdict.ALLOW, Policy.decide(w("com.google.android.youtube"), ctx(night, protection = Protection.Off)))

    @Test fun `pending disable still blocks at night`() {
        val c = ctx(night)
        val pending = Protection.DisablePending(c.nowInstant - Duration.ofHours(1))
        assertEquals(Verdict.BLOCK_NIGHT, Policy.decide(w("com.google.android.youtube"), c.copy(protection = pending)))
    }

    // ---- final-review fixes ----

    @Test fun `split screen with youtube beside whatsapp is blocked at night`() =
        assertEquals(Verdict.BLOCK_NIGHT, Policy.decideAll(listOf(w("com.whatsapp"), w("com.google.android.youtube")), ctx(night)))

    @Test fun `split screen of whatsapp and phone is allowed at night`() =
        assertEquals(Verdict.ALLOW, Policy.decideAll(listOf(w("com.whatsapp"), w("com.samsung.android.dialer")), ctx(night)))

    @Test fun `guard outranks night when any window is a guard screen`() =
        assertEquals(Verdict.BLOCK_GUARD, Policy.decideAll(
            listOf(w("com.google.android.youtube"), w("com.android.settings", null, "Force Sleep")), ctx(night)))

    @Test fun `no windows means allow`() = assertEquals(Verdict.ALLOW, Policy.decideAll(emptyList(), ctx(night)))

    @Test fun `ringing call lifts the night block`() =
        assertEquals(Verdict.ALLOW, Policy.decide(w("com.google.android.youtube"), ctx(night, callAlert = true)))

    @Test fun `ringing call does not lift the guard`() =
        assertEquals(Verdict.BLOCK_GUARD, Policy.decide(w("com.android.settings", null, "Force Sleep"), ctx(day, callAlert = true)))

    @Test fun `any system app showing force sleep is guarded`() =
        assertEquals(Verdict.BLOCK_GUARD, Policy.decide(
            Window("com.samsung.android.forest", null, listOf("App timers", "Force Sleep"), isSystemApp = true), ctx(day)))

    @Test fun `a user app showing force sleep text is not guarded`() =
        assertEquals(Verdict.ALLOW, Policy.decide(
            Window("com.android.chrome", null, listOf("Force Sleep"), isSystemApp = false), ctx(day)))

    @Test fun `home screen showing the force sleep icon is allowed`() =
        assertEquals(Verdict.ALLOW, Policy.decide(
            Window("com.sec.android.app.launcher", null, listOf("Chrome", "Force Sleep", "WhatsApp"), isSystemApp = true), ctx(day)))

    @Test fun `launcher long-press menu on force sleep is guarded`() {
        for (action in listOf("App info", "Uninstall", "Pause app"))
            assertEquals(action, Verdict.BLOCK_GUARD, Policy.decide(
                Window("com.sec.android.app.launcher", null, listOf("Force Sleep", action), isSystemApp = true), ctx(day)))
    }

    // ---- camera + payment apps at night ----

    @Test fun `night allows camera`() {
        for (p in listOf("com.sec.android.app.camera", "com.google.android.GoogleCamera"))
            assertEquals(p, Verdict.ALLOW, Policy.decide(w(p), ctx(night)))
    }

    @Test fun `night still blocks gallery`() =
        assertEquals(Verdict.BLOCK_NIGHT, Policy.decide(w("com.sec.android.gallery3d"), ctx(night)))

    @Test fun `night allows payment apps`() {
        for (p in listOf("com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp"))
            assertEquals(p, Verdict.ALLOW, Policy.decide(w(p), ctx(night)))
    }

    @Test fun `night still blocks shopping`() =
        assertEquals(Verdict.BLOCK_NIGHT, Policy.decide(w("in.amazon.mShop.android.shopping"), ctx(night)))

    // ---- the phone's own PIN / fingerprint prompt ----

    private val pinPrompt = "com.android.settings.password.ConfirmDeviceCredentialActivity"

    @Test fun `night allows the pin prompt over a payment app`() =
        assertEquals(Verdict.ALLOW, Policy.decideAll(
            listOf(w("com.android.settings", pinPrompt), w("net.one97.paytm")), ctx(night)))

    @Test fun `night still blocks an entertainment app behind the pin prompt`() =
        assertEquals(Verdict.BLOCK_NIGHT, Policy.decideAll(
            listOf(w("com.android.settings", pinPrompt), w("com.instagram.android")), ctx(night)))

    // ---- payment mode setup: the usage access switch ----

    private val usagePage = "com.android.settings.Settings\$AppUsageAccessSettingsActivity"

    @Test fun `usage access switch is reachable while it is off`() =
        assertEquals(Verdict.ALLOW, Policy.decide(
            w("com.android.settings", usagePage, "Usage data access", "Force Sleep"), ctx(day, usageAccessMissing = true)))

    @Test fun `usage access switch is guarded once it is on`() =
        assertEquals(Verdict.BLOCK_GUARD, Policy.decide(
            w("com.android.settings", usagePage, "Usage data access", "Force Sleep"), ctx(day)))

    @Test fun `other settings pages stay guarded while usage access is off`() {
        for (c in listOf(null, "com.android.settings.SubSettings", "com.android.settings.Settings\$AccessibilitySettingsActivity",
                "com.android.settings.applications.InstalledAppDetailsTop"))
            assertEquals("$c", Verdict.BLOCK_GUARD, Policy.decide(
                w("com.android.settings", c, "Force Sleep"), ctx(day, usageAccessMissing = true)))
    }

    @Test fun `usage access page does not lift the night block`() =
        assertEquals(Verdict.BLOCK_NIGHT, Policy.decide(
            w("com.android.settings", usagePage, "Force Sleep"), ctx(night, usageAccessMissing = true)))

    // ---- payment mode setup without a computer: the appear on top switch ----

    private val overlayPage = "com.android.settings.Settings\$OverlaySettingsActivity"

    @Test fun `appear on top switch is reachable while it is off`() =
        assertEquals(Verdict.ALLOW, Policy.decide(
            w("com.android.settings", overlayPage, "Appear on top", "Force Sleep"), ctx(day, overlayAccessMissing = true)))

    @Test fun `appear on top switch is guarded once it is on`() =
        assertEquals(Verdict.BLOCK_GUARD, Policy.decide(
            w("com.android.settings", overlayPage, "Appear on top", "Force Sleep"), ctx(day)))

    // ---- updating Force Sleep on the phone ----

    private val installer = "com.google.android.packageinstaller"

    @Test fun `force sleep can be updated from the phone in the daytime`() {
        for (c in listOf("PackageInstallerActivity", "InstallStaging", "InstallInstalling", "InstallSuccess", "InstallFailed", "v2.ui.InstallLaunch"))
            assertEquals(c, Verdict.ALLOW, Policy.decide(w(installer, "com.android.packageinstaller.$c", "Force Sleep"), ctx(day)))
    }

    @Test fun `uninstalling and unknown installer screens stay guarded`() {
        for (c in listOf("com.android.packageinstaller.UninstallerActivity", "com.android.packageinstaller.UninstallUninstalling",
                "com.android.packageinstaller.v2.ui.UninstallLaunch", "android.app.AlertDialog", null))
            assertEquals("$c", Verdict.BLOCK_GUARD, Policy.decide(w(installer, c, "Force Sleep"), ctx(day)))
    }

    @Test fun `updating is still blocked at night`() =
        assertEquals(Verdict.BLOCK_NIGHT, Policy.decide(
            w(installer, "com.android.packageinstaller.PackageInstallerActivity", "Force Sleep"), ctx(night)))

    // ---- lend mode ----

    @Test fun `lend blocks other apps in the daytime`() =
        assertEquals(Verdict.BLOCK_LEND, Policy.decide(w("com.instagram.android"), ctx(day, lend = LendTarget("com.android.chrome", null))))

    @Test fun `lend applies even with protection off`() =
        assertEquals(Verdict.BLOCK_LEND, Policy.decide(w("com.instagram.android"),
            ctx(day, protection = Protection.Off, lend = LendTarget("com.android.chrome", null))))

    @Test fun `lend never lifts the night block`() =
        assertEquals(Verdict.BLOCK_NIGHT, Policy.decide(w("com.android.chrome"), ctx(night, lend = LendTarget("com.android.chrome", null))))

    @Test fun `lend wins over night for other apps`() =
        assertEquals(Verdict.BLOCK_LEND, Policy.decideAll(listOf(w("com.instagram.android")),
            ctx(night, lend = LendTarget("com.whatsapp", "Mom"))))

    @Test fun `samsung pin prompt naming us is not a guard screen`() =
        assertEquals(Verdict.ALLOW, Policy.decide(
            Window("com.samsung.android.biometrics.app.setting", null, listOf("Force Sleep", "End lend mode"), isSystemApp = true), ctx(day)))
}
