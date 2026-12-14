package app.examelon.domain.listening

/**
 * The exam codes (docs/02) behind the names on the Tests screen. IELTS Academic and General Training share one
 * Listening section, so both cards show the same tests.
 */
fun listeningExamCodes(examName: String): List<String>? = when (examName) {
    "TOEFL iBT" -> listOf("toefl_ibt")
    "IELTS Academic", "IELTS General Training" -> listOf("ielts_academic", "ielts_general")
    "Cambridge B2 First" -> listOf("cambridge_b2_first")
    "Cambridge C1 Advanced" -> listOf("cambridge_c1_advanced")
    "Cambridge C2 Proficiency" -> listOf("cambridge_c2_proficiency")
    "TOEIC Listening & Reading" -> listOf("toeic_lr")
    "Duolingo English Test" -> listOf("det")
    "PTE Academic" -> listOf("pte_academic")
    "SVAR Spoken English" -> listOf("svar")
    else -> null
}
