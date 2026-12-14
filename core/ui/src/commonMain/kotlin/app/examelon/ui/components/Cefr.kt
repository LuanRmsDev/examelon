package app.examelon.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** The names of the CEFR levels, for the result. */
fun cefrName(code: String): String = when (code) {
    "A1" -> "Beginner"
    "A2" -> "Elementary"
    "B1" -> "Intermediate"
    "B2" -> "Upper intermediate"
    "C1" -> "Advanced"
    else -> "Proficient"
}

/** The app's skill kind for a skill code from the server, or null for one the app has no card for. */
fun skillKindOf(code: String): SkillKind? = when (code) {
    "listening" -> SkillKind.Listening
    "speaking" -> SkillKind.Speaking
    "fluency" -> SkillKind.Fluency
    "pronunciation" -> SkillKind.Pronunciation
    "reading" -> SkillKind.Reading
    "writing" -> SkillKind.Writing
    "grammar" -> SkillKind.Grammar
    "vocabulary" -> SkillKind.Vocabulary
    else -> null
}

/** `2026-12-12T12:00:00Z` as `2026-12-12`: the server sends UTC and a day is precise enough here. */
fun dateOf(iso: String): String = iso.take(10)
