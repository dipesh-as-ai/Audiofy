package com.audiofy.app.data.feedback

import com.audiofy.app.data.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GrowthLogicTest {

    private val day = 24L * 60 * 60 * 1000

    @Test
    fun `update check compares versions numerically`() {
        assertTrue(UpdateChecker.isNewer("v1.1.0", "1.0.2"))
        assertTrue(UpdateChecker.isNewer("1.10.0", "1.9.9"))
        assertTrue(UpdateChecker.isNewer("v2.0", "1.9.9"))
        assertFalse(UpdateChecker.isNewer("v1.0.2", "1.0.2"))
        assertFalse(UpdateChecker.isNewer("1.0.1", "1.0.2"))
        assertFalse(UpdateChecker.isNewer("v1.1.0-beta", "1.1.0"))
        assertFalse(UpdateChecker.isNewer("latest", "1.0.0"))
    }

    @Test
    fun `review prompt waits for 3 days and 10 songs`() {
        val start = 1_000_000_000L
        fun show(daysIn: Int, plays: Int, dismissals: Int = 0, lastDismissed: Long = 0L, reviewed: Boolean = false) =
            ReviewPromptPolicy.shouldShow(start, start + daysIn * day, plays, dismissals, lastDismissed, reviewed)

        assertFalse(show(daysIn = 2, plays = 50))
        assertFalse(show(daysIn = 5, plays = 9))
        assertTrue(show(daysIn = 3, plays = 10))
        assertFalse(show(daysIn = 10, plays = 40, reviewed = true))
        assertFalse(show(daysIn = 10, plays = 40, dismissals = 2))
        // Snoozed for a week after the first "not now"
        assertFalse(show(daysIn = 10, plays = 40, dismissals = 1, lastDismissed = start + 7 * day))
        assertTrue(show(daysIn = 15, plays = 40, dismissals = 1, lastDismissed = start + 7 * day))
    }

    @Test
    fun `form wiring parses entry ids and skips blank fields`() {
        assertNull(FeedbackForm.parse("", "type=entry.1"))
        val form = FeedbackForm.parse(
            "1FAIpQLSabc",
            "type=entry.11;rating=entry.22;message=entry.33;version=entry.44;android=entry.55;device=entry.66"
        )!!
        assertEquals("https://docs.google.com/forms/d/e/1FAIpQLSabc/formResponse", form.submitUrl)

        val fields = FeedbackClient.buildFields(
            form,
            FeedbackReport(type = FeedbackType.REVIEW, rating = 5, message = "Love it"),
            FeedbackClient.DeviceInfo(appVersion = "1.1.0", android = "Android 15 (API 35)", device = "Xiaomi Redmi")
        ).toMap()
        assertEquals("Review", fields["entry.11"])
        assertEquals("5", fields["entry.22"])
        assertEquals("Love it", fields["entry.33"])
        assertEquals("1.1.0", fields["entry.44"])
        assertEquals("Xiaomi Redmi", fields["entry.66"])
        // contact/theme/crash have no entry configured, so nothing is sent for them
        assertEquals(6, fields.size)
    }

    @Test
    fun `crash report text carries version and stack trace`() {
        val text = CrashReporter.format("main", IllegalStateException("boom"))
        assertTrue(text.startsWith("Audiofy "))
        assertTrue(text.contains("IllegalStateException: boom"))
    }
}
