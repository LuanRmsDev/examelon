package app.examelon.shared

import kotlinx.serialization.Serializable

/** Exams act as tags, filters and recommendation profiles — never as separate app sections. */
@Serializable
enum class Exam {
    TOEFL_IBT,
    IELTS,
    CAMBRIDGE_B2_FIRST,
    CAMBRIDGE_C1_ADVANCED,
    CAMBRIDGE_C2_PROFICIENCY,
    TOEIC,
    PTE_ACADEMIC,
    SVAR,
}
