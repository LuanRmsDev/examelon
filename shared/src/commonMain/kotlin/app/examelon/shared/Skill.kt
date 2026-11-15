package app.examelon.shared

import kotlinx.serialization.Serializable

/** The app is organized by skill, not by exam (see docs/README.md, decision 1). */
@Serializable
enum class Skill {
    LISTENING,
    SPEAKING,
    READING,
    WRITING,
    GRAMMAR_VOCABULARY,
}
