package app.examelon.domain.profile

import app.examelon.shared.api.ProfileOptions
import app.examelon.shared.api.ProfileRequest
import app.examelon.shared.api.ProfileResponse

/** The questions, in the order they are asked. */
enum class OnboardingStep { About, Language, Country, Goals, Exam, Time }

/** The answers while the learner is still choosing. Pure, so the rules are tested without a screen. */
data class OnboardingDraft(
    val displayName: String = "",
    /** What was typed: only digits are kept, at most four. */
    val birthYear: String = "",
    val nativeLanguage: String? = null,
    val country: String? = null,
    val goals: List<String> = emptyList(),
    val targetExam: String? = null,
    val dailyMinutes: Int? = null,
) {
    fun typeName(text: String) = copy(displayName = text.take(ProfileOptions.MAX_NAME))
    fun typeBirthYear(text: String) = copy(birthYear = text.filter { it.isDigit() }.take(4))
    fun chooseLanguage(code: String) = copy(nativeLanguage = code)

    /** Tapping the chosen country again takes it back: the country is optional. */
    fun chooseCountry(code: String) = copy(country = if (country == code) null else code)
    fun chooseExam(code: String) = copy(targetExam = code)
    fun chooseMinutes(minutes: Int) = copy(dailyMinutes = minutes)

    /** Taps a goal on or off. A fourth goal is not added: the learner takes one off first. */
    fun toggleGoal(code: String): OnboardingDraft = when {
        code in goals -> copy(goals = goals - code)
        goals.size >= ProfileOptions.MAX_GOALS -> this
        else -> copy(goals = goals + code)
    }

    /** Why the year typed so far cannot be used, or null. Nothing is said before anything is typed. */
    fun birthYearProblem(currentYear: Int): String? =
        if (birthYear.isEmpty()) null else ProfileOptions.birthYearProblem(birthYear.toIntOrNull(), currentYear)

    fun answered(step: OnboardingStep, currentYear: Int): Boolean = when (step) {
        OnboardingStep.About -> ProfileOptions.birthYearProblem(birthYear.toIntOrNull(), currentYear) == null
        OnboardingStep.Language -> nativeLanguage != null
        OnboardingStep.Country -> true
        OnboardingStep.Goals -> goals.isNotEmpty()
        OnboardingStep.Exam -> targetExam != null
        OnboardingStep.Time -> dailyMinutes != null
    }

    /** What to send, or null while a question is unanswered. */
    fun toRequest(currentYear: Int): ProfileRequest? {
        if (OnboardingStep.entries.any { !answered(it, currentYear) }) return null
        // `answered` has just said these are set; reading them as non-null here keeps the compiler honest instead of `!!`.
        val language = nativeLanguage ?: return null
        val exam = targetExam ?: return null
        val minutes = dailyMinutes ?: return null
        return ProfileRequest(language, goals, exam, minutes, ProfileOptions.cleanName(displayName), birthYear.toInt(), country)
    }

    companion object {
        fun from(profile: ProfileResponse?): OnboardingDraft = if (profile == null || !profile.completed) OnboardingDraft()
        else OnboardingDraft(
            displayName = profile.displayName.orEmpty(), birthYear = profile.birthYear?.toString().orEmpty(), nativeLanguage = profile.nativeLanguage,
            country = profile.country, goals = profile.goals, targetExam = profile.targetExam, dailyMinutes = profile.dailyMinutes,
        )
    }
}

/** How the answers read on the Profile screen. */
fun ProfileResponse.languageLabel(): String? = ProfileOptions.languages.firstOrNull { it.code == nativeLanguage }?.label
fun ProfileResponse.countryLabel(): String? = ProfileOptions.countries.firstOrNull { it.code == country }?.label
fun ProfileResponse.examLabelText(): String? = ProfileOptions.exams.firstOrNull { it.code == targetExam }?.label?.let { if (targetExam == ProfileOptions.NO_EXAM) "None" else it }
fun ProfileResponse.goalsLabel(): String? = goals.mapNotNull { g -> ProfileOptions.goals.firstOrNull { it.code == g }?.label }.takeIf { it.isNotEmpty() }?.joinToString(", ")
fun ProfileResponse.timeLabel(): String? = dailyMinutes?.let { "$it minutes a day" }
