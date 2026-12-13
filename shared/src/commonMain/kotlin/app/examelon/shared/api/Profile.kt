package app.examelon.shared.api

import app.examelon.shared.examLabel
import kotlinx.serialization.Serializable

/** One choice in a question the learner answers about themselves: what is stored, and what they read. */
data class ProfileChoice(val code: String, val label: String)

/**
 * The questions asked after signing up, and what each may answer. The server accepts only these codes; the app draws its
 * pickers from the same lists, so the two never disagree. A code is stored, never a label.
 */
object ProfileOptions {
    const val OTHER_LANGUAGE = "other"
    const val NO_EXAM = "none"

    val languages = listOf(
        "pt" to "Portuguese", "es" to "Spanish", "fr" to "French", "de" to "German", "it" to "Italian", "ar" to "Arabic",
        "zh" to "Chinese", "hi" to "Hindi", "bn" to "Bengali", "ur" to "Urdu", "ja" to "Japanese", "ko" to "Korean",
        "ru" to "Russian", "uk" to "Ukrainian", "pl" to "Polish", "tr" to "Turkish", "fa" to "Persian", "vi" to "Vietnamese",
        "id" to "Indonesian", "th" to "Thai", "nl" to "Dutch", "el" to "Greek", "he" to "Hebrew", OTHER_LANGUAGE to "Another language",
    ).map { ProfileChoice(it.first, it.second) }

    val goals = listOf(
        "exam" to "Pass an English exam", "study" to "Study abroad", "work" to "Get ahead at work", "job" to "Find a job abroad",
        "travel" to "Travel and live abroad", "improve" to "Improve my English in general",
    ).map { ProfileChoice(it.first, it.second) }

    /** The exams the app has content for, then "none". */
    val exams = listOf(
        "ielts_academic", "ielts_general", "toefl_ibt", "cambridge_b2_first", "cambridge_c1_advanced", "cambridge_c2_proficiency",
        "toeic_lr", "det", "pte_academic", "svar",
    ).map { ProfileChoice(it, examLabel(it)) } + ProfileChoice(NO_EXAM, "No exam, I just want to improve")

    /** Minutes a day the learner wants to practise. */
    val dailyMinutes = listOf(10, 20, 30, 60)

    const val OTHER_COUNTRY = "other"

    /** Where the learner lives. Optional. Not their nationality: it is only used for things that depend on the place (exam dates, later prices and taxes). */
    val countries = listOf(
        "BR" to "Brazil", "PT" to "Portugal", "US" to "United States", "GB" to "United Kingdom", "CA" to "Canada", "AU" to "Australia",
        "IE" to "Ireland", "NZ" to "New Zealand", "ES" to "Spain", "MX" to "Mexico", "AR" to "Argentina", "CO" to "Colombia", "CL" to "Chile",
        "PE" to "Peru", "FR" to "France", "DE" to "Germany", "IT" to "Italy", "NL" to "Netherlands", "PL" to "Poland", "TR" to "Türkiye",
        "SA" to "Saudi Arabia", "AE" to "United Arab Emirates", "EG" to "Egypt", "IN" to "India", "PK" to "Pakistan", "BD" to "Bangladesh",
        "CN" to "China", "JP" to "Japan", "KR" to "South Korea", "VN" to "Vietnam", "ID" to "Indonesia", "PH" to "Philippines", "TH" to "Thailand",
        "RU" to "Russia", "UA" to "Ukraine", "NG" to "Nigeria", "ZA" to "South Africa", "KE" to "Kenya", OTHER_COUNTRY to "Another country",
    ).map { ProfileChoice(it.first, it.second) }

    const val MAX_GOALS = 3
    const val MAX_NAME = 60

    /** Examelon is for learners of 13 and over. The year of birth is enough to tell; the exact date is not asked. */
    const val MINIMUM_AGE = 13
    private const val OLDEST = 100

    fun oldestBirthYear(currentYear: Int) = currentYear - OLDEST
    fun youngestBirthYear(currentYear: Int) = currentYear - MINIMUM_AGE

    /** The name as it will be stored: trimmed, and null when empty. */
    fun cleanName(name: String?): String? = name?.trim()?.takeIf { it.isNotEmpty() }

    /** Why [birthYear] cannot be accepted, in words for the learner, or null. */
    fun birthYearProblem(birthYear: Int?, currentYear: Int): String? = when {
        birthYear == null -> "Enter the year you were born, for example 1998."
        birthYear > youngestBirthYear(currentYear) -> "Examelon is for learners aged $MINIMUM_AGE and over."
        birthYear < oldestBirthYear(currentYear) -> "Enter the year you were born, for example 1998."
        else -> null
    }

    /** Why [request] cannot be saved, in words for the learner, or null when it can. */
    fun problem(request: ProfileRequest, currentYear: Int): String? = when {
        cleanName(request.displayName)?.let { it.length > MAX_NAME || it.any { c -> c.isISOControl() } } == true -> "Your name can have up to $MAX_NAME letters."
        birthYearProblem(request.birthYear, currentYear) != null -> birthYearProblem(request.birthYear, currentYear)
        request.country != null && countries.none { it.code == request.country } -> "Choose your country from the list."
        languages.none { it.code == request.nativeLanguage } -> "Choose your native language."
        request.goals.isEmpty() -> "Choose at least one goal."
        request.goals.size > MAX_GOALS -> "Choose up to $MAX_GOALS goals."
        request.goals.distinct().size != request.goals.size || request.goals.any { g -> goals.none { it.code == g } } -> "Choose your goals from the list."
        exams.none { it.code == request.targetExam } -> "Choose a target exam, or none."
        request.dailyMinutes !in dailyMinutes -> "Choose how long you can practise each day."
        else -> null
    }
}

/** `PUT /v1/me/profile`: what the learner says about themselves. All of it is required; "none" and "unknown" are answers. */
@Serializable
data class ProfileRequest(
    val nativeLanguage: String,
    val goals: List<String>,
    val targetExam: String,
    val dailyMinutes: Int,
    /** What to call the learner. Optional. */
    val displayName: String? = null,
    /** The year of birth, to keep the app to learners of 13 and over. Required. */
    val birthYear: Int = 0,
    /** Where the learner lives, optional. */
    val country: String? = null,
)

/** `GET /v1/me/profile`. [completed] is false until the learner has answered once; the app then asks the questions. */
@Serializable
data class ProfileResponse(
    val completed: Boolean = false,
    val nativeLanguage: String? = null,
    val goals: List<String> = emptyList(),
    val targetExam: String? = null,
    val dailyMinutes: Int? = null,
    val displayName: String? = null,
    val birthYear: Int? = null,
    val country: String? = null,
)
