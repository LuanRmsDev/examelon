package app.examelon.listening

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.examelon.audio.AudioPlayer
import app.examelon.listenrepeat.ApiException
import app.examelon.shared.api.ListeningQuestion
import app.examelon.shared.api.ListeningResult
import app.examelon.shared.api.ListeningTestSummary
import app.examelon.shared.api.QuestionReview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Stage { LOADING, LIST, LIST_FAILED, STARTING, RUNNING, SUBMITTING, RESULT }

/** Drives the listening screens: pick a test, listen and answer, then review. The rules live in [ListeningSession]. */
class ListeningController(
    private val scope: CoroutineScope,
    private val backend: ListeningBackend,
    val player: AudioPlayer,
    /** Exam codes whose tests to list; empty lists every test. */
    private val exams: List<String> = emptyList(),
) {
    var stage by mutableStateOf(Stage.LOADING)
        private set
    var tests by mutableStateOf<List<ListeningTestSummary>>(emptyList())
        private set
    var mode by mutableStateOf(TestMode.PRACTICE)
    var session by mutableStateOf<ListeningSession?>(null)
        private set
    var result by mutableStateOf<ListeningResult?>(null)
        private set
    /** A problem to show (could not load, check or submit). Cleared on the next action. */
    var message by mutableStateOf<String?>(null)
        private set
    /** Practice mode: the review of each question the learner has checked. */
    val feedback = mutableStateMapOf<String, QuestionReview>()
    var checking by mutableStateOf<String?>(null)
        private set
    private var timer: Job? = null
    private var lastStarted: ListeningTestSummary? = null

    fun load() {
        stage = Stage.LOADING
        message = null
        scope.launch {
            try {
                tests = backend.tests(exams).tests
                stage = Stage.LIST
            } catch (e: ApiException) {
                message = e.message
                stage = Stage.LIST_FAILED
            }
        }
    }

    fun start(summary: ListeningTestSummary) {
        lastStarted = summary
        stage = Stage.STARTING
        message = null
        scope.launch {
            try {
                val test = backend.test(summary.id)
                feedback.clear()
                result = null
                session = ListeningSession(test, mode)
                stage = Stage.RUNNING
                if (mode == TestMode.EXAM) startTimer()
            } catch (e: ApiException) {
                message = e.message
                stage = Stage.LIST
            }
        }
    }

    private fun startTimer() {
        timer?.cancel()
        timer = scope.launch {
            while (true) {
                delay(1000)
                val s = session ?: return@launch
                s.tick()
                if (s.expired) {
                    // Time is up: whatever is answered is what counts.
                    player.stop()
                    submit()
                    return@launch
                }
            }
        }
    }

    /** Plays the current recording, or stops it. Each start counts as a play where the exam limits them. */
    fun togglePlay() {
        val s = session ?: return
        if (player.isPlaying) { player.stop(); return }
        if (s.registerPlay(s.part)) player.play(s.part.audioUrl)
    }

    /** Practice mode: score one question now and show the key, the explanation and where the answer is. */
    fun check(q: ListeningQuestion) {
        val s = session ?: return
        if (checking != null || !s.isAnswered(q)) return
        checking = q.id
        message = null
        scope.launch {
            try {
                feedback[q.id] = backend.check(q.id, s.answer(q))
            } catch (e: ApiException) {
                message = e.message
            } finally {
                checking = null
            }
        }
    }

    fun next() { player.stop(); session?.next() }
    fun back() { player.stop(); session?.back() }

    fun submit() {
        val s = session ?: return
        if (stage == Stage.SUBMITTING) return
        timer?.cancel()
        player.stop()
        stage = Stage.SUBMITTING
        message = null
        scope.launch {
            try {
                result = backend.submit(s.test.summary.id, s.submission())
                stage = Stage.RESULT
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                // Keep the answers: the learner can try sending them again.
                message = e.message
                stage = Stage.RUNNING
            }
        }
    }

    fun again() { lastStarted?.let(::start) }

    /** Back to the list of tests. */
    fun leaveTest() {
        timer?.cancel()
        player.stop()
        session = null
        result = null
        feedback.clear()
        stage = Stage.LIST
    }

    fun dispose() {
        timer?.cancel()
        player.stop()
    }
}
