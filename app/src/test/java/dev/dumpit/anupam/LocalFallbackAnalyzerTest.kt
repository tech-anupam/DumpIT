package dev.dumpit.anupam

import dev.dumpit.anupam.data.ai.LocalFallbackAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class LocalFallbackAnalyzerTest {

    private val analyzer = LocalFallbackAnalyzer()
    private val now = ZonedDateTime.of(2026, 12, 6, 10, 0, 0, 0, ZoneId.of("UTC"))

    @Test
    fun reminderPhraseExtractsTimeAndReminderFolder() {
        val result = analyzer.analyze("Remind me tomorrow at 9am to call dentist", now)
        assertEquals("Reminders", result.folderName)
        assertNotNull(result.parsedReminderAtMillis)
    }

    @Test
    fun ideaPhraseRoutesToIdeasAndFlagsResearch() {
        val result = analyzer.analyze("App idea for a smart pantry tracker", now)
        assertEquals("Ideas", result.folderName)
        assertTrue(result.shouldResearch)
    }

    @Test
    fun ambiguousTextFallsBackToInboxWithLowConfidence() {
        val result = analyzer.analyze("Blue velvet notebook", now)
        assertEquals("Inbox", result.folderName)
        assertTrue(result.confidence < 0.55f)
    }

    @Test
    fun hinglishErrandRoutesToTasks() {
        val result = analyzer.analyze("merko sbji lene jaana hai aaj", now)
        assertEquals("Tasks", result.folderName)
        assertEquals(false, result.shouldResearch)
    }
}
