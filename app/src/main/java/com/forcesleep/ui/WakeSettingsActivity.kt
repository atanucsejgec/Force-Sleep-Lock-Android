package com.forcesleep.ui

import android.Manifest
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import com.forcesleep.core.WakeConfig
import com.forcesleep.core.WakeRules
import com.forcesleep.service.WakeScheduler
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** The morning alarm that only stops for good after a paragraph is read aloud. */
class WakeSettingsActivity : Screen() {

    override fun build() {
        backHeader("Wake-up alarm", "Stop it, then read a short paragraph aloud within ${WakeRules.READ_TIME.toMinutes()} minutes. " +
            "If you don't finish, it rings again.")
        if (store.wakeSession != null) {
            card("The alarm is active", "⏰").apply {
                addView(Ui.text(this@WakeSettingsActivity, "Read the paragraph to finish it. You can change the alarm after that."))
                addView(Ui.primaryButton(this@WakeSettingsActivity, "Go to the alarm") { open(WakeActivity.intent(this@WakeSettingsActivity)) })
            }
            return
        }
        alarmCard(store.wakeConfig)
        setupCard()
        val reading = store.reading
        navCard("Paragraph", "📖", "Next: “${reading.next.take(60).substringBeforeLast(' ')}…”\nTap to choose another or write your own.",
            if (reading.own.isEmpty()) null else Ui.chip(this, "${reading.own.size} of yours", Ui.GOOD)) {
            open(Intent(this, ParagraphsActivity::class.java))
        }
        card("Practice", "🎤").apply {
            addView(Ui.text(this@WakeSettingsActivity, "Read the next paragraph now, without the alarm, to check that your voice is understood. " +
                "Wrong words are fine: about 70% is enough, but you must reach the last sentence."))
            addView(Ui.secondaryButton(this@WakeSettingsActivity, "Practice reading") {
                if (hasMic()) open(WakeActivity.practice(this@WakeSettingsActivity))
                else requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            })
        }
        card("Good to know", "ℹ️").apply {
            addView(Ui.text(this@WakeSettingsActivity, "Google's speech-to-text listens to your reading, and may send the sound to Google. " +
                "If it doesn't work, you can type the paragraph instead.\n\n" +
                "The alarm gives up after ${WakeRules.GIVE_UP.toMinutes()} minutes. It can't ring if the phone is off, " +
                "or if it restarted at night and wasn't unlocked."))
        }
    }

