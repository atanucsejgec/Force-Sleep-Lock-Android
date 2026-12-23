package com.forcesleep.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime

/** The owner's morning alarm. No [days] means it rings once and then turns itself off. */
data class WakeConfig(val enabled: Boolean, val time: LocalTime, val days: Set<DayOfWeek>) {

    /** The next ring strictly after [now], or null when the alarm is off. */
    fun nextRing(now: LocalDateTime): LocalDateTime? {
        if (!enabled) return null
        return (0L..7L).map { now.toLocalDate().plusDays(it).atTime(time) }
            .firstOrNull { it.isAfter(now) && (days.isEmpty() || it.dayOfWeek in days) }
    }
}

enum class WakePhase { RINGING, READING, TYPING }

/** An alarm that has gone off and is not finished yet. [deadline] is null while it rings. */
data class WakeSession(
    val startedAt: Instant,
    val phase: WakePhase,
    val deadline: Instant?,
    /** What to read. Kept here, so every round of one alarm asks the same even if the list changes. */
    val text: String,
    /** Rounds that ran out of time. */
    val failedRounds: Int = 0,
) {
    fun encode(): String =
        "${startedAt.toEpochMilli()}|$phase|${deadline?.toEpochMilli() ?: ""}|$failedRounds|$text"

    companion object {
        fun decode(s: String?): WakeSession? {
            val f = s?.split("|", limit = 5) ?: return null // the text comes last and may contain a |
            if (f.size != 5) return null
            // Version 1.1.0 saved "place in Paragraphs.ALL|failed rounds" there; a text is never just a number.
            val old = f[4].toIntOrNull()
            return WakeSession(
                Instant.ofEpochMilli(f[0].toLongOrNull() ?: return null),
                WakePhase.entries.firstOrNull { it.name == f[1] } ?: return null,
                f[2].toLongOrNull()?.let(Instant::ofEpochMilli),
                if (old == null) f[4] else Paragraphs.ALL.getOrNull(f[3].toIntOrNull() ?: return null) ?: return null,
                old ?: f[3].toIntOrNull() ?: return null,
            )
        }
    }
}

/**
 * RINGING --Stop--> READING (2 min, silent) --read well--> over.
 * Out of time: RINGING again, with the same paragraph. Gives up [GIVE_UP] after the alarm time.
 */
object WakeRules {
    val READ_TIME: Duration = Duration.ofMinutes(2)
    val TYPE_TIME: Duration = Duration.ofMinutes(5)
    val GIVE_UP: Duration = Duration.ofMinutes(60)
    private const val ROUNDS_BEFORE_TYPING = 2

    fun start(now: Instant, text: String) = WakeSession(now, WakePhase.RINGING, null, text)

    fun stopPressed(s: WakeSession, now: Instant, readTime: Duration = READ_TIME): WakeSession =
        if (s.phase != WakePhase.RINGING) s else s.copy(phase = WakePhase.READING, deadline = now + readTime)

    /** Typing is slower than reading, so it gets its own, longer time — once per round. */
    fun startTyping(s: WakeSession, now: Instant): WakeSession =
        if (s.phase != WakePhase.READING) s else s.copy(phase = WakePhase.TYPING, deadline = now + TYPE_TIME)

    /** A phone call silenced the alarm; nobody can read during a call, so it isn't a failed round. */
    fun afterCall(s: WakeSession): WakeSession = s.copy(phase = WakePhase.RINGING, deadline = null)

    /** The session as it should be at [now]; null when the alarm has given up. */
    fun tick(s: WakeSession, now: Instant): WakeSession? {
        if (s.deadline != null && now.isBefore(s.deadline)) return s
        if (!now.isBefore(s.startedAt + GIVE_UP)) return null
        return if (s.deadline == null) s
        else s.copy(phase = WakePhase.RINGING, deadline = null, failedRounds = s.failedRounds + 1)
    }

    /** The way out when speech-to-text doesn't work, so the alarm can never trap the owner. */
    fun canType(speechBroken: Boolean, failedRounds: Int): Boolean =
        speechBroken || failedRounds >= ROUNDS_BEFORE_TYPING
}
