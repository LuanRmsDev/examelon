package app.examelon.server.domain.mock

import app.examelon.server.core.InvalidInput
import app.examelon.server.core.NotFound
import app.examelon.server.core.ServerProblem
import app.examelon.server.core.Unavailable
import app.examelon.server.domain.exercises.ExerciseRepository
import app.examelon.server.domain.exercises.ExerciseService
import app.examelon.server.domain.exercises.ItemFields
import app.examelon.server.domain.exercises.SetRow
import app.examelon.server.domain.exercises.StoredSet
import app.examelon.server.domain.limits.Metrics
import app.examelon.server.domain.limits.UsageService
import app.examelon.server.domain.listening.ListeningRepository
import app.examelon.server.domain.listening.StoredPassage
import app.examelon.server.domain.listenrepeat.ClipCatalog
import app.examelon.server.domain.listenrepeat.ListenRepeatService
import app.examelon.server.domain.listenrepeat.WavAudio
import app.examelon.server.domain.placement.IssuedPart
import app.examelon.server.domain.placement.SpokenAttempt
import app.examelon.server.domain.plan.PlanService
import app.examelon.server.domain.results.ResultsService
import app.examelon.server.domain.speaking.SpeakingService
import app.examelon.shared.api.ExerciseEngine
import app.examelon.shared.api.ExerciseItem
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.MockExam
import app.examelon.shared.api.MockCheck
import app.examelon.shared.api.MockChecked
import app.examelon.shared.api.MockExamList
import app.examelon.shared.api.MockResult
import app.examelon.shared.api.MockSectionInfo
import app.examelon.shared.api.MockSectionStart
import app.examelon.shared.api.MockSession
import app.examelon.shared.api.MockSpeakingItem
import app.examelon.shared.api.MockSubmit
import app.examelon.shared.api.MockSubmitted
import app.examelon.shared.api.PlacementPart
import app.examelon.shared.api.PlacementSpeakingAck
import app.examelon.shared.api.Rating
import app.examelon.shared.api.ReviewQuestion
import app.examelon.shared.api.SpeakingReview
import app.examelon.shared.api.SpeakingTask
import app.examelon.shared.api.TestKinds
import app.examelon.shared.exam.ExamProfile
import app.examelon.shared.exam.ExamSection
import app.examelon.shared.exam.ExamTask
import app.examelon.shared.level.Cefr
import app.examelon.shared.level.Evidence
import app.examelon.shared.level.SkillEstimate
import app.examelon.shared.scoring.FluencyScoring
import app.examelon.shared.scoring.PronunciationScoring
import app.examelon.shared.scoring.SpeechTiming
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.UUID
import kotlin.math.ceil
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Mock tests: a whole exam taken the way the exam is taken (`docs/15-mock-tests-plan.md`). The exam is data ([ExamProfile]); this
 * service builds it from published content, section by section, and keeps the clock: a section's questions are handed out when
 * the learner starts it, it ends at the time the exam gives it, and answers that arrive after it are not counted. An adaptive
 * section (such as TOEFL Reading and Listening) is two stages, the second one easier or harder by how the first went. Everything is scored
 * on the server by the same scorers as practice, the level comes from [ResultsService] (the one place a level is set), and the
 * exam's own scale is shown as an **estimate** with a range. Answers, texts and recordings are not kept; the review the learner can
 * look at afterwards is, as for the placement test.
 *
 * A mock test counts as the day's test for a free learner from the moment it starts. An exam is offered only when its content can
 * fill every task of its real format; [allowPartial] (for development) builds it from whatever exists.
 */
