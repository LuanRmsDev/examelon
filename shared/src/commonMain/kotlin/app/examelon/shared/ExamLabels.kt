package app.examelon.shared

/** The names learners see for the exam codes that content carries (`ielts_academic`, `toefl_ibt`, ...). */
private val labels = mapOf(
    "toefl_ibt" to "TOEFL iBT",
    "ielts_academic" to "IELTS Academic",
    "ielts_general" to "IELTS General",
    "cambridge_b2_first" to "Cambridge B2 First",
    "cambridge_c1_advanced" to "Cambridge C1 Advanced",
    "cambridge_c2_proficiency" to "Cambridge C2 Proficiency",
    "toeic_lr" to "TOEIC",
    "toeic_speaking" to "TOEIC Speaking",
    "det" to "Duolingo",
    "pte_academic" to "PTE Academic",
    "svar" to "SVAR",
)

/** A readable name for an exam code. A code this app version does not know yet is shown as written, never dropped. */
fun examLabel(code: String): String = labels[code] ?: code.replace('_', ' ').uppercase()

/**
 * Short labels for a list of exam codes: IELTS Academic and General collapse into one "IELTS", repeats are removed,
 * and the order the content gave is kept.
 */
fun examLabels(codes: List<String>): List<String> =
    codes.map { if (it == "ielts_academic" || it == "ielts_general") "IELTS" else examLabel(it) }.distinct()

/** Exams with a "listen and repeat what you heard" task: TOEFL iBT, PTE Academic (Repeat Sentence) and SVAR. */
val LISTEN_REPEAT_EXAMS = listOf("toefl_ibt", "pte_academic", "svar")
