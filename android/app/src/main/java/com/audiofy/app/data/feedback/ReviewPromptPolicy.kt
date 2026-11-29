package com.audiofy.app.data.feedback

/** When to show the one-time "Enjoying Audiofy?" card. */
object ReviewPromptPolicy {
    const val MIN_DAYS = 3
    const val MIN_PLAYS = 10
    const val MAX_DISMISSALS = 2
    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val SNOOZE_MS = 7 * DAY_MS

    fun shouldShow(
        firstOpenAt: Long,
        now: Long,
        songsPlayed: Int,
        dismissals: Int,
        lastDismissedAt: Long,
        alreadyReviewed: Boolean
    ): Boolean {
        if (alreadyReviewed || dismissals >= MAX_DISMISSALS) return false
        if (firstOpenAt <= 0L || now - firstOpenAt < MIN_DAYS * DAY_MS) return false
        if (songsPlayed < MIN_PLAYS) return false
        return lastDismissedAt <= 0L || now - lastDismissedAt >= SNOOZE_MS
    }
}
