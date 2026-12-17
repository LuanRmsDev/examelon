package app.examelon.shared.scoring

/** What the rules found in one written text: a score between 0 and 1 and the lines of feedback. */
data class WritingAssessment(val fraction: Double, val words: Int, val feedback: List<String>)

/**
 * Rule-based feedback on a written text, the same on the apps and the server. It is not a grade and does not read for
 * meaning: it checks what can be counted. Five parts: length (30%), content points (30%), structure (15%), linking
 * words (15%) and variety (10%). [points] lists, for each idea the task asks for, the words that show it was covered.
 * A text shorter than half the minimum has its whole score scaled down in proportion, so that a sentence or two cannot
 * collect the marks for content, linking and variety that a full answer would earn.
 */
object WritingScoring {
    private val LINKERS = listOf(
        "however", "therefore", "moreover", "furthermore", "in addition", "for example", "for instance", "although", "while", "whereas",
        "because", "since", "as a result", "consequently", "on the other hand", "in contrast", "firstly", "secondly", "finally",
        "in conclusion", "to sum up", "overall", "besides", "despite", "nevertheless", "in my opinion", "first of all", "also",
        "but", "so that", "such as", "unless", "meanwhile", "afterwards", "then",
    )
    private val OPENERS = listOf("dear", "hi ", "hello", "to whom", "i am writing", "i'm writing")

    fun wordCount(text: String): Int = text.trim().split(Regex("\\s+")).count { w -> w.any { it.isLetterOrDigit() } }

    fun assess(text: String, minWords: Int, maxWords: Int, points: List<List<String>>): WritingAssessment {
        val words = wordCount(text)
        if (words == 0) return WritingAssessment(0.0, 0, listOf("You did not write anything."))
        val lower = text.lowercase()
        val notes = mutableListOf<String>()

        // Length: full marks inside the range, falling away to zero at half the minimum or double the maximum.
        val length = when {
            words < minWords -> ((words - minWords / 2.0) / (minWords / 2.0)).coerceIn(0.0, 1.0)
            maxWords > 0 && words > maxWords -> (1 - (words - maxWords).toDouble() / maxWords).coerceIn(0.0, 1.0)
            else -> 1.0
        }
        notes += when {
            words < minWords -> "Too short: $words words, the task asks for at least $minWords."
            maxWords > 0 && words > maxWords -> "Too long: $words words, the task asks for at most $maxWords."
            else -> "Length is right: $words words."
        }

        // Content points: each is covered when any of its words appears in the text.
        val covered = points.count { p -> p.any { lower.contains(it.trim().lowercase()) } }
        val content = if (points.isEmpty()) 1.0 else covered.toDouble() / points.size
        if (points.isNotEmpty()) {
            notes += if (covered == points.size) "You covered every point the task asks for."
            else "You covered $covered of ${points.size} points. Missing: ${points.filter { p -> p.none { lower.contains(it.trim().lowercase()) } }.joinToString("; ") { it.first() }}."
        }

        // Structure: sentences, and paragraphs (or a greeting and closing for a letter) in longer texts.
        val sentences = text.split(Regex("(?<=[.!?])\\s+")).filter { wordCount(it) > 0 }
        val paragraphs = text.split(Regex("\\n\\s*\\n|\\n")).count { wordCount(it) > 0 }
        val needsParagraphs = minWords >= 120
        val structure = when {
            sentences.size < 2 && minWords >= 30 -> 0.3
            needsParagraphs && paragraphs < 2 -> 0.5
            needsParagraphs && paragraphs < 3 && minWords >= 200 -> 0.8
            else -> 1.0
        }
        if (structure < 1.0) notes += if (needsParagraphs && paragraphs < 3) "Split the text into paragraphs: an introduction, the main ideas, a conclusion." else "Write full sentences."
        else notes += "The structure is clear."

        // Linking words.
        val used = LINKERS.filter { Regex("\\b" + Regex.escape(it) + "\\b").containsMatchIn(lower) }
        val wanted = when { minWords >= 200 -> 4; minWords >= 100 -> 3; minWords >= 40 -> 2; else -> 1 }
        val short = minWords < 20 // a single sentence: linking words and variety do not apply
        val linking = if (short) 1.0 else (used.size.toDouble() / wanted).coerceAtMost(1.0)
        if (!short) notes += if (linking >= 1.0) "Good use of linking words (${used.take(4).joinToString()})."
        else "Use more linking words to connect your ideas, such as however, because, for example, in addition."

        // Variety: different words (not the same few repeated) and sentences of different lengths.
        val tokens = lower.split(Regex("[^a-z']+")).filter { it.length > 2 }
        val ratio = if (tokens.size < 10) 1.0 else tokens.toSet().size.toDouble() / tokens.size
        val lengths = sentences.map { wordCount(it) }
        val varied = lengths.size < 3 || (lengths.max() - lengths.min()) >= 4
        val variety = if (short) 1.0 else (if (ratio >= 0.55) 0.6 else (ratio / 0.55) * 0.6) + (if (varied) 0.4 else 0.1)
        if (!short) notes += if (variety >= 0.9) "Your vocabulary and sentence length are varied."
        else if (ratio < 0.55) "You repeat the same words: try synonyms."
        else "Vary your sentence length: mix short and longer sentences."

        if (OPENERS.none { lower.trimStart().startsWith(it) } && minWords in 40..400 && (lower.contains("dear ") || lower.contains("yours "))) notes += "Check the greeting and closing of your letter."

        val parts = 0.30 * length + 0.30 * content + 0.15 * structure + 0.15 * linking + 0.10 * variety.coerceAtMost(1.0)
        // Far too short: what there is cannot be worth more than its share of half the minimum length.
        val halfMinimum = minWords / 2.0
        val fraction = if (words < halfMinimum) parts * (words / halfMinimum) else parts
        return WritingAssessment(fraction.coerceIn(0.0, 1.0), words, notes)
    }
}
