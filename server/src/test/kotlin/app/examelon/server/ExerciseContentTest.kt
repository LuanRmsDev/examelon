
package app.examelon.server

import app.examelon.server.domain.exercises.ExerciseBundle
import app.examelon.server.domain.exercises.ExerciseContent
import app.examelon.server.domain.exercises.ItemFields
import app.examelon.server.domain.exercises.SetFields
import app.examelon.shared.api.AnswerKey
import app.examelon.shared.api.ChoiceOption
import app.examelon.shared.api.ExerciseEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ExerciseContentTest {
    private fun options(vararg texts: String) = texts.mapIndexed { i, t -> ChoiceOption("o${i + 1}", t) }

    private fun choice(id: String = "q1", correct: String = "o2") = ItemFields(
        id, ExerciseEngine.MULTIPLE_CHOICE, "She ___ to school every day.", options("go", "goes", "going"),
        key = AnswerKey(correct = listOf(correct)), explanation = "With she, the verb takes -es.",
    )

    private fun set(vararg items: ItemFields, id: String = "gram-1", skill: String = "grammar", passage: String? = null) =
        SetFields(id, skill, "Present simple", "tenses", "B1", listOf("toeic_lr"), items = items.toList(), passage = passage)

    private fun problems(s: SetFields) = ExerciseContent.problems(s)

    @Test fun aGoodSetPasses() = assertEquals(emptyList(), problems(set(choice())))

    private val passage = "The bridge was closed because of repairs. Traffic moved slowly through the town."
    private fun highlight(vararg spans: String) = ItemFields("q1", ExerciseEngine.HIGHLIGHT, "Why was the bridge closed?", key = AnswerKey(slots = listOf(spans.toList())), explanation = "e")
    private fun readingSet(item: ItemFields, topic: String = "det_interactive_reading", text: String? = passage) =
        SetFields("det-ir-1", "reading", "A bridge", topic, "B1", listOf("det"), passage = text, items = listOf(item))

    @Test fun aHighlightOfWordsOfThePassagePasses() = assertEquals(emptyList(), problems(readingSet(highlight("because of repairs", "Because of repairs."))))

    @Test fun aHighlightMustBeWordsOfThePassageInOrder() {
        assertTrue(problems(readingSet(highlight("repairs of because"))).any { "words of the passage" in it })
        assertTrue(problems(readingSet(highlight("because of repairs"), text = null)).any { "needs a passage" in it || "needs the passage" in it })
    }

    @Test fun aHighlightNeedsOneSlotOfSpansAndNoOptions() {
        assertTrue(problems(readingSet(highlight())).any { "accepted highlights" in it })
        val twoSlots = ItemFields("q1", ExerciseEngine.HIGHLIGHT, "?", key = AnswerKey(slots = listOf(listOf("repairs"), listOf("town"))), explanation = "e")
        assertTrue(problems(readingSet(twoSlots)).any { "accepted highlights" in it })
    }

    @Test fun aHighlightIsForMockTestsOnly() =
        assertTrue(problems(readingSet(highlight("because of repairs"), topic = "academic_texts")).any { "mock tests only" in it })

    @Test fun aParagraphToCompleteMayHaveManyGaps() {
        val gaps = (1..12).map { listOf("w$it") }
        val ok = ItemFields("q1", ExerciseEngine.FILL_BLANKS, (1..12).joinToString(" ") { "a___" }, key = AnswerKey(slots = gaps), explanation = "e")
        assertEquals(emptyList(), problems(set(ok)))
        val tooMany = ItemFields("q1", ExerciseEngine.FILL_BLANKS, (1..21).joinToString(" ") { "a___" }, key = AnswerKey(slots = (1..21).map { listOf("w") }), explanation = "e")
        assertTrue(problems(set(tooMany)).any { "1 to 20 gaps" in it })
    }

    @Test fun theKeyMustNameAnExistingOption() =
        assertTrue(problems(set(choice(correct = "zz"))).any { "key" in it })

    @Test fun twoOptionsCannotReadTheSame() {
        val q = ItemFields("q1", ExerciseEngine.MULTIPLE_CHOICE, "x ___", options("Goes", "goes", "go"), key = AnswerKey(correct = listOf("o1")), explanation = "e")
        assertTrue(problems(set(q)).any { "read the same" in it })
    }

    @Test fun aTypedItemNeedsOneGapPerSlot() {
        val ok = ItemFields("q1", ExerciseEngine.FILL_BLANKS, "He ___ tea.", key = AnswerKey(slots = listOf(listOf("drinks"))), explanation = "e")
        assertEquals(emptyList(), problems(set(ok)))
        val bad = ItemFields("q1", ExerciseEngine.FILL_BLANKS, "He drinks tea.", key = AnswerKey(slots = listOf(listOf("drinks"))), explanation = "e")
        assertTrue(problems(set(bad)).any { "one ___" in it })
    }

    @Test fun trueFalseNotGivenNeedsItsThreeOptions() {
        val opts = listOf(ChoiceOption("true", "True"), ChoiceOption("false", "False"), ChoiceOption("ng", "Not given"))
        val ok = ItemFields("q1", ExerciseEngine.TRUE_FALSE_NG, "The text says so.", opts, key = AnswerKey(correct = listOf("ng")), explanation = "e")
        assertEquals(emptyList(), problems(set(ok, skill = "reading", passage = "A text.")))
        val bad = ItemFields("q1", ExerciseEngine.TRUE_FALSE_NG, "The text says so.", opts.take(2), key = AnswerKey(correct = listOf("true")), explanation = "e")
        assertTrue(problems(set(bad, skill = "reading", passage = "A text.")).isNotEmpty())
    }

    @Test fun orderingMustBeShuffledAndUseEveryPiece() {
        val pieces = options("I", "like", "tea")
        val ok = ItemFields("q1", ExerciseEngine.ORDERING, "Put in order.", listOf(pieces[1], pieces[0], pieces[2]), key = AnswerKey(correct = listOf("o1", "o2", "o3")), explanation = "e")
        assertEquals(emptyList(), problems(set(ok)))
        val sorted = ItemFields("q1", ExerciseEngine.ORDERING, "Put in order.", pieces, key = AnswerKey(correct = listOf("o1", "o2", "o3")), explanation = "e")
        assertTrue(problems(set(sorted)).any { "shuffled" in it })
        val missing = ItemFields("q1", ExerciseEngine.ORDERING, "Put in order.", listOf(pieces[1], pieces[0], pieces[2]), key = AnswerKey(correct = listOf("o1", "o2")), explanation = "e")
        assertTrue(problems(set(missing)).isNotEmpty())
    }

    @Test fun matchingNeedsALabelAndOneRightOptionPerSlot() {
        val q = ItemFields(
            "q1", ExerciseEngine.MATCHING, "Match.", options("a", "b", "c"), slotLabels = listOf("one", "two"),
            key = AnswerKey(slots = listOf(listOf("o1"), listOf("o3"))), explanation = "e",
        )
        assertEquals(emptyList(), problems(set(q)))
        val bad = ItemFields("q1", ExerciseEngine.MATCHING, "Match.", options("a", "b", "c"), slotLabels = listOf("one"), key = AnswerKey(slots = listOf(listOf("o1"), listOf("o3"))), explanation = "e")
        assertTrue(problems(set(bad)).isNotEmpty())
    }

    @Test fun readingNeedsAPassageAndItemIdsAreUnique() {
        assertTrue(problems(set(choice(), skill = "reading")).any { "passage" in it })
        assertTrue(problems(set(choice("q1"), choice("q1"))).any { "used twice" in it })
    }

    @Test fun aBundleChecksEverySetAndTheIds() {
        val bundle = ExerciseBundle(listOf(set(choice()), set(choice())))
        assertTrue(bundle.problems().any { "used twice" in it })
    }

    private fun written(min: Int = 20, max: Int = 80, points: List<List<String>> = listOf(listOf("traffic"))) = ItemFields(
        "q1", ExerciseEngine.WRITTEN_RESPONSE, "Write about traffic.", minWords = min, maxWords = max, maxScore = 10,
        key = AnswerKey(correct = listOf("A model answer."), slots = points), explanation = "Tip.",
    )

    @Test fun aWrittenResponseNeedsAWordRangeContentPointsAndAModelAnswer() {
        assertEquals(emptyList(), problems(set(written(), skill = "writing")))
        assertTrue(problems(set(written(min = 100, max = 50), skill = "writing")).any { "word range" in it })
        assertTrue(problems(set(written(points = emptyList()), skill = "writing")).any { "content points" in it })
        assertTrue(problems(set(choice().let { ItemFields(it.id, it.engine, it.prompt, it.options, minWords = 10, key = it.key, explanation = it.explanation) })).any { "word range" in it })
    }

    private fun dictation(clip: String? = "lr-001", correct: String = "The train leaves at six.") = ItemFields(
        "q1", ExerciseEngine.DICTATION, "Type what you hear.", audioClipId = clip, key = AnswerKey(correct = listOf(correct)), explanation = "Listen again.",
    )

    @Test fun aDictationNeedsAClipAndTheSentence() {
        assertEquals(emptyList(), problems(set(dictation(), skill = "listen_write")))
        assertTrue(problems(set(dictation(clip = null), skill = "listen_write")).any { "audio clip" in it })
        assertTrue(problems(set(dictation(correct = " "), skill = "listen_write")).any { "sentence heard" in it })
    }

    @Test fun onlyListeningAndWritingHasAudioAndReadingAndWritingNeedsAPassage() {
        assertTrue(problems(set(dictation(), skill = "grammar")).any { "only listening and writing" in it })
        assertTrue(problems(set(written(), skill = "read_write")).any { "needs a passage" in it })
        assertEquals(emptyList(), problems(set(written(), skill = "read_write", passage = "A short text to read and write about.")))
        assertTrue(problems(set(choice(), skill = "read_write", passage = "Text")).any { "written responses only" in it })
    }
}
