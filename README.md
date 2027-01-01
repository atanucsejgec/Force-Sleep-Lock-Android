<p align="center"><img src="docs/img/hero.svg" alt="Force Sleep on an Android phone: at 23:45 opening YouTube fires an accessibility window event; GuardService runs Policy.decideAll, it is block time (23:30 to 04:00) and YouTube is not allowed, so BlockOverlay covers the screen with Sleep time. A third unanswered call to a trusted contact sets unlockUntil 30 minutes ahead and the overlay goes. Opening the device admin page that names Force Sleep is blocked with Force Sleep is protected." width="100%"></p>

<div align="center">

[![Latest release](https://img.shields.io/github/v/release/atanucsejgec/Force-Sleep-Lock-Android?style=for-the-badge&label=Force%20Sleep&color=818CF8)](https://github.com/atanucsejgec/Force-Sleep-Lock-Android/releases/latest)
![Android](https://img.shields.io/badge/Android-8%2B-3DDC84?style=for-the-badge&logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Internet permission: none](https://img.shields.io/badge/Internet%20permission-none-00C87A?style=for-the-badge)
[![License](https://img.shields.io/badge/License-MIT-00C87A?style=for-the-badge)](LICENSE)

**A bedtime the phone keeps: a night lock for Android that is hard to switch off on impulse, and a morning alarm that rings until you read a paragraph aloud**

<a href="https://drive.google.com/file/d/1KfV_aCK6hCJ2oCy1uUM649PzSYSMs_Ix/view"><img src="docs/img/download.svg" alt="Download the Android APK" width="222"></a>

[⬇️ Download APK](https://drive.google.com/file/d/1KfV_aCK6hCJ2oCy1uUM649PzSYSMs_Ix/view) • [📥 GitHub Release](https://github.com/atanucsejgec/Force-Sleep-Lock-Android/releases/latest/download/Force-Sleep-Lock-Android.apk) • [📦 All releases](https://github.com/atanucsejgec/Force-Sleep-Lock-Android/releases) • [🐛 Report Bug](https://github.com/atanucsejgec/Force-Sleep-Lock-Android/issues/new) • [💡 Request Feature](https://github.com/atanucsejgec/Force-Sleep-Lock-Android/issues/new)

</div>

---

Every night from **11:30 PM to 4:00 AM** only Phone, WhatsApp, Camera and payment apps work. YouTube, Instagram, Chrome
and everything else are covered by a *Sleep time* screen.

Digital Wellbeing didn't help because it is too easy to switch off. Force Sleep is built so the block is **hard to break
for entertainment**, while a real need (a call, a payment, an emergency) still gets through, at a cost.

---

## 📱 Screenshots

<div align="center">
  <table style="width:100%">
    <tr>
      <td width="33%" align="center"><img src="docs/img/sleep-time.png" width="250" alt="The Sleep time screen over a blocked app"/></td>
      <td width="33%" align="center"><img src="docs/img/setup.png" width="250" alt="The main screen with the setup list"/></td>
      <td width="33%" align="center"><img src="docs/img/modes.png" width="250" alt="Payment mode, call unlock, lend mode, unlock history and turn off"/></td>
    </tr>
    <tr>
      <td align="center"><b>Sleep time</b></td>
      <td align="center"><b>Setup</b></td>
      <td align="center"><b>Modes and turn off</b></td>
    </tr>
    <tr>
      <td width="33%" align="center"><img src="docs/img/alarm-ringing.png" width="250" alt="The ringing wake-up alarm with a Stop and read button"/></td>
      <td width="33%" align="center"><img src="docs/img/alarm-reading.png" width="250" alt="The paragraph to read aloud, with the words already read in green and the time left"/></td>
      <td width="33%" align="center"><img src="docs/img/alarm-settings.png" width="250" alt="The alarm list: two alarms, each with its time, weekdays, on/off switch, Change time and Delete, and an Add alarm button"/></td>
    </tr>
    <tr>
      <td align="center"><b>Wake-up alarm</b></td>
      <td align="center"><b>Read to stop it</b></td>
      <td align="center"><b>Your alarms</b></td>
    </tr>
    <tr>
      <td width="33%" align="center"><img src="docs/img/alarm-paragraphs.png" width="250" alt="The paragraph screen: the next paragraph, two own paragraphs and the ready-made ones"/></td>
      <td width="33%" align="center"><img src="docs/img/alarm-write.png" width="250" alt="Writing an own paragraph, with the number of words below it and a Save paragraph button"/></td>
      <td width="33%"></td>
    </tr>
    <tr>
      <td align="center"><b>Choose the paragraph</b></td>
      <td align="center"><b>Write your own</b></td>
      <td></td>
    </tr>
  </table>
</div>

---

## ✨ Features

### 🌙 The night block

<p align="center"><img src="docs/img/night.svg" alt="One night with Force Sleep, 23:30 to 04:00. All night Phone, WhatsApp, Camera and payment apps work; everything else is covered by the Sleep time screen. The only ways through: a 3-minute payment mode that starts when a payment app opens, a 30-minute call unlock after 1 answered or 3 unanswered calls to a trusted number, and an emergency unlock (2 a week) that gives 10 minutes after a 10-minute countdown." width="100%"></p>

| Way through | Rule | You get |
|---|---|---|
| **Always allowed** | Phone, WhatsApp, Camera (Samsung and Google Camera), the built-in payment apps, and anything while a call is ringing | all night |
| **Call unlock** | 1 answered call, or 3 unanswered calls that each rang 15 s or more, to a trusted number. Normal phone calls only, not WhatsApp. New contacts start working 24 hours after you add them | 30 min |
| **Emergency unlock** | 2 per week (resets Monday 00:00). Watch a 10-minute countdown; leave the screen or let it turn off and it starts again | 10 min |
| **Payment mode** | Day or night. Starts by itself when you open a payment app; opening any other app ends it at once | 3 min |

The schedule is fixed in code (`core/Schedule.kt`); there is no setting to change it.

When a blocked app opens, a full-screen overlay covers it and takes audio focus, so a video under it pauses. It shows
**Unlocks at 4:00 AM**, buttons for *Open Phone*, *Camera*, *Pay* and *Go home*, the call-unlock progress
(*Unanswered calls ●●○ 2 / 3*) and *Emergency unlock · N left this week*.

### ⏰ Wake-up alarm

<p align="center"><img src="docs/img/wake.svg" alt="The wake-up alarm. The alarm rings at full volume. The owner taps Stop and read, the sound stops and a paragraph appears. They read it aloud within 2 minutes while the words turn green. With about 70 percent of the words and the last sentence reached, the alarm is off. If the time is up first, the alarm rings again with the same paragraph." width="100%"></p>

Tapping *Stop* is not enough: you have **2 minutes to read a short paragraph aloud**, or the alarm rings again.

- **As many alarms as you want.** Each has its own time, weekdays and on/off switch. With no days chosen it rings once and then
  turns itself off. If a second alarm comes due before you finish the first, one reading ends both.
- **Made for imperfect English.** About 70% of the words are enough. Wrong, skipped and repeated words are fine, but you must
  reach the last sentence. Words turn green as the phone's speech-to-text hears them.
- **Your own words.** Write, edit and delete your own English paragraphs (30 to 90 words). While you have some, the alarm
  uses only those, one after the other.
- **30 built-in paragraphs** of about 60 easy words, a different one each time. You can also choose the one for the next alarm.
- **Hard to get rid of.** It rings at full alarm volume over the lock screen. Leaving the screen, turning the volume down or
  restarting the phone doesn't end it. A phone call only pauses it.
- **Never a trap.** If speech-to-text doesn't work, you can type the paragraph instead (5 minutes, no pasting). The alarm gives
  up after 60 minutes.
- **Practice reading** tries the next paragraph with your voice, without the alarm.

### 🔒 Can't be switched off on impulse

- **Turning it off takes 24 hours.** *Disable protection (24 h)* starts the wait; the night block keeps working
  until it ends, and *Cancel — keep protection on* stops it.
- **Settings are guarded.** Any Settings, accessibility or installer screen that mentions *Force Sleep*, the device admin
  page, and the launcher's *App info*, *Uninstall* and *Pause app* are covered by *Force Sleep is protected*.
- **Device admin** stops it from being uninstalled.
- **Watchdog:** every 15 minutes, and after a reboot, `ServiceWatch` turns the accessibility service back on if it was
  switched off.
- **Clock tricks don't work:** with automatic date & time or automatic time zone off, everything except the allowed apps is
  blocked, any time of day.

### 🤝 Lend mode

<p align="center"><img src="docs/img/lend.svg" alt="Lend mode: the owner opens a WhatsApp chat and taps Lock here in the notification, so the phone is locked to that chat. When the guest goes back to the chat list the screen says This phone is lent, only WhatsApp Mom can be used. The owner taps Owner: end lend mode and confirms with the phone's PIN or fingerprint, and lend mode ends." width="100%"></p>

Lending your phone? Keep them in **one app, or one WhatsApp chat**.

1. Open **Lend mode** and tap **Start lend mode**.
2. Open the app or the WhatsApp chat you want to lend.
3. Tap the notification **🔒 Lock here**. The phone is now locked to that screen.
4. Anything else shows *This phone is lent* with **Back to …**. The notification shade closes if the guest pulls it down.
5. To end it, tap **Owner: end lend mode** and use your phone's PIN or fingerprint.

Lend mode needs a screen lock, works with protection on or off, and ends on reboot.

### 💳 Payment mode

UPI and bank apps refuse to open while an accessibility service is on, so opening one switches the service off for 3 minutes,
day or night. For a longer payment, tap **Start payment mode · 5 min** first. A watcher checks the foreground app every 0.7 s:
opening anything other than a payment app, Phone, WhatsApp, Messages, Camera or the home screen ends the pause at once. The
phone's own PIN or fingerprint prompt, which many payment apps show, doesn't end it.

After a payment you turn Force Sleep back on yourself (Android doesn't let an app switch its own accessibility service on):
once the pause is over, *Turn Force Sleep back on* covers the screen until you do. Payment apps, Phone, WhatsApp and Camera
still work. With a one-time command from a computer it comes back on by itself, see [Download & Install](#-download--install).

The list of payment apps is built in and can't be changed (19 apps, shown only if installed), for example PhonePe,
Google Pay, Paytm, BHIM, CRED, YONO SBI, ICICI iMobile, HDFC Bank, Axis Mobile, Kotak and bob World.

### 🪶 Force Sleep Lite

[`Force-Sleep-Lite/`](Force-Sleep-Lite) is a smaller version for low-end phones: 11:00 PM to 4:00 AM, with Phone, WhatsApp,
Camera and Alarm. A PIN, kept by someone else, unlocks it for 15 minutes or turns it off; 5 wrong tries lock the PIN for 5 minutes.
It has no payment mode, call unlock or lend mode. There is no ready-made APK: [build it](#force-sleep-lite) with your own PIN.

---

## 📲 Download & Install

👉 **[Download the APK](https://drive.google.com/file/d/1KfV_aCK6hCJ2oCy1uUM649PzSYSMs_Ix/view)** (Google Drive), or [from GitHub](https://github.com/atanucsejgec/Force-Sleep-Lock-Android/releases/latest/download/Force-Sleep-Lock-Android.apk)

1. Download and open the file.
2. If Android says it can't install **unknown apps**, tap **Settings**, turn on **Allow from this source**, and go back.
3. Tap **Install**, then open **Force Sleep** and follow **Finish setup**:

   1. Allow restricted settings (App info → ⋮ → Allow restricted settings)
   2. Turn on in Accessibility (Installed apps → Force Sleep → On)
   3. Activate device admin (stops it being uninstalled)
   4. Allow running in background (so Samsung doesn't stop it)
   5. Allow notifications, phone & call logs (for call unlock and warnings)
   6. Samsung: never sleeping apps (Battery → Background usage limits)

The main screen then shows **● Protected**. For the wake-up alarm, open **Wake-up alarm** and allow the microphone and
notifications.

> ⚠️ **Before you turn it on:** switching it off takes 24 hours, by design.

**For payment mode:** open **Payment mode** in the app and turn on **Usage access** and **Appear on top**. No computer needed.

**Optional, so Force Sleep comes back on by itself after a payment:** run this once from a computer with USB debugging on. The
**Payment mode** screen has a button to copy it.

```bash
adb shell "pm grant com.forcesleep android.permission.WRITE_SECURE_SETTINGS; appops set com.forcesleep GET_USAGE_STATS allow"
```

It stays set until the app is uninstalled; after a reinstall, run it again.

---

## 🛠️ Build from Source

Needs JDK 17 or newer (the one in Android Studio works) and the Android SDK with API 37. minSdk 26, targetSdk 37.

```bash
git clone https://github.com/atanucsejgec/Force-Sleep-Lock-Android.git
cd Force-Sleep-Lock-Android
./gradlew :app:testDebugUnitTest   # 211 unit tests
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

**Release build:** `./gradlew :app:assembleRelease` reads the signing key from `~/.force-sleep-keystore.properties`
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`), outside the repo.

**Debug builds** can fake the time of day:

```bash
adb shell am broadcast -n com.forcesleep/.service.DebugReceiver -a com.forcesleep.DEBUG --ez night true
# also: --ez day true · --ez short true (30 s timers) · --ez reset_unlocks true · --ez remove_admin true · --ez wake true (alarm in 3 s)
```

### Force Sleep Lite

```bash
cd Force-Sleep-Lite
./gradlew :app:assembleDebug -PforceSleepLitePin=<your PIN, 6 or more digits>
```

---

## 🏗️ Tech Stack

| Technology | Purpose |
|---|---|
| Kotlin, plain Android Views | The whole app; no AndroidX, no other libraries |
| AccessibilityService + accessibility overlay | Sees which app is open and covers it |
| Device admin | Stops uninstalling |
| BiometricPrompt | Ends lend mode |
| Call log + TelephonyCallback | Call unlock |
| SpeechRecognizer | Hears the paragraph being read |
| UsageStats + foreground service | Watches payment mode |
| AlarmManager | Wake-up alarm; watchdog every 15 minutes |
| JUnit 4 | Unit tests for the rules |

---

## 🗺️ App Architecture

```mermaid
flowchart TD
    A([📱 An app opens]) --> B[GuardService<br/>AccessibilityService]
    B --> C{Policy.decideAll}
    C -->|ALLOW| D([App works])
    C -->|BLOCK_*| E[BlockOverlay<br/>full-screen cover]
    F[CallWatcher] -->|call unlock 30 min| C
    G[Emergency unlock 10 min] --> C
    H[Lend mode] -->|BLOCK_LEND| C
    I[PaymentWatchService] -->|ends payment mode| B
    J[ServiceWatch<br/>every 15 min] -->|turns it back on| B
    K([⏰ Alarm time]) --> L[WakeService<br/>sound and 2-minute clock]
    L --> M[WakeActivity]
    N[SpeechReader] -->|heard words| O{ReadMatch}
    M --> N
    O -->|read well| P([Alarm off])
    O -->|time is up| L

    style B fill:#818CF8,color:#000
    style E fill:#F87171,color:#000
    style D fill:#4ADE80,color:#000
    style L fill:#FBBF24,color:#000
    style P fill:#4ADE80,color:#000
```

| Part | Job |
|---|---|
| `service/GuardService` | The AccessibilityService. On every window change (and every 15 s) it judges every app on screen, split screen included |
| `core/Policy` | `decideAll()` returns the strongest verdict: `ALLOW < BLOCK_NIGHT < BLOCK_CLOCK < BLOCK_GUARD < BLOCK_LEND` |
| `service/BlockOverlay` | The full-screen accessibility overlay: Sleep time, Automatic time is off, Force Sleep is protected, This phone is lent |
| `service/CallWatcher` | Counts answered and unanswered calls to trusted numbers from the call log |
| `service/PaymentWatchService`, `TurnOnCover` | Ends payment mode when a non-payment app opens or the time is up, and covers the screen if you have to turn the service back on |
| `service/ServiceWatch` | The watchdog alarm: every 15 min and at boot |
| `service/WakeService`, `WakeScheduler`, `WakeSound` | The wake-up alarms: set the soonest one, ring it, keep its time |
| `service/SpeechReader` | Live speech-to-text, started again after every pause |
| `core/ReadMatch` | The forgiving word comparison |
| `core/ReadingList`, `Paragraphs` | Which text is next: the owner's own, or one of the 30 built-in ones |
| `admin/AdminReceiver` | Device admin, only to block uninstalling |
| `core/Schedule`, `UnlockQuota`, `CallUnlock`, `PaymentMode`, `PaymentWatch`, `Protection`, `Lend`, `WakeAlarm` | The rules, with JVM unit tests |

---

## 📁 Project Structure

```text
app/src/main/java/com/forcesleep/
├── core/      # the rules, pure Kotlin: Schedule, Policy, UnlockQuota, CallUnlock, PaymentMode, Lend, Protection,
│              # WakeAlarm, ReadMatch, ReadingList, Paragraphs
├── service/   # GuardService, BlockOverlay, CallWatcher, PaymentWatchService, ServiceWatch, WakeService, SpeechReader
├── admin/     # AdminReceiver (device admin)
├── data/      # Store (saved on the phone only)
└── ui/        # the screens
app/src/test/  # unit tests for core/
Force-Sleep-Lite/  # the Lite version, a separate Gradle project
```

---

## 🔑 Permissions

The app has **no internet permission**, so it can't send anything itself. One thing to know: while you read the wake-up
paragraph, the phone's speech-to-text (normally Google's) listens, and it may process the sound online.

| Permission | Reason |
|---|---|
| Accessibility service | See which app is open and cover blocked ones |
| Device admin | Stop it being uninstalled |
| `READ_PHONE_STATE`, `READ_CALL_LOG` | Call unlock: count calls to trusted contacts |
| `POST_NOTIFICATIONS` | Warnings and the lend mode *Lock here* button |
| `USE_BIOMETRIC` | End lend mode |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `PACKAGE_USAGE_STATS` | Watch which app is open during payment mode |
| `SYSTEM_ALERT_WINDOW` | Ask you to turn Force Sleep back on after a payment |
| `WRITE_SECURE_SETTINGS` | Optional, from a computer: turn the service back on by itself after a payment |
| `RECORD_AUDIO` | Wake-up alarm: hear you read. Only used while the paragraph is on screen |
| `USE_EXACT_ALARM`, `SCHEDULE_EXACT_ALARM` | Ring on time |
| `USE_FULL_SCREEN_INTENT`, `FOREGROUND_SERVICE_SYSTEM_EXEMPTED`, `WAKE_LOCK`, `VIBRATE` | Ring over the lock screen until the paragraph is read |
| `QUERY_ALL_PACKAGES` | Find the dialer, WhatsApp and payment apps |
| `RECEIVE_BOOT_COMPLETED`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Keep running after a restart and in the background |

---

## 🚀 How to Use

- **At night:** nothing to do. The block starts at 11:30 PM and ends at 4:00 AM.
- **Add a trusted contact:** open **Call unlock** and add the number. It counts from 24 hours later.
- **Emergency:** on the *Sleep time* screen tap **Emergency unlock** and watch the 10-minute countdown.
- **Pay:** just open the payment app. If it still complains about accessibility, close it and open it again within 3 minutes.
- **Wake up:** open **Wake-up alarm**, tap **Add alarm**, pick the time, then the days. Add more the same way. Try **Practice reading** once first.
- **Change what you read:** **Wake-up alarm → Paragraph**. Tap a ready-made one to use it next, or tap **Write a paragraph**.
- **Turn it off:** **Disable protection (24 h)**, then wait.

---

## ❓ FAQ

**Can I change the hours?**
Not in the app, on purpose. They are in `core/Schedule.kt`; change them and build your own.

**Can I write a paragraph in another language?**
Not yet. The alarm listens for English, so your own paragraphs must use English letters. Names and numbers are often misheard.

**Why isn't it on the Play Store?**
Google Play limits this use of the accessibility service.

**Does payment mode need a computer?**
No. Android lets the app switch its accessibility service off, but not back on, so you turn it back on after a payment. A one-time
grant over `adb` makes that automatic.

**What can't it do?**

- Safe Mode, ADB and a factory reset can get around it; it is a commitment device, not parental control.
- Some package names (dialer, launcher, camera) are Samsung's.
- Net banking in Chrome ends payment mode; use the bank's app.
- In lend mode, two WhatsApp chats with the same name can't be told apart.
- Without phone and call-log permissions, call unlock is off.
- The wake-up alarm can't ring while the phone is switched off, or after a restart until the phone is unlocked once.

---

## 👨‍💻 Developer

<div align="center">

**Atanu Biswas**

[![GitHub](https://img.shields.io/badge/GitHub-181717?style=for-the-badge&logo=github&logoColor=white)](https://github.com/atanucsejgec)
[![LinkedIn](https://img.shields.io/badge/LinkedIn-0A66C2?style=for-the-badge&logo=linkedin&logoColor=white)](https://www.linkedin.com/in/atanu-biswas-58aa0b28b/)
[![Instagram](https://img.shields.io/badge/Instagram-E4405F?style=for-the-badge&logo=instagram&logoColor=white)](https://www.instagram.com/atanubiswas7450/)

</div>

---

## 🤝 Contributors

<div align="center">

[![Contributors](https://contrib.rocks/image?repo=atanucsejgec/Force-Sleep-Lock-Android)](https://github.com/atanucsejgec/Force-Sleep-Lock-Android/graphs/contributors)

</div>

---

## 📄 License

This project is released under the [MIT License](LICENSE). Copyright (c) 2026 Atanu Biswas.

---

## 🙏 Acknowledgements

* Kotlin
* JUnit 4

<sub>The Android robot is reproduced or modified from work created and shared by Google and used according to terms described in the [Creative Commons 3.0 Attribution License](https://creativecommons.org/licenses/by/3.0/).</sub>

---

<div align="center">

⭐ If you find this app useful, please star the repository! ⭐

[⬇️ Download APK](https://drive.google.com/file/d/1KfV_aCK6hCJ2oCy1uUM649PzSYSMs_Ix/view) • [📥 GitHub Release](https://github.com/atanucsejgec/Force-Sleep-Lock-Android/releases/latest/download/Force-Sleep-Lock-Android.apk) • [📦 All releases](https://github.com/atanucsejgec/Force-Sleep-Lock-Android/releases) • [🐛 Report Bug](https://github.com/atanucsejgec/Force-Sleep-Lock-Android/issues/new) • [💡 Request Feature](https://github.com/atanucsejgec/Force-Sleep-Lock-Android/issues/new)

</div>

<p align="center">
  <img src="https://capsule-render.vercel.app/api?type=waving&color=0:818CF8,100:0B0D14&height=120&section=footer&animation=fadeIn" width="100%"/>
</p>