class MockTestService(
    private val exerciseRepository: ExerciseRepository,
    private val exercises: ExerciseService,
    definitions: List<MockExamDefinition>,
    private val repository: MockRepository,
    private val results: ResultsService,
    private val plans: PlanService,
    private val usage: UsageService?,
    private val clock: Clock = Clock.systemUTC(),
    private val random: Random = Random.Default,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val clips: ClipCatalog? = null,
    private val speech: ListenRepeatService? = null,
    private val speaking: SpeakingService? = null,
    private val allowPartial: Boolean = false,
    /** The long recordings (conversations, talks) of the listening feature, and where their audio is served from. */
    private val listening: ListeningRepository? = null,
    cdnBaseUrl: String? = null,
) {
    private val audioBase = cdnBaseUrl?.trimEnd('/')
    private val byCode = definitions.associateBy { it.profile.code }
    /** The topics of the listening recordings any exam draws from, so only those recordings are offered as rows. */
    private val listeningTopics = definitions.flatMap { it.sources.values }.filter { ExerciseSkill.LISTEN_WRITE in it.skills }.flatMap { it.topics }.toSet()

    /** The exams on offer, each with what is missing when it cannot be built yet. */
    suspend fun exams(): MockExamList {
        val rows = allRows()
        return MockExamList(byCode.values.map { d ->
            val p = d.profile
            val missing = missing(d, rows)
            MockExam(p.code, p.title, p.totalSeconds, p.sections.map(::info), available = missing.isEmpty() || allowPartial,
                note = if (missing.isEmpty()) null else "Not available yet: it still needs content for ${missing.joinToString(", ")}.",
                differences = d.differences)
        })
    }

    suspend fun start(userId: String, examCode: String): MockSession {
        val def = byCode[examCode] ?: throw NotFound("There is no mock test for that exam.")
        val profile = def.profile
        val rows = allRows()
        if (missing(def, rows).isNotEmpty() && !allowPartial) throw Unavailable("This mock test is not ready yet.")
        // Counted when it starts, like the placement test; nothing is built until each section is started, so nothing can fail after this.
        usage?.consume(userId, Metrics.TEST)
        val now = clock.instant()
        repository.purgeBefore(now.minus(KEEP))
        val id = newId()
        repository.create(StoredMock(id, userId, profile.code, now, MockState(profile.sections.map { SectionState() })))
        return MockSession(id, profile.code, profile.title, profile.sections.map(::info), now.plus(openFor(profile)).toString())
    }

    /** Starts section [index] (or hands out the stage in progress again, so an app that lost its place can resume), and starts its clock. */
    suspend fun startSection(userId: String, id: String, index: Int): MockSectionStart {
        val mock = openMock(userId, id)
        val def = byCode.getValue(mock.exam)
        val profile = def.profile
        val section = profile.sections.getOrNull(index) ?: throw NotFound("There is no such section.")
        val now = clock.instant()
        var state = mock.state.sections[index]
        if (state.done) throw InvalidInput("This section is finished.")
        if (state.stage == 0) {
            // Sections go in the exam's order: each earlier one must be finished or out of time.
            if ((0 until index).any { !finishedOrExpired(mock.state.sections[it], now) }) throw InvalidInput("Finish the earlier sections first.")
            val endsAt = now.plusSeconds(section.seconds.toLong())
            state = if (section.skill == "speaking") state.copy(stage = 1, startedAt = now.toString(), endsAt = endsAt.toString(), speaking = buildSpeaking(def, section))
            else buildStage(def, section, 1, 0.0, state.copy(stage = 1, startedAt = now.toString(), endsAt = endsAt.toString()))
            save(mock, index, state)
        } else if (now.isAfter(Instant.parse(state.endsAt) + GRACE)) {
            save(mock, index, state.copy(done = true))
            throw InvalidInput("The time for this section is over.")
        }
        return handOut(def, section, index, state)
    }

    /**
     * The answers of the stage in progress. Late answers (after the section's time and a short grace) are ignored and the section
     * ends. An adaptive section's first stage returns the second; otherwise the section is done and the answer is empty.
     */
    suspend fun submit(userId: String, id: String, index: Int, request: MockSubmit): MockSubmitted {
        val mock = openMock(userId, id)
        val def = byCode.getValue(mock.exam)
        val profile = def.profile
        val section = profile.sections.getOrNull(index) ?: throw NotFound("There is no such section.")
        val state = mock.state.sections[index]
        if (state.stage == 0 || state.done) throw InvalidInput("This section is not open.")
        val late = clock.instant().isAfter(Instant.parse(state.endsAt) + GRACE)
        if (late || section.skill == "speaking") {
            save(mock, index, state.copy(done = true))
            return MockSubmitted(null)
        }
        val given = HashMap<Pair<Int, String>, List<String>>()
        for (a in request.answers) {
            val part = state.parts.getOrNull(a.part)
            if (part == null || a.itemId !in part.itemIds || given.put(a.part to a.itemId, a.answer) != null) {
                throw InvalidInput("Answers must be unique, for the questions of this stage")
            }
            if (a.answer.size > MAX_SLOTS || a.answer.any { it.length > MAX_ANSWER }) throw InvalidInput("An answer is too long")
        }
        val scored = ArrayList<ScoredItem>()
        val review = ArrayList<ReviewQuestion>()
        val sets = loadSets(state.parts.map { it.setId }).associateBy { it.id }
        val recs = recordings(state.parts.map { it.setId })
        state.parts.forEachIndexed { pi, part ->
            val stored = sets[part.setId] ?: throw ServerProblem("This test could not be scored. Try again later.")
            val task = taskOf(section, part)
            for (itemId in part.itemIds) {
                val item = stored.items.firstOrNull { it.id == itemId } ?: throw ServerProblem("This test could not be scored. Try again later.")
                // A choice marked as the learner went stays as it was marked, whatever the final send says.
                val r = exercises.scoreItem(item, state.checked[answerKey(pi, itemId)] ?: given[pi to itemId].orEmpty(), task?.let(::wordsOf))
                val skill = if (item.engine == ExerciseEngine.WRITTEN_RESPONSE) task?.writtenSkill ?: section.skill else section.skill
                scored += ScoredItem(skill, part.level, r.earned, r.max)
                task?.alsoCounts?.takeIf { it != skill }?.let { scored += ScoredItem(it, part.level, r.earned, r.max, extra = true) }
                review += ReviewQuestion(section.skill, part.level, stored.instructions, stored.passage ?: transcriptOf(recs[part.setId]), item = withWords(exercises.shown(item), task), review = r, earned = r.earned, max = r.max)
            }
        }
        val all = state.scored + scored
        if (section.adaptive && state.stage == 1) {
            val accuracy = scored.sumOf { it.earned } / scored.sumOf { it.max }.coerceAtLeast(1e-9)
            val next = buildStage(def, section, 2, accuracy, state.copy(stage = 2, scored = all, review = state.review + review, firstStage = accuracy, checked = emptyMap()))
            save(mock, index, next)
            return MockSubmitted(handOut(def, section, index, next))
        }
        save(mock, index, state.copy(scored = all, review = state.review + review, done = true))
        return MockSubmitted(null)
    }

    /**
     * Marks one choice of a block that is marked as it goes (choosing replies in a conversation): the learner hears whether it was right and which
     * line was, as in the exam, and the choice is fixed. Asking again for the same question gives the first answer's result.
     */
    fun check(userId: String, id: String, index: Int, request: MockCheck): MockChecked {
        val mock = openMock(userId, id)
        val section = byCode.getValue(mock.exam).profile.sections.getOrNull(index) ?: throw NotFound("There is no such section.")
        val state = mock.state.sections[index]
        if (state.stage == 0 || state.done || clock.instant().isAfter(Instant.parse(state.endsAt) + GRACE)) throw InvalidInput("This section is not open.")
        val part = state.parts.getOrNull(request.part)
        if (part == null || request.itemId !in part.itemIds || taskOf(section, part)?.feedback != true) throw InvalidInput("This question is not marked as it goes.")
        if (request.answer.size > MAX_SLOTS || request.answer.any { it.length > MAX_ANSWER }) throw InvalidInput("An answer is too long")
        val item = loadSet(part.setId)?.items?.firstOrNull { it.id == request.itemId } ?: throw ServerProblem("This question could not be marked. Try again later.")
        if (item.engine != ExerciseEngine.MULTIPLE_CHOICE && item.engine != ExerciseEngine.TRUE_FALSE_NG) throw InvalidInput("Only a choice is marked as it goes.")
        val key = answerKey(request.part, request.itemId)
        val answer = state.checked[key] ?: request.answer
        if (key !in state.checked) save(mock, index, state.copy(checked = state.checked + (key to answer)))
        val r = exercises.scoreItem(item, answer)
        return MockChecked(r.earned >= r.max && r.max > 0, item.key.correct)
    }

    /** Scores the recording of speaking question [index]: a sentence to repeat, or an interview answer. Kept with the test, not scored aloud. */
    suspend fun speak(userId: String, id: String, index: Int, wav: ByteArray): PlacementSpeakingAck {
        val mock = openMock(userId, id)
        val def = byCode.getValue(mock.exam)
        val profile = def.profile
        val s = profile.sections.indexOfFirst { it.skill == "speaking" }
        if (s < 0) throw NotFound("This test has no speaking section.")
        val state = mock.state.sections[s]
        if (state.stage == 0 || state.done || clock.instant().isAfter(Instant.parse(state.endsAt) + GRACE)) throw InvalidInput("The speaking section is not open.")
        val slot = state.speaking.getOrNull(index) ?: throw NotFound("There is no such speaking question.")
        if (slot.result != null) throw InvalidInput("This speaking question was already answered")
        // What was read or answered, kept with the answer for the review (a question to answer, a text to read aloud).
        val promptText = if (slot.kind == INTERVIEW) speaking?.promptsByIds(listOf(slot.ref))?.firstOrNull()?.text else null
        val json = when {
            slot.kind == REPEAT -> {
                val speech = speech ?: throw NotFound("This test has no speaking questions.")
                val attempt = speech.attempt(slot.ref, wav)
                Json.encodeToString(SpokenAttempt.serializer(), measure(attempt, wav, clips?.get(slot.ref)?.durationMs ?: 0))
            }
            slot.kind == PHOTO || slot.kind == LISTEN || slot.task != null -> {
                val service = speaking ?: throw NotFound("This test has no speaking questions.")
                val task = slot.task?.let { SpeakingTask.fromWire(it) } ?: SpeakingTask.SPEAK_TOPIC
                // A recording's or a picture's answer is marked against what was written with it: the accepted answers, or the key points.
                val answers = if (slot.kind == LISTEN || slot.kind == PHOTO) listening?.questionsOf(listOf(slot.ref))?.minByOrNull { it.order }?.key?.correct.orEmpty() else emptyList()
                val feedback = service.examAttempt(slot.ref.takeIf { slot.kind == INTERVIEW }, task, slot.seconds.coerceAtLeast(1), wav, answers)
                val content = feedback.criteria.firstOrNull { it.key == "content" || it.key == "accuracy" }?.score
                Json.encodeToString(InterviewAnswer.serializer(), InterviewAnswer(feedback.overall, feedback.transcript, feedback.criteria.map { "${it.label}: ${it.note}" }, content, promptText))
            }
            else -> {
                val feedback = (speaking ?: throw NotFound("This test has no speaking questions.")).attempt(mock.userId, slot.ref, wav)
                Json.encodeToString(InterviewAnswer.serializer(), InterviewAnswer(feedback.overall, feedback.transcript, feedback.criteria.map { "${it.label}: ${it.note}" }, prompt = promptText))
            }
        }
        val fresh = repository.open(userId, id, clock.instant().minus(openFor(profile)))?.state?.sections?.get(s) ?: throw NotFound("This test is no longer open.")
        val updated = fresh.speaking.toMutableList()
        if (updated[index].result != null) throw InvalidInput("This speaking question was already answered")
        updated[index] = updated[index].withResult(json)
        repository.save(userId, id, MockState(mock.state.sections.toMutableList().also { it[s] = fresh.copy(speaking = updated) }))
        return PlacementSpeakingAck(index)
    }

    /** Ends the test: scores what was done, sets the level, keeps the review, and gives the result on the exam's scale. Once per test. */
    fun finish(userId: String, id: String): MockResult {
        val mock = openMock(userId, id)
        val def = byCode.getValue(mock.exam)
        val profile = def.profile
        val evidence = HashMap<String, MutableList<Evidence>>()
        val review = ArrayList<ReviewQuestion>()
        var answered = 0
        var total = 0
        profile.sections.forEachIndexed { i, section ->
            val state = mock.state.sections[i]
            for (item in state.scored) {
                val level = Cefr.fromCode(item.level) ?: continue
                evidence.getOrPut(item.skill) { ArrayList() } += Evidence(level, item.earned, item.max)
                if (item.extra) continue
                total++
                if (item.earned > 0) answered++
            }
            review += state.review
            if (section.skill == "speaking") {
                val recorded = state.speaking.any { it.result != null }
                for (slot in state.speaking) {
                    val level = Cefr.fromCode(slot.level) ?: continue
                    total++
                    if (slot.result != null) answered++
                    review += speakingReview(slot, slot.type?.let { t -> section.tasks.firstOrNull { it.type == t } }?.label)
                    if (!recorded) continue
                    // An integrated question also counts toward its second skill, by how well its content came through.
                    val also = slot.type?.let { t -> section.tasks.firstOrNull { it.type == t } }?.alsoCounts
                    if (slot.kind == REPEAT) {
                        val spoken = slot.result?.let { Json.decodeFromString(SpokenAttempt.serializer(), it) }
                        evidence.getOrPut("pronunciation") { ArrayList() } += Evidence(level, (spoken?.pronunciation ?: 0) / 100.0, 1.0)
                        evidence.getOrPut("fluency") { ArrayList() } += Evidence(level, (spoken?.fluency ?: 0) / 100.0, 1.0)
                        also?.let { evidence.getOrPut(it) { ArrayList() } += Evidence(level, (spoken?.attempt?.score ?: 0) / 100.0, 1.0) }
                    } else {
                        val said = slot.result?.let { Json.decodeFromString(InterviewAnswer.serializer(), it) }
                        evidence.getOrPut("speaking") { ArrayList() } += Evidence(level, (said?.score ?: 0) / 100.0, 1.0)
                        also?.let { evidence.getOrPut(it) { ArrayList() } += Evidence(level, (said?.content ?: said?.score ?: 0) / 100.0, 1.0) }
                    }
                }
            }
        }
        if (!repository.claim(userId, id, clock.instant())) throw NotFound("This test is no longer open.")
        val seconds = Duration.between(mock.createdAt, clock.instant()).seconds.toInt().coerceIn(0, MAX_DURATION_SEC)
        val result = results.record(userId, TestKinds.MOCK, evidence, seconds, exam = profile.code, examScore = { def.report(it).overall?.best }) ?: throw InvalidInput("Answer at least one question before finishing the test.")
        val kept = try { results.saveReview(userId, result.id, review); true } catch (e: Exception) { false }
        val estimates = result.skills.associate { it.skill to SkillEstimate(it.score, Cefr.fromCode(it.cefr) ?: Cefr.from(it.score)) }
        val report = def.report(estimates)
        return MockResult(
            result = result.copy(hasReview = kept), exam = profile.code, scale = report.scale, overall = report.overall, sections = report.sections,
            answered = answered, total = total, notes = report.notes,
        )
    }

    // ---- building

        private fun usable(r: SetRow, source: TaskSource) =
        r.skill in source.skills && r.topic in source.topics && (source.taggedFor == null || source.taggedFor in r.exams)

    /** The task types of [profile] that the published content cannot fill, by the exam's own name. Empty when the test can be built to the real format. */
    private suspend fun missing(def: MockExamDefinition, rows: List<SetRow>): List<String> = buildList {
        for (section in def.profile.sections) for (task in section.tasks) {
            val enough = when (task.type) {
                "listen_repeat" -> speech?.canListen == true && (clips?.clips?.size ?: 0) >= task.items
                "speak_interview" -> speaking != null && speaking.prompts(SpeakingTask.INTERVIEW.wire, 200, 0, 0).total >= task.items
                else -> when {
                    task.listenFirst -> spoken(def, task).size >= task.items
                    task.photo -> photos(def, task).size >= task.items
                    task.speakingTask != null -> examPrompts(def, task).size >= task.items
                    else -> def.sources[task.type]?.let { s -> rows.filter { usable(it, s) }.sumOf { it.itemCount } >= task.items } == true
                }
            }
            if (!enough) add(task.label)
        }
    }

    /** Hands out stage [stage] of [section]: the questions of each task, from sets of the levels the stage calls for. */
    private fun buildStage(def: MockExamDefinition, section: ExamSection, stage: Int, firstStage: Double, base: SectionState): SectionState {
        val levels = when {
            !section.adaptive -> LADDER
            stage == 1 -> MIDDLE
            firstStage >= HARD_AT -> HARD
            firstStage <= EASY_AT -> EASY
            else -> MIDDLE
        }
        val rows = allRows()
        val used = HashSet<String>()
        val parts = ArrayList<IssuedPart>()
        for (task in section.tasks) {
            val source = def.sources[task.type] ?: continue
            val share = if (!section.adaptive) task.items else if (stage == 1) ceil(task.items / 2.0).toInt() else task.items - ceil(task.items / 2.0).toInt()
            for ((set, items) in pick(rows, source, share, levels, used)) {
                parts += IssuedPart(section.skill, set.level, set.id, items.map { it.id }, task.type)
            }
        }
        if (parts.isEmpty()) throw ServerProblem("This section could not be built. Try again later.")
        return base.copy(parts = parts, firstStage = if (stage == 1) null else firstStage)
    }

    private fun pick(rows: List<SetRow>, source: TaskSource, share: Int, levels: List<String>, used: MutableSet<String>): List<Pair<StoredSet, List<ItemFields>>> {
        val byLevel = levels.associateWith { l -> rows.filter { it.level == l && usable(it, source) && it.id !in used }.shuffled(random).toMutableList() }
        val chosen = ArrayList<SetRow>()
        var have = 0
        var i = 0
        while (have < share && byLevel.values.any { it.isNotEmpty() }) {
            val row = byLevel.getValue(levels[i++ % levels.size]).removeFirstOrNull() ?: continue
            chosen += row
            have += row.itemCount
        }
        // A level's sets can run out (the second stage of an adaptive section draws from two levels): top up from any other level.
        if (have < share) {
            for (row in rows.filter { usable(it, source) && it.id !in used && chosen.none { c -> c.id == it.id } }.shuffled(random)) {
                if (have >= share) break
                chosen += row
                have += row.itemCount
            }
        }
        used += chosen.map { it.id }
        var left = share
        val out = ArrayList<Pair<StoredSet, List<ItemFields>>>()
        fun take(sets: List<StoredSet>) {
            for (set in sets.filter { it.status == "published" }) {
                if (left <= 0) break
                val items = set.items.filter { source.engines == null || it.engine in source.engines }.take(left)
                if (items.isNotEmpty()) { out += set to items; left -= items.size }
            }
        }
        take(loadSets(chosen.map { it.id }))
        // A source that keeps only some of a set's items (one engine) can come up short of what the row counts promised: read on from the other sets.
        if (left > 0 && source.engines != null) {
            val more = rows.filter { usable(it, source) && it.id !in used }.shuffled(random)
            for (batch in more.chunked(5)) {
                if (left <= 0) break
                used += batch.map { it.id }
                take(loadSets(batch.map { it.id }))
            }
        }
        return out
    }

    private suspend fun buildSpeaking(def: MockExamDefinition, section: ExamSection): List<SpeakSlot> {
        val slots = ArrayList<SpeakSlot>()
        for (task in section.tasks) when {
            task.listenFirst -> {
                val pool = spoken(def, task).shuffled(random)
                for (n in 0 until task.items) {
                    val recording = pool.getOrNull(n) ?: continue
                    slots += SpeakSlot(LISTEN, recording.id, recording.cefrLevel, seconds = speakSeconds(task), prepSeconds = task.prepSeconds, task = task.speakingTask, type = task.type)
                }
            }
            task.photo -> {
                val pool = photos(def, task).shuffled(random)
                for (n in 0 until task.items) {
                    val photo = pool.getOrNull(n) ?: continue
                    slots += SpeakSlot(PHOTO, photo.id, photo.cefrLevel, seconds = speakSeconds(task), prepSeconds = task.prepSeconds, task = task.speakingTask, type = task.type)
                }
            }
            task.speakingTask != null -> {
                val list = examPrompts(def, task).shuffled(random)
                val byLevel = list.groupBy { it.level }
                // From easier to harder, within the task's levels (PTE Read Aloud: B2 and C1 only, its texts are academic).
                val ladder = LADDER.filter { it in task.levels }.ifEmpty { LADDER }
                for (n in 0 until task.items) {
                    val level = ladder[(n * ladder.size / task.items).coerceAtMost(ladder.lastIndex)]
                    val prompt = (byLevel[level].orEmpty() + list).firstOrNull { p -> slots.none { it.ref == p.id } } ?: continue
                    slots += SpeakSlot(INTERVIEW, prompt.id, prompt.level, seconds = speakSeconds(task), prepSeconds = task.prepSeconds, task = task.speakingTask, type = task.type)
                }
            }
            else -> legacySpeaking(task, slots)
        }
        return slots
    }

    /** The speaking tasks of the exams written before [ExamTask.speakingTask]: repeat a sentence, answer an interview question. */
    private suspend fun legacySpeaking(task: ExamTask, slots: MutableList<SpeakSlot>) {
        when (task.type) {
            "listen_repeat" -> {
                val catalog = clips ?: return
                val sorted = catalog.clips.sortedWith(compareBy({ it.wordCount }, { it.id }))
                if (sorted.isEmpty()) return
                val bands = sorted.chunked(ceil(sorted.size / LADDER.size.toDouble()).toInt().coerceAtLeast(1))
                for (n in 0 until task.items) {
                    val band = bands[(n * bands.size / task.items).coerceAtMost(bands.lastIndex)]
                    val pool = band.filter { it.synthetic }.ifEmpty { band }.filter { c -> slots.none { it.ref == c.id } }
                    val clip = pool.randomOrNull(random) ?: continue
                    slots += SpeakSlot(REPEAT, clip.id, LADDER[(n * LADDER.size / task.items).coerceAtMost(LADDER.lastIndex)], type = task.type)
                }
            }
            "speak_interview" -> {
                val list = speaking?.prompts(SpeakingTask.INTERVIEW.wire, 200, 0, random.nextLong())?.prompts.orEmpty()
                val byLevel = list.groupBy { it.level }
                for (n in 0 until task.items) {
                    val level = LADDER[(n * LADDER.size / task.items).coerceAtMost(LADDER.lastIndex)]
                    val prompt = (byLevel[level].orEmpty() + list).firstOrNull { p -> slots.none { it.ref == p.id } } ?: continue
                    slots += SpeakSlot(INTERVIEW, prompt.id, level)
                }
            }
        }
    }

    /** The recordings a speaking task plays before the answer: published recordings of the task's topics, without a picture. */
    private fun spoken(def: MockExamDefinition, task: ExamTask): List<StoredPassage> {
        val topics = def.sources[task.type]?.topics ?: return emptyList()
        return listening?.allPassages().orEmpty().filter { it.status == "published" && it.taskType in topics && it.imageKey == null }
    }

    /** The photos a task may show: published picture recordings of the task's topics. */
    private fun photos(def: MockExamDefinition, task: ExamTask): List<StoredPassage> {
        val topics = def.sources[task.type]?.topics ?: return emptyList()
        return listening?.allPassages().orEmpty().filter { it.status == "published" && it.taskType in topics && it.imageKey != null }
    }

    private suspend fun examPrompts(def: MockExamDefinition, task: ExamTask): List<app.examelon.shared.api.SpeakingPrompt> {
        val wire = SpeakingTask.fromWire(task.speakingTask ?: return emptyList()) ?: return emptyList()
        return speaking?.examPrompts(wire, def.profile.code).orEmpty()
    }

    /** How long a speaking answer may last: the exam's time, but never more than the server takes in one recording. */
    private fun speakSeconds(task: ExamTask) = task.itemSeconds.takeIf { it > 0 }?.coerceAtMost(MAX_SPEAK_SECONDS) ?: INTERVIEW_SECONDS

    /** The task a block was built for, with its rules. Null for a block of a test started before blocks named their task: no special rules. */
    private fun taskOf(section: ExamSection, part: IssuedPart): ExamTask? = part.task?.let { t -> section.tasks.firstOrNull { it.type == t } }

    /** Answers are told apart by block and question: item ids repeat from one set to the next. */
    private fun answerKey(part: Int, itemId: String) = "$part/$itemId"

    private suspend fun handOut(def: MockExamDefinition, section: ExamSection, index: Int, state: SectionState): MockSectionStart {
        val sets = loadSets(state.parts.map { it.setId }).associateBy { it.id }
        val recs = recordings(state.parts.map { it.setId })
        val parts = state.parts.map { part ->
            val stored = sets[part.setId] ?: throw ServerProblem("This section could not be built. Try again later.")
            val view = view(stored, recs)
            val task = part.task?.let { t -> section.tasks.firstOrNull { it.type == t } }
                ?: section.tasks.firstOrNull { def.sources[it.type]?.let { s -> stored.skill in s.skills && stored.topic in s.topics } == true }
            val items = view.items.filter { it.id in part.itemIds }.map { item -> forTask(item, task, stored) }
            PlacementPart(
                section.skill, view.copy(items = items, instructions = task?.instructions ?: view.instructions), task?.label.orEmpty(),
                itemSeconds = task?.itemSeconds ?: 0, partSeconds = task?.partSeconds ?: 0, audioPlays = task?.audioPlays, feedback = task?.feedback == true,
            )
        }
        val interviewText = speaking?.promptsByIds(state.speaking.filter { it.kind == INTERVIEW }.map { it.ref })?.associate { it.id to it.text }.orEmpty()
        val pictures = recordings(state.speaking.filter { it.kind == PHOTO || it.kind == LISTEN }.map { it.ref })
        val items = state.speaking.mapIndexed { i, slot ->
            val instructions = slot.type?.let { t -> section.tasks.firstOrNull { it.type == t } }?.instructions
            when (slot.kind) {
                REPEAT -> {
                    val clip = clips?.get(slot.ref)
                    MockSpeakingItem(
                        i, REPEAT, null, clips?.let { it.audioUrl(slot.ref) ?: "/v1/listen-repeat/clips/${slot.ref}/audio" }, clip?.durationMs ?: 0, REPEAT_SECONDS,
                        instructions = instructions,
                    )
                }
                PHOTO -> {
                    val picture = pictures[slot.ref]
                    MockSpeakingItem(
                        i, PHOTO, null, seconds = slot.seconds, prepSeconds = slot.prepSeconds,
                        imageUrl = picture?.imageKey?.let { "${audioBase ?: ""}/$it" }, imageAlt = picture?.imageAlt, instructions = instructions,
                    )
                }
                LISTEN -> {
                    val recording = pictures[slot.ref]
                    MockSpeakingItem(
                        // The instructions also go in the prompt, which apps older than [MockSpeakingItem.instructions] show.
                        i, LISTEN, instructions,
                        recording?.audioKey?.let { "${audioBase ?: ""}/$it" }, recording?.durationMs ?: 0, seconds = slot.seconds, prepSeconds = slot.prepSeconds,
                        instructions = instructions,
                    )
                }
                else -> MockSpeakingItem(
                    i, INTERVIEW, interviewText[slot.ref], seconds = slot.seconds.takeIf { it > 0 } ?: INTERVIEW_SECONDS, prepSeconds = slot.prepSeconds,
                    instructions = instructions,
                )
            }
        }
        val left = Duration.between(clock.instant(), Instant.parse(state.endsAt)).seconds.toInt().coerceAtLeast(0)
        return MockSectionStart(index, state.stage, if (section.adaptive) 2 else 1, state.startedAt!!, state.endsAt!!, parts, items, left)
    }

    // ---- content sources

    /** Every published set the exam may draw from: practice sets and the listening recordings, both as rows. */
    private fun allRows(): List<SetRow> {
        val sets = exerciseRepository.publishedRows(ExerciseSkill.entries)
        val repo = listening ?: return sets
        val counts = repo.allPassages().filter { it.status == "published" && it.taskType in listeningTopics }
        if (counts.isEmpty()) return sets
        val questions = repo.questionsOf(counts.map { it.id }).groupingBy { it.passageId }.eachCount()
        return sets + counts.map { SetRow(it.id, ExerciseSkill.LISTEN_WRITE, it.title, it.taskType, it.cefrLevel, emptyList(), false, null, questions[it.id] ?: 0, "published") }
    }

    private fun loadSet(id: String): StoredSet? = exerciseRepository.set(id) ?: passageSet(id)

    private fun loadSets(ids: List<String>): List<StoredSet> {
        val found = exerciseRepository.sets(ids)
        val have = found.map { it.id }.toSet()
        return found + passageSets(ids.filter { it !in have })
    }

    /** The recordings among [ids], by id, in one query: the database may be a network hop away, so never one query per set. */
    private fun recordings(ids: Collection<String>): Map<String, StoredPassage> =
        if (ids.isEmpty()) emptyMap() else listening?.passages(ids.distinct())?.associateBy { it.id }.orEmpty()

    /** A recording with its questions as a set, so the same scorer and the same learner view serve both. The transcript is not in it. */
    private fun passageSet(id: String): StoredSet? = passageSets(listOf(id)).firstOrNull()

    /** Recordings as sets, from two queries whatever their number. */
    private fun passageSets(ids: List<String>): List<StoredSet> {
        val repo = listening ?: return emptyList()
        if (ids.isEmpty()) return emptyList()
        val published = recordings(ids).values.filter { it.status == "published" }
        val questions = repo.questionsOf(published.map { it.id }).groupBy { it.passageId }
        return published.map { p ->
            val items = questions[p.id].orEmpty().sortedBy { it.order }.map { q ->
                ItemFields(
                    q.id, ExerciseEngine.valueOf(q.engine.name), q.prompt, q.options, q.slotLabels, q.selectCount, q.maxScore, key = q.key, explanation = q.explanation,
                    audioStartMs = q.evidence?.startMs, audioEndMs = q.evidence?.endMs,
                )
            }
            StoredSet(p.id, ExerciseSkill.LISTEN_WRITE, p.title, p.taskType, p.cefrLevel, emptyList(), "Listen, then answer. The rules for playing the recording are at the start of the section.", null, null, items, "published")
        }
    }

    private fun transcriptOf(recording: StoredPassage?): String? =
        recording?.transcript?.joinToString("\n") { l -> if (l.speaker != null && l.speaker != "Speaker") "${l.speaker}: ${l.text}" else l.text }

    /** What the learner is shown: the set without keys, and for a recording, the audio on every question. */
    private fun view(set: StoredSet, recordings: Map<String, StoredPassage>): app.examelon.shared.api.ExerciseSet {
        val view = exercises.shown(set)
        val recording = recordings[set.id]?.takeIf { it.status == "published" } ?: return view
        val url = "${audioBase ?: ""}/${recording.audioKey}"
        val image = recording.imageKey?.let { "${audioBase ?: ""}/$it" }
        return view.copy(items = view.items.map { it.copy(audioUrl = url, imageUrl = image, imageAlt = recording.imageAlt.takeIf { _ -> image != null }) })
    }

    /**
     * What a task changes in its questions: a question of a conversation plays only its own line, a written answer about a recording
     * is written without it (the learner has heard it), and a task that plays nothing has no recording at all.
     */
    /** The length a task asks for a written answer, when it sets its own. */
    private fun wordsOf(task: ExamTask): IntRange? = if (task.minWords > 0) task.minWords..task.maxWords else null

    private fun withWords(item: ExerciseItem, task: ExamTask?): ExerciseItem {
        val words = task?.let(::wordsOf) ?: return item
        return if (item.engine == ExerciseEngine.WRITTEN_RESPONSE) item.copy(minWords = words.first, maxWords = words.last) else item
    }

    private fun forTask(shown: ExerciseItem, task: ExamTask?, stored: StoredSet): ExerciseItem {
        task ?: return shown
        val item = withWords(shown, task)
        if (task.audioPlays == 0 || (item.engine == ExerciseEngine.WRITTEN_RESPONSE && task.writtenSkill != null)) return item.copy(audioUrl = null)
        if (!task.segments || item.audioUrl == null) return item
        val fields = stored.items.firstOrNull { it.id == item.id } ?: return item
        return item.copy(audioStartMs = fields.audioStartMs, audioEndMs = fields.audioEndMs)
    }

    /** The clip behind speaking question [index], for tests that must say what the recording should contain. */
    fun speakingClip(userId: String, id: String, index: Int): String =
        openMock(userId, id).state.sections.flatMap { it.speaking }[index].ref

    // ---- state

    private fun openMock(userId: String, id: String): StoredMock {
        val mock = repository.open(userId, id, clock.instant().minus(MAX_OPEN)) ?: throw NotFound("This test is no longer open. Start a new one.")
        val profile = byCode[mock.exam]?.profile ?: throw NotFound("This test is no longer open. Start a new one.")
        if (clock.instant().isAfter(mock.createdAt.plus(openFor(profile)))) throw NotFound("This test is no longer open. Start a new one.")
        return mock
    }

    private fun save(mock: StoredMock, index: Int, state: SectionState) {
        repository.save(mock.userId, mock.id, MockState(mock.state.sections.toMutableList().also { it[index] = state }))
    }

    private fun finishedOrExpired(state: SectionState, now: Instant) =
        state.done || (state.endsAt != null && now.isAfter(Instant.parse(state.endsAt) + GRACE))

    private fun openFor(profile: ExamProfile): Duration = Duration.ofSeconds(profile.totalSeconds.toLong()).plus(BREAKS)

    private fun info(s: ExamSection) = MockSectionInfo(
        s.skill, s.label, s.seconds, s.items, s.tasks.map { it.label }, s.canGoBack, s.audioPlays, s.adaptive,
        playsVary = s.tasks.any { (it.audioPlays != null && it.audioPlays != s.audioPlays) || it.feedback },
        timedQuestions = s.tasks.any { it.itemSeconds > 0 || it.partSeconds > 0 },
    )

    private fun measure(attempt: app.examelon.shared.api.AttemptResponse, wav: ByteArray, referenceMs: Int): SpokenAttempt {
        val audio = WavAudio.parse(wav)?.trimmed(paddingMs = 0)
        val timing = if (audio == null || audio.samples.isEmpty()) SpeechTiming(0, 0, 0)
        else audio.pauses(FluencyScoring.PAUSE_MS).let { (count, longest) -> SpeechTiming((audio.seconds * 1000).toInt(), count, longest) }
        return SpokenAttempt(attempt, PronunciationScoring.score(attempt.words), FluencyScoring.score(timing, referenceMs, attempt.words), FluencyScoring.notes(timing, referenceMs, attempt.words))
    }

    /** [title]: the exam's name for the task (Read Aloud), when the slot was built for one. */
    private fun speakingReview(slot: SpeakSlot, title: String?): ReviewQuestion {
        if (slot.kind == REPEAT) {
            val spoken = slot.result?.let { Json.decodeFromString(SpokenAttempt.serializer(), it) }
            val attempt = spoken?.attempt
            return ReviewQuestion(
                "speaking", slot.level,
                speaking = SpeakingReview(
                    referenceText = attempt?.referenceText ?: clips?.get(slot.ref)?.text.orEmpty(), transcript = attempt?.transcript, score = attempt?.score ?: 0,
                    rating = attempt?.rating ?: Rating.RETRY, words = attempt?.words.orEmpty(), audioUrl = clips?.let { it.audioUrl(slot.ref) ?: "/v1/listen-repeat/clips/${slot.ref}/audio" },
                    recorded = attempt != null, pronunciation = spoken?.pronunciation ?: 0, fluency = spoken?.fluency ?: 0, notes = spoken?.notes.orEmpty(),
                    kind = REPEAT, title = title,
                ),
                earned = ((spoken?.pronunciation ?: 0) + (spoken?.fluency ?: 0)) / 200.0, max = 1.0,
            )
        }
        val said = slot.result?.let { Json.decodeFromString(InterviewAnswer.serializer(), it) }
        // What the answer was about: the recording's transcript, the picture in words, or the question or text that was shown.
        val about = when (slot.kind) {
            LISTEN -> transcriptOf(listening?.passage(slot.ref))
            PHOTO -> listening?.passage(slot.ref)?.imageAlt
            else -> said?.prompt
        }
        return ReviewQuestion(
            "speaking", slot.level,
            speaking = SpeakingReview(
                referenceText = about.orEmpty(), transcript = said?.transcript, score = said?.score ?: 0, recorded = said != null, notes = said?.criteria.orEmpty(),
                kind = slot.kind, title = title,
            ),
            earned = (said?.score ?: 0) / 100.0, max = 1.0,
        )
    }

    @Serializable
    private class InterviewAnswer(val score: Int, val transcript: String, val criteria: List<String> = emptyList(), val content: Int? = null, val prompt: String? = null)

    private companion object {
        const val REPEAT = "repeat"
        const val INTERVIEW = "interview"
        const val PHOTO = "photo"
        const val LISTEN = "listen"
        /** The longest answer one recording can hold on the server (its size limit is about two minutes of 16 kHz mono). */
        const val MAX_SPEAK_SECONDS = 120
        const val REPEAT_SECONDS = 12
        const val INTERVIEW_SECONDS = 30
        val LADDER = listOf("A2", "B1", "B2", "C1")
        val MIDDLE = listOf("B1", "B2")
        val HARD = listOf("B2", "C1")
        val EASY = listOf("A2", "B1")
        const val HARD_AT = 0.7
        const val EASY_AT = 0.4
        const val MAX_SLOTS = 40
        const val MAX_ANSWER = 6000
        const val MAX_DURATION_SEC = 6 * 3600
        val GRACE: Duration = Duration.ofSeconds(30)
        val BREAKS: Duration = Duration.ofMinutes(30)
        val KEEP: Duration = Duration.ofDays(2)
        val MAX_OPEN: Duration = Duration.ofHours(6)

    }
}
