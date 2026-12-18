package app.examelon.feature.exercises

import app.examelon.core.ApiException
import app.examelon.domain.exercises.ExerciseBackend
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseFacets
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ExerciseResult
import app.examelon.shared.api.ExerciseSet
import app.examelon.shared.api.ExerciseSetList
import app.examelon.shared.api.ExerciseSetSummary
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.ExerciseSubmit
import app.examelon.shared.api.FacetCount
import app.examelon.shared.api.ItemReview
import app.examelon.shared.exercise.ExerciseAnswers
import app.examelon.shared.exercise.slotCount
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val choice = ExerciseItem("q1", ExerciseEngine.MULTIPLE_CHOICE, "She ___ to work.", listOf(ChoiceOption("a", "go"), ChoiceOption("b", "goes")))
    private val gap = ExerciseItem("q2", ExerciseEngine.FILL_BLANKS, "They ___ finished.")
    private val order = ExerciseItem("q3", ExerciseEngine.ORDERING, "Put in order.", listOf(ChoiceOption("p1", "I"), ChoiceOption("p2", "like"), ChoiceOption("p3", "tea")))
    private val multi = ExerciseItem("q4", ExerciseEngine.MULTIPLE_CHOICE, "Pick two.", listOf(ChoiceOption("a", "x"), ChoiceOption("b", "y"), ChoiceOption("c", "z")), selectCount = 2)

    private fun summary(id: String, topic: String = "tenses") = ExerciseSetSummary(id, ExerciseSkill.GRAMMAR, "Set $id", topic, "B1", listOf("toeic_lr"), 3)

    private class FakeBackend(val sets: List<ExerciseSetSummary>, val full: ExerciseSet) : ExerciseBackend {
        var setsFail = false
        var facetsFail = false
        var submitFail: String? = null
        val requests = mutableListOf<Triple<String?, Long?, Int>>()
        var submitted: ExerciseSubmit? = null
        override suspend fun facets(skill: ExerciseSkill) = if (facetsFail) throw ApiException("no facets") else ExerciseFacets(
            topics = listOf(FacetCount("tenses", 2), FacetCount("articles", 1)), levels = listOf(FacetCount("B1", 3)), exams = emptyList(), sets = sets.size, items = 9,
        )
        override suspend fun sets(skill: ExerciseSkill, topic: String?, level: String?, seed: Long?, offset: Int, limit: Int): ExerciseSetList {
            requests += Triple(topic, seed, offset)
            if (setsFail) throw ApiException("offline")
            val all = sets.filter { topic == null || it.topic == topic }
            return ExerciseSetList(all.drop(offset).take(limit), all.size, seed ?: 5, (offset + limit).takeIf { it < all.size })
        }
        override suspend fun set(id: String) = full
        override suspend fun submit(setId: String, request: ExerciseSubmit): ExerciseResult {
            submitFail?.let { throw ApiException(it) }
            submitted = request
            return ExerciseResult("att", setId, 2.0, 3.0, 67, full.items.map { ItemReview(it.id, 1.0, 1.0, true, emptyList(), AnswerKey(), "because") })
        }
    }

    /** Opens the screen and, unless [topic] is null, chooses that task type. */
    private fun TestScope.vm(
        backend: FakeBackend = FakeBackend(listOf(summary("s1"), summary("s2", "articles"), summary("s3")), ExerciseSet(summary("s1"), items = listOf(choice, gap, order, multi))),
        page: Int = 10,
        topic: String? = "tenses",
    ) = ExerciseViewModel(ExerciseSkill.GRAMMAR, backend, pageSize = page, now = { 0L }).also {
        it.onIntent(ExerciseIntent.Open); runCurrent()
        if (topic != null) { it.onIntent(ExerciseIntent.SetTopic(topic)); runCurrent() }
    }


    @Test
    fun opensWithTheTaskTypesAndLoadsNoSetsUntilOneIsChosen() = runTest(dispatcher) {
        val backend = FakeBackend(listOf(summary("s1"), summary("s2", "articles"), summary("s3")), ExerciseSet(summary("s1"), items = listOf(choice)))
        val vm = vm(backend, topic = null)
        assertEquals(ExerciseStep.CHOOSE, vm.state.value.step)
        assertNotNull(vm.state.value.facets)
        assertTrue(vm.state.value.sets.isEmpty())
        assertTrue(backend.requests.isEmpty(), "no sets are asked for before a task type is chosen")
    }

    @Test
    fun choosingATaskTypeLoadsItsSetsAndBackReturnsToTheTypes() = runTest(dispatcher) {
        val vm = vm()
        assertEquals(listOf("s1", "s3"), vm.state.value.sets.map { it.id })
        assertEquals(2, vm.state.value.total)
        assertTrue(!vm.state.value.canLoadMore)
        vm.onIntent(ExerciseIntent.SetTopic(null)); runCurrent()
        assertNull(vm.state.value.topic)
        assertTrue(vm.state.value.sets.isEmpty())
    }

    @Test
    fun failedTaskTypesShowTheMessageAndRetryWorks() = runTest(dispatcher) {
        val backend = FakeBackend(listOf(summary("s1")), ExerciseSet(summary("s1"), items = listOf(choice))).also { it.facetsFail = true }
        val vm = vm(backend, topic = null)
        assertEquals("no facets", vm.state.value.message)
        assertNull(vm.state.value.facets)
        backend.facetsFail = false
        vm.onIntent(ExerciseIntent.Reload); runCurrent()
        assertNull(vm.state.value.message)
        assertNotNull(vm.state.value.facets)
    }

    @Test
    fun openingAgainDoesNotRestartASession() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(ExerciseIntent.StartSet("s1")); runCurrent()
        vm.onIntent(ExerciseIntent.Open); runCurrent()
        assertEquals(ExerciseStep.PLAYING, vm.state.value.step)
    }

    @Test
    fun pagesThroughTheSetsWithTheSameSeed() = runTest(dispatcher) {
        val backend = FakeBackend(listOf(summary("s1"), summary("s2"), summary("s3")), ExerciseSet(summary("s1"), items = listOf(choice)))
        val vm = vm(backend, page = 2)
        assertTrue(vm.state.value.canLoadMore)
        vm.onIntent(ExerciseIntent.LoadMore); runCurrent()
        assertEquals(3, vm.state.value.sets.size)
        assertTrue(!vm.state.value.canLoadMore)
        assertEquals(listOf(null, 5L), backend.requests.map { it.second }, "the second page continues the first page's order")
        assertEquals(listOf(0, 2), backend.requests.map { it.third })
    }

    @Test
    fun aFilterStartsAFreshListAndOrder() = runTest(dispatcher) {
        val backend = FakeBackend(listOf(summary("s1"), summary("s2", "articles")), ExerciseSet(summary("s1"), items = listOf(choice)))
        val vm = vm(backend)
        vm.onIntent(ExerciseIntent.SetTopic("articles")); runCurrent()
        assertEquals(listOf("s2"), vm.state.value.sets.map { it.id })
        assertEquals("articles", vm.state.value.topic)
        assertNull(backend.requests.last().second, "a new filter asks for a new random order")
    }

    @Test
    fun aFailedListShowsTheMessageAndRetryWorks() = runTest(dispatcher) {
        val backend = FakeBackend(listOf(summary("s1")), ExerciseSet(summary("s1"), items = listOf(choice))).also { it.setsFail = true }
        val vm = vm(backend)
        assertEquals("offline", vm.state.value.message)
        backend.setsFail = false
        vm.onIntent(ExerciseIntent.Reload); runCurrent()
        assertNull(vm.state.value.message)
        assertEquals(1, vm.state.value.sets.size)
    }

    @Test
    fun answeringBuildsEachKindOfAnswer() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(ExerciseIntent.StartSet("s1")); runCurrent()
        vm.onIntent(ExerciseIntent.Choose(choice, "a"))
        vm.onIntent(ExerciseIntent.Choose(choice, "b"))
        vm.onIntent(ExerciseIntent.SetSlot(gap, 0, "have"))
        vm.onIntent(ExerciseIntent.AddPiece(order, "p2"))
        vm.onIntent(ExerciseIntent.AddPiece(order, "p1"))
        vm.onIntent(ExerciseIntent.RemovePiece(order, "p2"))
        vm.onIntent(ExerciseIntent.Choose(multi, "a"))
        vm.onIntent(ExerciseIntent.Choose(multi, "b"))
        vm.onIntent(ExerciseIntent.Choose(multi, "c"))
        val a = vm.state.value.answers
        assertEquals(listOf("b"), a["q1"], "one choice replaces the last")
        assertEquals(listOf("have"), a["q2"])
        assertEquals(listOf("p1"), a["q3"])
        assertEquals(listOf("a", "b"), a["q4"], "a third pick is ignored when two are asked")
    }

    @Test
    fun movesBetweenItemsWithinTheSet() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(ExerciseIntent.StartSet("s1")); runCurrent()
        vm.onIntent(ExerciseIntent.Previous)
        assertEquals(0, vm.state.value.index)
        repeat(10) { vm.onIntent(ExerciseIntent.Next) }
        assertEquals(3, vm.state.value.index)
        assertTrue(vm.state.value.isLast)
    }

    @Test
    fun submitSendsOnlyAnsweredItemsAndShowsTheResult() = runTest(dispatcher) {
        val backend = FakeBackend(listOf(summary("s1")), ExerciseSet(summary("s1"), items = listOf(choice, gap, order)))
        val vm = vm(backend)
        vm.onIntent(ExerciseIntent.StartSet("s1")); runCurrent()
        vm.onIntent(ExerciseIntent.Choose(choice, "b"))
        vm.onIntent(ExerciseIntent.SetSlot(gap, 0, "  "))
        vm.onIntent(ExerciseIntent.AddPiece(order, "p1"))
        vm.onIntent(ExerciseIntent.Submit); runCurrent()
        assertEquals(ExerciseStep.RESULT, vm.state.value.step)
        assertEquals(67, vm.state.value.result?.percent)
        assertEquals(listOf("q1"), backend.submitted?.answers?.map { it.questionId }, "a blank gap and an unfinished order are not sent")
        assertEquals("practice", backend.submitted?.mode)
    }

    @Test
    fun aFailedSubmitKeepsTheAnswersSoTheyCanBeSentAgain() = runTest(dispatcher) {
        val backend = FakeBackend(listOf(summary("s1")), ExerciseSet(summary("s1"), items = listOf(choice))).also { it.submitFail = "offline" }
        val vm = vm(backend)
        vm.onIntent(ExerciseIntent.StartSet("s1")); runCurrent()
        vm.onIntent(ExerciseIntent.Choose(choice, "b"))
        vm.onIntent(ExerciseIntent.Submit); runCurrent()
        assertEquals(ExerciseStep.SUBMIT_FAILED, vm.state.value.step)
        assertEquals("offline", vm.state.value.message)
        assertEquals(listOf("b"), vm.state.value.answers["q1"])
        backend.submitFail = null
        vm.onIntent(ExerciseIntent.Reload); runCurrent() // "Try again" on the error screen
        assertEquals(ExerciseStep.RESULT, vm.state.value.step)
    }

    @Test
    fun afterAFailedSubmitTheLearnerCanGoBackToTheQuestionsWithTheAnswersKept() = runTest(dispatcher) {
        val backend = FakeBackend(listOf(summary("s1")), ExerciseSet(summary("s1"), items = listOf(choice))).also { it.submitFail = "offline" }
        val vm = vm(backend)
        vm.onIntent(ExerciseIntent.StartSet("s1")); runCurrent()
        vm.onIntent(ExerciseIntent.Choose(choice, "b"))
        vm.onIntent(ExerciseIntent.Submit); runCurrent()
        vm.onIntent(ExerciseIntent.KeepEditing)
        assertEquals(ExerciseStep.PLAYING, vm.state.value.step)
        assertEquals(listOf("b"), vm.state.value.answers["q1"])
        assertNull(vm.state.value.message)
    }

    @Test
    fun backToTheListClearsTheSession() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(ExerciseIntent.StartSet("s1")); runCurrent()
        vm.onIntent(ExerciseIntent.Choose(choice, "b"))
        vm.onIntent(ExerciseIntent.BackToList)
        val s = vm.state.value
        assertEquals(ExerciseStep.CHOOSE, s.step)
        assertNull(s.set)
        assertTrue(s.answers.isEmpty())
        assertEquals(2, s.sets.size, "the list is still there")
    }

    @Test
    fun answerRulesForGapsAndDescriptions() {
        assertEquals(1, gap.slotCount)
        val two = ExerciseItem("x", ExerciseEngine.FILL_BLANKS, "A ___ and a ___.")
        assertEquals(2, two.slotCount)
        assertEquals(listOf("one", ""), ExerciseAnswers.setSlot(two, emptyList(), 0, "one"))
        assertEquals("I like tea", ExerciseAnswers.describe(order, listOf("p1", "p2", "p3")))
        assertEquals("goes", ExerciseAnswers.describeKey(choice, AnswerKey(correct = listOf("b"))))
        assertEquals("have", ExerciseAnswers.describeKey(gap, AnswerKey(slots = listOf(listOf("have", "'ve")))))
        assertTrue(!ExerciseAnswers.answered(order, listOf("p1")))
        assertTrue(ExerciseAnswers.answered(order, listOf("p1", "p2", "p3")))
    }
}
