package app.examelon.feature.profile

import app.examelon.core.ApiException
import app.examelon.domain.profile.OnboardingDraft
import app.examelon.domain.profile.ProfileBackend
import app.examelon.domain.profile.countryLabel
import app.examelon.domain.profile.examLabelText
import app.examelon.domain.profile.goalsLabel
import app.examelon.domain.profile.languageLabel
import app.examelon.domain.profile.timeLabel
import app.examelon.shared.api.ProfileOptions
import app.examelon.shared.api.ProfileRequest
import app.examelon.shared.api.ProfileResponse
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain

private val ANSWERS = ProfileRequest("pt", listOf("exam"), "ielts_academic", 20, "Ana", 1998, "BR")

private class FakeBackend(var stored: ProfileResponse = ProfileResponse(), var fails: Boolean = false, var status: Int? = null) : ProfileBackend {
    var saved: ProfileRequest? = null
    override suspend fun profile(): ProfileResponse {
        if (fails) throw ApiException("offline", status)
        return stored
    }

    override suspend fun save(request: ProfileRequest): ProfileResponse {
        if (fails) throw ApiException("Choose your native language.")
        saved = request
        return ProfileResponse(true, request.nativeLanguage, request.goals, request.targetExam, request.dailyMinutes, request.displayName, request.birthYear, request.country)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val backend = FakeBackend()
    private val model = ProfileViewModel(backend)

    @Test
    fun aNewLearnerNeedsTheQuestions() {
        assertNull(model.state.value.profile)
        assertFalse(model.state.value.needsOnboarding)
        model.onIntent(ProfileIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertTrue(model.state.value.needsOnboarding)
    }

    @Test
    fun aFailedLoadSaysWhyAndASessionTheServerRejectsEndsTheSignIn() {
        backend.fails = true
        model.onIntent(ProfileIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertEquals("offline", model.state.value.failure)
        assertFalse(model.state.value.sessionEnded, "an offline phone keeps its sign-in")
        backend.status = 401
        model.onIntent(ProfileIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertTrue(model.state.value.sessionEnded)
        backend.fails = false; backend.status = null
        model.onIntent(ProfileIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertFalse(model.state.value.sessionEnded)
        assertNull(model.state.value.failure)
    }

    @Test
    fun aLearnerWhoAnsweredIsNotAskedAgain() {
        backend.stored = ProfileResponse(true, "pt", listOf("exam"), "none", 10, null, 1990, null)
        model.onIntent(ProfileIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertFalse(model.state.value.needsOnboarding)
    }

    @Test
    fun aFailedFirstLoadAsksForARetryAndDoesNotShowTheQuestions() {
        backend.fails = true
        model.onIntent(ProfileIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertTrue(model.state.value.failed)
        assertFalse(model.state.value.needsOnboarding)
        backend.fails = false
        model.onIntent(ProfileIntent.Load)
        dispatcher.scheduler.runCurrent()
        assertFalse(model.state.value.failed)
        assertTrue(model.state.value.needsOnboarding)
    }

    @Test
    fun savingStoresTheAnswersAndEndsTheQuestions() {
        model.onIntent(ProfileIntent.Load)
        dispatcher.scheduler.runCurrent()
        model.onIntent(ProfileIntent.Save(ANSWERS))
        assertTrue(model.state.value.saving)
        dispatcher.scheduler.runCurrent()
        assertEquals(ANSWERS, backend.saved)
        assertFalse(model.state.value.saving)
        assertFalse(model.state.value.needsOnboarding)
        assertEquals("pt", model.state.value.profile?.nativeLanguage)
    }

    @Test
    fun aFailedSaveKeepsTheQuestionsOpenWithTheReason() {
        model.onIntent(ProfileIntent.Load)
        dispatcher.scheduler.runCurrent()
        backend.fails = true
        model.onIntent(ProfileIntent.Save(ANSWERS))
        dispatcher.scheduler.runCurrent()
        assertEquals("Choose your native language.", model.state.value.saveError)
        assertFalse(model.state.value.saving)
        assertTrue(model.state.value.needsOnboarding)
    }

    @Test
    fun signingOutForgetsTheAnswers() {
        backend.stored = ProfileResponse(true, "pt", listOf("exam"), "none", 10, null, 1990, null)
        model.onIntent(ProfileIntent.Load)
        dispatcher.scheduler.runCurrent()
        model.onIntent(ProfileIntent.Clear)
        assertNull(model.state.value.profile)
    }
}

class OnboardingDraftTest {
    private val year = 2026

    private fun complete() = OnboardingDraft().typeBirthYear("1998").chooseLanguage("pt").toggleGoal("exam").chooseExam("none").chooseMinutes(20)

    @Test
    fun nothingCanBeSentUntilTheRequiredQuestionsAreAnswered() {
        assertNull(OnboardingDraft().toRequest(year))
        assertNull(OnboardingDraft().typeBirthYear("1998").chooseLanguage("pt").toggleGoal("exam").chooseExam("none").toRequest(year))
        assertEquals(ProfileRequest("pt", listOf("exam"), "none", 20, null, 1998, null), complete().toRequest(year))
    }

    @Test
    fun theNameAndTheCountryAreOptional() {
        val sent = complete().typeName("  Ana ").chooseCountry("BR").toRequest(year)!!
        assertEquals("Ana", sent.displayName)
        assertEquals("BR", sent.country)
        assertEquals(null, complete().typeName("   ").toRequest(year)!!.displayName)
        assertEquals(null, complete().chooseCountry("BR").chooseCountry("BR").country)
    }

    @Test
    fun theYearOfBirthKeepsOnlyFourDigitsAndMustMakeThemThirteenOrOlder() {
        assertEquals("1998", OnboardingDraft().typeBirthYear("19a98 77").birthYear)
        assertNull(OnboardingDraft().birthYearProblem(year))
        assertTrue(OnboardingDraft().typeBirthYear("19").birthYearProblem(year) != null)
        assertEquals(null, OnboardingDraft().typeBirthYear("2013").birthYearProblem(year))
        assertEquals("Examelon is for learners aged 13 and over.", OnboardingDraft().typeBirthYear("2014").birthYearProblem(year))
        assertNull(complete().typeBirthYear("2014").toRequest(year))
        assertTrue(OnboardingDraft().typeBirthYear("1850").birthYearProblem(year) != null)
    }

    @Test
    fun aGoalCanBeTakenOffAndTheFourthIsNotAdded() {
        var draft = OnboardingDraft().toggleGoal("exam").toggleGoal("study").toggleGoal("work")
        assertEquals(3, draft.goals.size)
        draft = draft.toggleGoal("job")
        assertEquals(listOf("exam", "study", "work"), draft.goals)
        assertEquals(listOf("study", "work"), draft.toggleGoal("exam").goals)
    }

    @Test
    fun everythingTheScreenOffersIsAnAnswerTheServerAccepts() {
        ProfileOptions.languages.forEach { assertEquals(null, ProfileOptions.problem(complete().chooseLanguage(it.code).toRequest(year)!!, year)) }
        ProfileOptions.exams.forEach { assertEquals(null, ProfileOptions.problem(complete().chooseExam(it.code).toRequest(year)!!, year)) }
        ProfileOptions.countries.forEach { assertEquals(null, ProfileOptions.problem(complete().chooseCountry(it.code).toRequest(year)!!, year)) }
    }

    @Test
    fun theDraftStartsFromWhatWasAnsweredBefore() {
        val draft = OnboardingDraft.from(ProfileResponse(true, "es", listOf("work", "job"), "toefl_ibt", 60, "Luis", 1990, "MX"))
        assertEquals("es", draft.nativeLanguage)
        assertEquals("Luis", draft.displayName)
        assertEquals("1990", draft.birthYear)
        assertEquals("MX", draft.country)
        assertEquals(listOf("work", "job"), draft.goals)
        assertEquals(OnboardingDraft(), OnboardingDraft.from(ProfileResponse()))
    }

    @Test
    fun theProfileRowsReadInWords() {
        val p = ProfileResponse(true, "pt", listOf("exam", "study"), "ielts_academic", 30, "Ana", 1998, "BR")
        assertEquals("Portuguese", p.languageLabel())
        assertEquals("Brazil", p.countryLabel())
        assertEquals("Pass an English exam, Study abroad", p.goalsLabel())
        assertEquals("IELTS Academic", p.examLabelText())
        assertEquals("30 minutes a day", p.timeLabel())
        assertEquals("None", p.copy(targetExam = "none").examLabelText())
        assertNull(p.copy(country = null).countryLabel())
    }
}
