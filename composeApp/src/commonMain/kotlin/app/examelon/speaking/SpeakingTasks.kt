package app.examelon.speaking

import app.examelon.shared.api.SpeakingPrompt
import app.examelon.shared.api.SpeakingTask

/** How the Speaking screens present one task type: its name, what it is, and the exams it helps with. */
internal class TaskInfo(val title: String, val description: String, val instruction: String, val exams: List<String>)

internal fun SpeakingTask.info(): TaskInfo = when (this) {
    SpeakingTask.READ_ALOUD -> TaskInfo(
        "Read aloud", "Read a short text out loud. We compare what we hear with the text.", "Read this aloud",
        listOf("pte_academic", "det", "svar"),
    )
    SpeakingTask.SPEAK_TOPIC -> TaskInfo(
        "Speak on a topic", "Answer a question in your own words. You get time to prepare first.", "Answer this question",
        listOf("ielts_academic", "toefl_ibt", "det", "svar"),
    )
    SpeakingTask.INTERVIEW -> TaskInfo(
        "Interview question", "Answer a short question straight away, as in an interview.", "Answer this question",
        listOf("ielts_academic", "toefl_ibt", "cambridge_b2_first", "cambridge_c1_advanced"),
    )
    SpeakingTask.CUE_CARD -> TaskInfo(
        "Cue card", "Prepare for a minute, then speak for up to two minutes about the topic on the card.", "Talk about this topic",
        listOf("ielts_academic", "cambridge_c1_advanced", "cambridge_c2_proficiency"),
    )
    SpeakingTask.SITUATION -> TaskInfo(
        "Situation", "Respond to a real-life situation: ask, explain or suggest a solution.", "What would you say?",
        listOf("toeic_speaking", "cambridge_b2_first", "det"),
    )
    SpeakingTask.SHORT_ANSWER -> TaskInfo(
        "Short answer", "Answer a quick question in a word or a few words.", "Answer briefly",
        listOf("pte_academic", "svar"),
    )
    SpeakingTask.OPPOSITE -> TaskInfo(
        "Opposites", "Say the opposite of the word.", "Say the opposite of",
        listOf("svar"),
    )
    SpeakingTask.SENTENCE_BUILD -> TaskInfo(
        "Sentence build", "Put the parts in order and say the whole sentence.", "Say these parts as one sentence",
        listOf("svar"),
    )
    SpeakingTask.RETELL -> TaskInfo(
        "Re-tell", "Read a short text. It disappears, then you tell it again in your own words.", "Read this, then retell it",
        listOf("pte_academic", "svar"),
    )
}

/** The order and grouping on the "choose a task" screen. */
internal val taskGroups: List<Pair<String, List<SpeakingTask>>> = listOf(
    "Exam speaking" to listOf(SpeakingTask.INTERVIEW, SpeakingTask.SPEAK_TOPIC, SpeakingTask.CUE_CARD, SpeakingTask.SITUATION),
    "Read and repeat" to listOf(SpeakingTask.READ_ALOUD, SpeakingTask.SENTENCE_BUILD, SpeakingTask.RETELL),
    "Quick answers" to listOf(SpeakingTask.SHORT_ANSWER, SpeakingTask.OPPOSITE),
)

/** True when the learner can start recording at once: nothing to prepare. */
internal val SpeakingTask.recordsDirectly: Boolean
    get() = this == SpeakingTask.READ_ALOUD || this == SpeakingTask.SHORT_ANSWER || this == SpeakingTask.OPPOSITE || this == SpeakingTask.SENTENCE_BUILD

/** Right-or-wrong tasks: they show "Correct" and the accepted answers instead of an estimated level. */
internal val SpeakingTask.isDrill: Boolean
    get() = this == SpeakingTask.SHORT_ANSWER || this == SpeakingTask.OPPOSITE

/** A re-tell shows its text during the preparation time only. */
internal val SpeakingTask.hidesTextWhileAnswering: Boolean
    get() = this == SpeakingTask.RETELL

/** The parts of a sentence-build prompt, in the scrambled order the author wrote them. */
internal fun SpeakingPrompt.parts(): List<String> = text.split(" / ").map { it.trim() }.filter { it.isNotEmpty() }
