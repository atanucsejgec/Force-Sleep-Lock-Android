package com.forcesleep.ui

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.Switch
import com.forcesleep.core.WakeAlarms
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

/** The morning alarms. Each only stops for good after a paragraph is read aloud. */
class WakeSettingsActivity : Screen() {

    override fun build() {
        backHeader("Wake-up alarms", "Stop the alarm, then read a short paragraph aloud within ${WakeRules.READ_TIME.toMinutes()} minutes. " +
            "If you don't finish, it rings again.")
        if (store.wakeSession != null) {
            card("The alarm is active", "⏰").apply {
                addView(Ui.text(this@WakeSettingsActivity, "Read the paragraph to finish it. You can change your alarms after that."))
                addView(Ui.primaryButton(this@WakeSettingsActivity, "Go to the alarm") { open(WakeActivity.intent(this@WakeSettingsActivity)) })
            }
            return
        }
        val alarms = store.wakeAlarms.list
        if (alarms.isEmpty()) card("No alarms yet", "⏰").addView(Ui.text(this, "Add one for each time you want to be woken."))
        alarms.forEach(::alarmCard)
        add(Ui.primaryButton(this, "Add alarm") { addAlarm() })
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
        val time = c.time.format(TIME)
        val card = Ui.card(this)
        card.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(Ui.text(this@WakeSettingsActivity, time, 34f, if (c.enabled) Ui.TEXT else Ui.MUTED, bold = true).apply {
                contentDescription = "Alarm time $time. Tap to change."
                setOnClickListener { changeTime(c) }
            }, LinearLayout.LayoutParams(0, WRAP, 1f))
            addView(Switch(this@WakeSettingsActivity).apply {
                isChecked = c.enabled
                contentDescription = "$time alarm"
                minimumHeight = Ui.dp(this@WakeSettingsActivity, 48)
                minimumWidth = Ui.dp(this@WakeSettingsActivity, 48)
                val color = if (c.enabled) Ui.ACCENT else Ui.MUTED
                thumbTintList = ColorStateList.valueOf(color)
                trackTintList = ColorStateList.valueOf(color)
                setOnCheckedChangeListener { _, on ->
                    change(c) { it.copy(enabled = on) }
                    if (on) askMissing()
                }
            })
        })
        card.addView(Ui.text(this, nextText(c), 14f, if (c.enabled) Ui.GOOD else Ui.MUTED))
        card.addView(LinearLayout(this).apply {
            setPadding(0, Ui.dp(this@WakeSettingsActivity, 12), 0, 0)
            DayOfWeek.entries.forEach { addView(day(c, it), LinearLayout.LayoutParams(0, Ui.dp(this@WakeSettingsActivity, 48), 1f)
                .apply { marginStart = Ui.dp(this@WakeSettingsActivity, 2); marginEnd = marginStart }) }
        })
        card.addView(LinearLayout(this).apply {
            fun half(v: View, start: Int) = addView(v, LinearLayout.LayoutParams(0, WRAP, 1f).apply {
                topMargin = Ui.dp(this@WakeSettingsActivity, 12)
                marginStart = Ui.dp(this@WakeSettingsActivity, start)
            })
            half(Ui.secondaryButton(this@WakeSettingsActivity, "Change time") { changeTime(c) }, 0)
            half(Ui.dangerButton(this@WakeSettingsActivity, "Delete") { delete(c) }, 10)
        })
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
            setOnClickListener { change(c) { it.copy(days = if (on) it.days - d else it.days + d) } }
        }
    }

    private fun nextText(c: WakeConfig): String {
        if (!c.enabled) return "Off"
        val now = LocalDateTime.now()
        val next = c.nextRing(now) ?: return "Off"
        val left = Duration.between(now, next).plusSeconds(59)
        val day = when (next.toLocalDate()) {
            now.toLocalDate() -> "today"
            now.toLocalDate().plusDays(1) -> "tomorrow"
            else -> next.format(DateTimeFormatter.ofPattern("EEEE", Locale.ENGLISH))
        }
        val wait = if (left.toDays() > 0) "${left.toDays()} d ${left.toHours() % 24} h" else "${left.toHours()} h ${left.toMinutes() % 60} min"
        return "Rings $day, in $wait" + if (c.days.isEmpty()) ". Once, unless you pick days." else ""
    }

    private fun pickTime(start: LocalTime, done: (LocalTime) -> Unit) =
        TimePickerDialog(this, { _, h, m -> done(LocalTime.of(h, m)) }, start.hour, start.minute, false).show()

    private fun addAlarm() = pickTime(LocalTime.of(6, 0)) {
        save(store.wakeAlarms.added(it))
        askMissing()
    }

    private fun changeTime(c: WakeConfig) = pickTime(c.time) { t -> change(c) { it.copy(time = t) } }

    private fun delete(c: WakeConfig) {
        AlertDialog.Builder(this).setMessage("Delete the ${c.time.format(TIME)} alarm?")
            .setNegativeButton("Keep", null)
            .setPositiveButton("Delete") { _, _ -> save(store.wakeAlarms.removed(c.id)) }
            .show()
    }

    private fun askMissing() {
        val missing = buildList {
            if (!hasMic()) add(Manifest.permission.RECORD_AUDIO)
            if (!hasNotifications()) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) requestPermissions(missing.toTypedArray(), 1)
    }

    /** Changes the alarm as it is saved now: it may have rung since this screen was drawn. */
    private fun change(c: WakeConfig, how: (WakeConfig) -> WakeConfig) = save(store.wakeAlarms.changed(c.id, how))

    private fun save(alarms: WakeAlarms) {
        store.wakeAlarms = alarms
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
