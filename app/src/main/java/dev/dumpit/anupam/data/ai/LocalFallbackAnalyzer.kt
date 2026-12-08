package dev.dumpit.anupam.data.ai

import dev.dumpit.anupam.domain.model.DefaultFolder
import java.time.ZonedDateTime
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocalFallbackAnalyzer @Inject constructor() {

    fun analyze(
        rawText: String,
        now: ZonedDateTime = ZonedDateTime.now()
    ): ParsedCaptureAnalysis {
        val cleaned = rawText.trim()
        val lower = cleaned.lowercase(Locale.ROOT)
        val reminderMillis = extractReminderMillis(lower, now)

        val folderName = when {
            reminderMillis != null -> DefaultFolder.REMINDERS.folderName
            IdeaKeywordRegex.containsMatchIn(lower) -> DefaultFolder.IDEAS.folderName
            ResearchKeywordRegex.containsMatchIn(lower) -> DefaultFolder.RESEARCH.folderName
            TaskKeywordRegex.containsMatchIn(lower) -> DefaultFolder.TASKS.folderName
            PersonalKeywordRegex.containsMatchIn(lower) -> DefaultFolder.PERSONAL.folderName
            else -> DefaultFolder.INBOX.folderName
        }

        val subfolderName = when (folderName) {
            DefaultFolder.IDEAS.folderName -> "Concepts"
            DefaultFolder.TASKS.folderName -> "Errands"
            DefaultFolder.RESEARCH.folderName -> "Topics"
            DefaultFolder.PERSONAL.folderName -> "Notes"
            DefaultFolder.REMINDERS.folderName -> "Schedule"
            else -> null
        }

        val confidence = if (folderName == DefaultFolder.INBOX.folderName) 0.45f else 0.72f
        val title = buildShortTitle(cleaned)
        val tags = extractTags(lower, folderName)
        val shouldResearch = folderName == DefaultFolder.IDEAS.folderName ||
            folderName == DefaultFolder.RESEARCH.folderName
        val reply = if (reminderMillis != null) {
            "Detected a reminder for $folderName."
        } else {
            "Filed under $folderName."
        }

        return ParsedCaptureAnalysis(
            title = title,
            folderName = folderName,
            subfolderName = subfolderName,
            tags = tags,
            summary = cleaned.take(160),
            parsedReminderAtMillis = reminderMillis,
            confidence = confidence,
            assistantReply = reply,
            shouldResearch = shouldResearch,
            providerName = "Local"
        )
    }

    private fun extractReminderMillis(lower: String, now: ZonedDateTime): Long? {
        val inMatch = InDurationRegex.find(lower)
        if (inMatch != null) {
            val amount = inMatch.groupValues[1].toLongOrNull() ?: 1L
            val unit = inMatch.groupValues[2]
            val target = when {
                unit.startsWith("min") -> now.plusMinutes(amount)
                unit.startsWith("hour") || unit.startsWith("hr") -> now.plusHours(amount)
                unit.startsWith("day") -> now.plusDays(amount)
                else -> now.plusMinutes(amount)
            }
            return target.toInstant().toEpochMilli()
        }

        val hasTomorrow = TomorrowRegex.containsMatchIn(lower)
        val hasTonight = TonightRegex.containsMatchIn(lower)
        val hasRemind = RemindRegex.containsMatchIn(lower)
        val timeMatch = TimeRegex.find(lower)
        if (!hasTomorrow && !hasTonight && timeMatch == null && !hasRemind) {
            return null
        }

        var baseDate = if (hasTomorrow) now.toLocalDate().plusDays(1) else now.toLocalDate()
        var hour = if (hasTonight) 20 else 9
        var minute = 0

        if (timeMatch != null) {
            val rawHour = timeMatch.groupValues[1].toIntOrNull() ?: 9
            val rawMin = timeMatch.groupValues[2].toIntOrNull() ?: 0
            val amPm = timeMatch.groupValues[3]
            hour = when {
                amPm == "pm" && rawHour < 12 -> rawHour + 12
                amPm == "am" && rawHour == 12 -> 0
                else -> rawHour
            }.coerceIn(0, 23)
            minute = rawMin.coerceIn(0, 59)
        } else if (!hasTomorrow && !hasTonight) {
            return now.plusHours(1).toInstant().toEpochMilli()
        }

        var scheduled = baseDate.atTime(hour, minute).atZone(now.zone)
        if (!hasTomorrow && !scheduled.isAfter(now)) {
            baseDate = baseDate.plusDays(1)
            scheduled = baseDate.atTime(hour, minute).atZone(now.zone)
        }
        return scheduled.toInstant().toEpochMilli()
    }

    private fun buildShortTitle(text: String): String {
        val line = text.lineSequence().firstOrNull()?.trim().orEmpty()
        return if (line.length <= 48) line else line.take(45).trimEnd() + "..."
    }

    private fun extractTags(lower: String, folderName: String): List<String> {
        val candidates = mutableListOf(folderName.lowercase(Locale.ROOT))
        if (ErrandTagRegex.containsMatchIn(lower)) candidates.add("errand")
        if (FollowupTagRegex.containsMatchIn(lower)) candidates.add("followup")
        if (StudyTagRegex.containsMatchIn(lower)) candidates.add("study")
        return candidates.distinct().take(3)
    }

    private companion object {
        val IdeaKeywordRegex = Regex("\\b(idea|concept|app|startup|design|brainstorm)\\b")
        val ResearchKeywordRegex = Regex("\\b(research|why|how|what is|compare|best|review)\\b")
        val TaskKeywordRegex = Regex("\\b(buy|pay|call|email|send|fix|finish|book|clean|submit|sbji|sabji|lena|lene|jaana|jana|krna|karna|khareedna)\\b")
        val PersonalKeywordRegex = Regex("\\b(birthday|mom|dad|friend|doctor|workout|gym)\\b")
        val TomorrowRegex = Regex("\\b(tomorrow|kal)\\b")
        val TonightRegex = Regex("\\b(tonight|shaam|raat)\\b")
        val RemindRegex = Regex("\\bremind(er)?\\b")
        val ErrandTagRegex = Regex("\\b(buy|grocer|groceries|sbji|sabji)\\b")
        val FollowupTagRegex = Regex("\\b(call|email)\\b")
        val StudyTagRegex = Regex("\\b(learn|compare)\\b")
        val InDurationRegex = Regex("""\bin\s+(\d+)\s*(min|mins|minute|minutes|hour|hours|hr|hrs|day|days)\b""")
        val TimeRegex = Regex("""\b(\d{1,2})(?::(\d{2}))?\s*(am|pm)\b""")
    }
}
