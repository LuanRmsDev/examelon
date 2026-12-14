package app.examelon.ui.components

import androidx.compose.ui.graphics.Color
import app.examelon.ui.theme.ExamelonColors

/** The six skills in their fixed display order. Each owns one hue, its soft tint and its icon. */
enum class SkillKind(val label: String, val icon: ExIcon) {
    Listening("Listening", ExIcons.Listening),
    Speaking("Speaking", ExIcons.Speaking),
    Reading("Reading", ExIcons.Reading),
    Writing("Writing", ExIcons.Writing),
    Grammar("Grammar", ExIcons.Grammar),
    Vocabulary("Vocabulary", ExIcons.Vocabulary),

    /** Measured from speaking in the placement test; drawn like Speaking (same icon and colors) until the design has its own. */
    Fluency("Fluency", ExIcons.Speaking),
    Pronunciation("Pronunciation", ExIcons.Speaking);

    fun color(c: ExamelonColors): Color = when (this) {
        Listening -> c.skillListening
        Speaking, Fluency, Pronunciation -> c.skillSpeaking
        Reading -> c.skillReading
        Writing -> c.skillWriting
        Grammar -> c.skillGrammar
        Vocabulary -> c.skillVocabulary
    }

    fun soft(c: ExamelonColors): Color = when (this) {
        Listening -> c.skillListeningSoft
        Speaking, Fluency, Pronunciation -> c.skillSpeakingSoft
        Reading -> c.skillReadingSoft
        Writing -> c.skillWritingSoft
        Grammar -> c.skillGrammarSoft
        Vocabulary -> c.skillVocabularySoft
    }
}