    private fun alarmCard(c: WakeConfig) {
        val card = Ui.card(this)
        card.addView(Ui.text(this, c.time.format(TIME), 48f, if (c.enabled) Ui.TEXT else Ui.MUTED, bold = true).apply {
            gravity = Gravity.CENTER
            contentDescription = "Alarm time ${c.time.format(TIME)}. Tap to change."
            setOnClickListener { pickTime(c) }
        }, LinearLayout.LayoutParams(MATCH, WRAP))
        card.addView(Ui.text(this, nextText(c), 14f, if (c.enabled) Ui.GOOD else Ui.MUTED).apply { gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(MATCH, WRAP))
        card.addView(LinearLayout(this).apply {
            setPadding(0, Ui.dp(this@WakeSettingsActivity, 14), 0, 0)
            DayOfWeek.entries.forEach { addView(day(c, it), LinearLayout.LayoutParams(0, Ui.dp(this@WakeSettingsActivity, 48), 1f)
                .apply { marginStart = Ui.dp(this@WakeSettingsActivity, 2); marginEnd = marginStart }) }
        })
        card.addView(Ui.secondaryButton(this, "Change time") { pickTime(c) })
        card.addView(if (c.enabled) Ui.secondaryButton(this, "Turn alarm off") { save(c.copy(enabled = false)) }
            else Ui.primaryButton(this, "Turn alarm on · ${c.time.format(TIME)}") { turnOn(c) })
        add(card)
    }

    private fun day(c: WakeConfig, d: DayOfWeek): View {
        val on = d in c.days
        val name = d.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
        return Ui.text(this, name.take(if (d == DayOfWeek.TUESDAY || d == DayOfWeek.THURSDAY || d.value > 5) 2 else 1), 15f,
            if (on) Ui.ACCENT_TEXT else Ui.MUTED, bold = true).apply {
            gravity = Gravity.CENTER
            background = Ui.rounded(this@WakeSettingsActivity, if (on) Ui.ACCENT else Ui.BG, 14, if (on) null else Ui.CARD_BORDER)
            contentDescription = "$name, ${if (on) "on" else "off"}"
            setOnClickListener { save(c.copy(days = if (on) c.days - d else c.days + d)) }
        }
    }

    private fun nextText(c: WakeConfig): String {
        if (!c.enabled) return if (c.days.isEmpty()) "Off. No days chosen: it will ring once." else "Off"
        val now = LocalDateTime.now()
        val next = c.nextRing(now) ?: return "Off"
        val left = Duration.between(now, next).plusSeconds(59)
        val day = when (next.toLocalDate()) {
            now.toLocalDate() -> "today"
            now.toLocalDate().plusDays(1) -> "tomorrow"
            else -> next.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH))
        }
        val wait = if (left.toDays() > 0) "${left.toDays()} d ${left.toHours() % 24} h" else "${left.toHours()} h ${left.toMinutes() % 60} min"
        return "Rings $day, in $wait" + if (c.days.isEmpty()) " (once)" else ""
    }

    private fun pickTime(c: WakeConfig) =
        TimePickerDialog(this, { _, h, m -> save(c.copy(time = LocalTime.of(h, m))) }, c.time.hour, c.time.minute, false).show()

    private fun turnOn(c: WakeConfig) {
        save(c.copy(enabled = true))
        val missing = buildList {
            if (!hasMic()) add(Manifest.permission.RECORD_AUDIO)
            if (!hasNotifications()) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }

    private fun save(c: WakeConfig) {
        store.wakeConfig = c
        WakeScheduler.sync(this)
        render()
    }

    // ---------- setup ----------

    private fun granted(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    private fun hasMic() = granted(Manifest.permission.RECORD_AUDIO)
    private fun hasNotifications() = Build.VERSION.SDK_INT < 33 || granted(Manifest.permission.POST_NOTIFICATIONS)

    private fun setupCard() {
        val app = Uri.parse("package:$packageName")
        val rows = buildList<Triple<String, String, () -> Unit>> {
            if (!hasMic()) add(Triple("Allow microphone", "To hear you read. Without it you have to type.") {
                ask(Manifest.permission.RECORD_AUDIO)
            })
            if (!hasNotifications()) add(Triple("Allow notifications", "So the alarm can show itself") {
                ask(Manifest.permission.POST_NOTIFICATIONS)
            })
            if (Build.VERSION.SDK_INT >= 34 && !getSystemService(NotificationManager::class.java).canUseFullScreenIntent())
                add(Triple("Allow full-screen alarms", "So it opens over the lock screen") {
                    open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, app))
                })
            if (Build.VERSION.SDK_INT >= 31 && !WakeScheduler.canBeExact(this@WakeSettingsActivity))
                add(Triple("Allow exact alarms", "So it rings on time") {
                    open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, app))
                })
        }
        if (rows.isEmpty()) return
        val c = card("Needed for the alarm", "🛠")
        rows.forEach { (label, hint, action) ->
            c.addView(Ui.row(this, label, Ui.chip(this, "To do", Ui.WARN), "Open", action))
            c.addView(Ui.text(this, hint, 13f).apply { setPadding(0, 0, 0, Ui.dp(this@WakeSettingsActivity, 6)) })
        }
    }

    /** After two refusals Android no longer asks, so go to the app's settings page instead. */
    private fun ask(permission: String) {
        asked = permission
        requestPermissions(arrayOf(permission), 2)
    }

    private var asked: String? = null

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        val p = asked
        asked = null
        if (code == 2 && p != null && results.isNotEmpty() && !granted(p) && !shouldShowRequestPermissionRationale(p))
            open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        render()
    }

    private companion object {
        val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    }
}
