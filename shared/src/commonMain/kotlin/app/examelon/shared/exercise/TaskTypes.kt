package app.examelon.shared.exercise

import kotlinx.serialization.Serializable

/** How Practice presents one task type: its name and one line on what the learner does. */
@Serializable
data class TaskType(val title: String, val description: String)

/**
 * The names and descriptions of the task types Practice is organised by, for the apps and the admin dashboard.
 *
 * A task type is an exercise set's `topic` (within its skill) or a listening test's task type. An area is an
 * exercise skill's wire value (`grammar`, `reading`, `listen_write` …) or `listening`. A code with no entry still
 * gets a readable name, so new content shows up before its description is written.
 */
object TaskTypes {
    const val LISTENING = "listening"

    fun of(area: String, code: String): TaskType {
        val c = canonical(area, code)
        return byArea[area to c] ?: common[c] ?: TaskType(fallbackTitle(c), "")
    }

    /**
     * The shared type an exam's own name for a task belongs to, so Practice groups the same kind of task together
     * whatever exam it came from (TOEIC "photographs" and the photo descriptions are one type). Other codes stay as they are.
     */
    fun canonical(area: String, code: String): String = if (area == LISTENING) listeningAliases[code] ?: code else code

    private val listeningAliases: Map<String, String> = mapOf(
        "toeic_photographs" to "photo_description",
        "toeic_question_response" to "choose_response",
        "toefl_choose_response" to "choose_response",
        "toeic_conversation" to "listen_comprehension",
        "toeic_talk" to "listen_comprehension",
        "toefl_conversation" to "listen_comprehension",
        "toefl_talk" to "listen_comprehension",
        "toefl_announcement" to "listen_comprehension",
        "ielts_part_one" to "listen_comprehension",
        "ielts_part_two" to "listen_comprehension",
        "ielts_part_three" to "listen_comprehension",
        "ielts_part_four" to "listen_comprehension",
        "cambridge_extracts" to "listen_comprehension",
        "cambridge_interview" to "listen_comprehension",
        "pte_listening_single" to "listen_comprehension",
    )

    /** Every named type, by area and code, for the admin dashboard. */
    fun all(): Map<String, Map<String, TaskType>> {
        val areas = listOf("grammar", "vocabulary", "reading", "writing", "listen_write", "read_write", LISTENING)
        // Listening also lists the exams' own codes, under the name of the shared type they join, for the dashboard.
        fun codes(area: String) = codesByArea[area].orEmpty() + if (area == LISTENING) listeningAliases.keys else emptySet()
        return areas.associateWith { area -> codes(area).associateWith { of(area, it) } }
    }

    /** The name a code gets when it has no entry: its words, the first capitalised. */
    fun fallbackTitle(code: String): String = code.replace('_', ' ').trim().replaceFirstChar { it.uppercase() }

    private fun t(title: String, description: String) = TaskType(title, description)

    /** Types whose meaning depends on the skill (the same code in two skills). */
    private val byArea: Map<Pair<String, String>, TaskType> = mapOf(
        ("grammar" to "word_order") to t("Word order", "Put words in the right order in a sentence."),
        ("listen_write" to "word_order") to t("Word order", "Listen, then put the words of the sentence in order."),
    )

    private val common: Map<String, TaskType> = mapOf(
        // Grammar
        "agreement" to t("Subject–verb agreement", "Match the verb to its subject."),
        "articles" to t("Articles", "A, an, the or nothing."),
        "comparatives" to t("Comparatives and superlatives", "Bigger, the biggest, more and most."),
        "conditionals" to t("Conditionals", "If sentences, real and imagined."),
        "gerunds_infinitives" to t("Gerunds and infinitives", "Doing or to do: which one follows the verb."),
        "inversion" to t("Inversion", "Never have I… : sentences that start with a negative or limiting word."),
        "linking" to t("Linking words", "Although, however, despite and other words that join ideas."),
        "modals" to t("Modal verbs", "Can, must, should, might and the others."),
        "passive" to t("The passive", "When the action matters more than who did it."),
        "prepositions" to t("Prepositions", "In, on, at and the words that go with them."),
        "quantifiers" to t("Quantifiers", "Much, many, few, little and their friends."),
        "relative_clauses" to t("Relative clauses", "Who, which, that and where."),
        "reported_speech" to t("Reported speech", "Say what someone else said."),
        "tenses" to t("Tenses", "Past, present and future, simple and continuous."),
        // Vocabulary
        "academic" to t("Academic words", "Words you meet in lectures and textbooks."),
        "collocations" to t("Collocations", "Words that go together, such as make a decision."),
        "confusing_words" to t("Easily confused words", "Affect or effect, lend or borrow."),
        "everyday" to t("Everyday words", "Words for home, shopping, travel and free time."),
        "idioms" to t("Idioms", "Phrases that mean more than their words."),
        "phrasal_verbs" to t("Phrasal verbs", "Give up, look after, run out of."),
        "prepositions_vocab" to t("Words and prepositions", "Which preposition follows the word."),
        "synonyms" to t("Synonyms", "Words with the same or a close meaning."),
        "word_formation" to t("Word formation", "Make the right form of a word: happy, happiness, unhappily."),
        "workplace" to t("Workplace words", "Words for offices, meetings and business."),
        "complete_the_word" to t("Complete the word", "Fill in the missing letters of words in a text."),
        "real_or_fake_words" to t("Real or fake words", "Pick the real English words from a list."),
        // Reading
        "notices_and_ads" to t("Notices and adverts", "Short signs, messages and adverts."),
        "academic_texts" to t("Academic texts", "Long texts like those in textbooks and journals."),
        "reading_with_tasks" to t("Reading with tasks", "One passage with several kinds of question."),
        "workplace_documents" to t("Workplace documents", "Memos, emails, forms and schedules."),
        "news_and_features" to t("News and features", "Newspaper and magazine articles."),
        "text_completion" to t("Text completion", "Choose the words or sentences missing from a text."),
        "sentence_order" to t("Sentence order", "Put the sentences of a text in order."),
        "narrative_and_opinion" to t("Stories and opinions", "Stories and texts that argue a point of view."),
        "emails_and_letters" to t("Emails and letters", "Read messages and answer questions about them."),
        "complete_the_text" to t("Complete the text", "Fill in the missing letters of words in a paragraph."),
        // Writing
        "academic_discussion" to t("Academic discussion", "Add your view to an online class discussion."),
        "short_opinion" to t("Short opinion", "Give and support your opinion in a few sentences."),
        "article" to t("Article", "Write an article for a magazine or website."),
        "graph_description" to t("Describe a graph", "Describe what a chart or table shows."),
        "opinion_essay" to t("Opinion essay", "Say whether you agree, and why."),
        "personal_response" to t("Personal response", "Write about your own experience or preference."),
        "proposal" to t("Proposal", "Suggest a plan and explain why it would work."),
        "formal_letter" to t("Formal letter", "Write to a company, a manager or an official."),
        "summary" to t("Summary", "Say the main points of a text in your own words."),
        "sentence_from_words" to t("Sentence from words", "Write one sentence that uses the given words."),
        "discussion_essay" to t("Discussion essay", "Discuss both views, then give your own."),
        "informal_letter" to t("Informal letter", "Write to a friend or a family member."),
        "problem_essay" to t("Problem and solution essay", "Explain a problem and suggest solutions."),
        "advantages_essay" to t("Advantages and disadvantages", "Weigh the good and bad sides of an idea."),
        "answer_and_follow_up" to t("Answer and follow up", "Answer a question, then a follow-up question about it."),
        // Listening & writing
        "dictation" to t("Dictation", "Listen and type exactly what you hear."),
        "which_did_you_hear" to t("Which did you hear?", "Listen and pick the word or sentence you heard."),
        "correct_the_text" to t("Correct the text", "Listen and fix the words that differ from the recording."),
        "missing_words" to t("Missing words", "Listen and fill in the gaps in the transcript."),
        // Reading & writing
        "summary_one_sentence" to t("One-sentence summary", "Sum up a text in a single sentence."),
        "opinion_after_reading" to t("Opinion after reading", "Read a text, then give your view on it."),
        "summary_short" to t("Short summary", "Sum up a text in a few sentences."),
        "email_to_friend" to t("Email to a friend", "Read a message, then write a reply to a friend."),
        "headline_and_summary" to t("Headline and summary", "Give a text a headline and sum it up."),
        "letter_to_editor" to t("Letter to the editor", "Read an article, then respond to it in a letter."),
        "report_for_manager" to t("Report for a manager", "Turn what you read into a short report."),
        "two_views_essay" to t("Two views essay", "Read two views, then discuss them."),
        "opinion_on_text" to t("Opinion on a text", "Say whether you agree with what you read."),
        "reply_comment" to t("Reply to a comment", "Read an online comment and reply to it."),
        "graph_email" to t("Email about a chart", "Read a chart, then write an email about it."),
        "graph_report" to t("Report on a chart", "Read a chart, then write a report on it."),
        // Formats from the exam folders
        "cambridge_key_word_transformation" to t("Key word transformation", "Rewrite a sentence with a given word, keeping its meaning."),
        "build_sentence" to t("Build a sentence", "Put the words in order to make a sentence."),
        "cambridge_cross_text_matching" to t("Cross-text matching", "Compare what four writers think and match the opinions."),
        "cambridge_gapped_text" to t("Gapped text", "Put the missing paragraphs back where they belong."),
        "cambridge_multiple_choice_cloze" to t("Multiple-choice gaps", "Choose the word that fits each gap in a text."),
        "cambridge_multiple_choice_text" to t("Long text, multiple choice", "Read a long text and choose the right answers."),
        "cambridge_multiple_matching" to t("Multiple matching", "Match statements to the parts of a text they come from."),
        "cambridge_open_cloze" to t("Open gaps", "Write one word in each gap of a text."),
        "cambridge_word_formation" to t("Word formation in a text", "Change the given word so it fits the gap."),
        "ielts_passage_1" to t("Academic passage, part 1", "A long text with questions of several kinds."),
        "ielts_passage_2" to t("Academic passage, part 2", "A longer text with matching and completion questions."),
        "ielts_passage_3" to t("Academic passage, part 3", "The hardest text, with questions on the writer’s views."),
        "pte_fill_in_the_blanks" to t("Drag words into gaps", "Pick words from a box to fill the gaps in a text."),
        "pte_reading_multiple_answers" to t("Choose all that apply", "Read a text and choose every right answer."),
        "pte_reorder_paragraphs" to t("Reorder paragraphs", "Put the paragraphs of a text in the right order."),
        "pte_rw_fill_in_the_blanks" to t("Gaps with word choices", "Choose the right word from a list for each gap."),
        "complete_words" to t("Complete the words", "Fill in the missing letters of words in a paragraph."),
        "toeic_multiple_passages" to t("Linked texts", "Read two or three related texts and answer questions on them."),
        "cambridge_essay" to t("Essay with given points", "Write an essay on two given points and one of your own."),
        "cambridge_part_two" to t("Letter, report or review", "Choose one of several tasks and write it."),
        "ielts_task_1" to t("Describe a chart or diagram", "Describe what a chart, table, map or process shows."),
        "ielts_task_2" to t("Argument essay", "Answer a question on a view or a problem in an essay."),
        "pte_summarize_written_text" to t("Summarize a text", "Read a passage and sum it up in one sentence."),
        // Listening tests
        "listen_comprehension" to t("Conversations and talks", "Listen to a conversation or a talk and answer questions."),
        "choose_response" to t("Choose the response", "Hear a question or remark and pick the best reply."),
        "conversation_scenario" to t("Conversation scenarios", "Read a situation, listen to the conversation and fill in what you heard."),
        "write_about_photo" to t("Write about a photo", "Look at a photo and write sentences that describe it."),
        "photo_description" to t("Photo descriptions", "Look at a photo and pick the sentence that describes it."),
        "cambridge_listening_matching" to t("Match the speakers", "Hear several speakers and match each one to what they say."),
        "cambridge_sentence_completion" to t("Complete the sentences", "Listen and complete sentences with words you hear."),
        "pte_correct_summary" to t("Choose the right summary", "Listen and pick the summary that matches the recording."),
        "pte_describe_image" to t("Describe an image", "Hear model answers that describe a chart or a picture."),
        "pte_group_discussion" to t("Summarize a discussion", "Listen to a discussion and sum it up."),
        "pte_incorrect_words" to t("Spot the wrong words", "Follow a transcript and mark the words that differ from what you hear."),
        "pte_listening_gaps" to t("Fill in the gaps", "Type the missing words in a transcript as you listen."),
        "pte_listening_multiple" to t("Choose all that apply", "Listen and choose every right answer."),
        "pte_missing_word" to t("Missing last word", "Choose the word that ends the recording."),
        "pte_retell_lecture" to t("Retell a lecture", "Listen to a short lecture, then retell it."),
        "pte_short_question" to t("Short questions", "Answer a quick spoken question in a word or two."),
        "pte_spoken_text" to t("Summarize a talk", "Listen to a talk and write a short summary."),
    )

    /** Which codes belong to which area, for [all]. */
    private val codesByArea: Map<String, List<String>> = mapOf(
        "grammar" to listOf(
            "agreement", "articles", "comparatives", "conditionals", "gerunds_infinitives", "inversion", "linking", "modals",
            "passive", "prepositions", "quantifiers", "relative_clauses", "reported_speech", "tenses", "word_order",
            "cambridge_key_word_transformation", "build_sentence",
        ),
        "vocabulary" to listOf(
            "academic", "collocations", "confusing_words", "everyday", "idioms", "phrasal_verbs", "prepositions_vocab", "synonyms",
            "word_formation", "workplace", "complete_the_word", "real_or_fake_words",
        ),
        "reading" to listOf(
            "notices_and_ads", "academic_texts", "reading_with_tasks", "workplace_documents", "news_and_features", "text_completion",
            "sentence_order", "narrative_and_opinion", "emails_and_letters", "complete_the_text",
            "cambridge_cross_text_matching", "cambridge_gapped_text", "cambridge_multiple_choice_cloze", "cambridge_multiple_choice_text",
            "cambridge_multiple_matching", "cambridge_open_cloze", "cambridge_word_formation", "ielts_passage_1", "ielts_passage_2",
            "ielts_passage_3", "pte_fill_in_the_blanks", "pte_reading_multiple_answers", "pte_reorder_paragraphs", "pte_rw_fill_in_the_blanks",
            "complete_words", "toeic_multiple_passages",
        ),
        "writing" to listOf(
            "academic_discussion", "short_opinion", "article", "graph_description", "opinion_essay", "personal_response", "proposal",
            "formal_letter", "summary", "sentence_from_words", "discussion_essay", "informal_letter", "problem_essay", "advantages_essay",
            "answer_and_follow_up",
            "cambridge_essay", "cambridge_part_two", "ielts_task_1", "ielts_task_2",
        ),
        "listen_write" to listOf("dictation", "which_did_you_hear", "correct_the_text", "word_order", "missing_words"),
        "read_write" to listOf(
            "summary_one_sentence", "opinion_after_reading", "summary_short", "email_to_friend", "headline_and_summary", "letter_to_editor",
            "report_for_manager", "two_views_essay", "opinion_on_text", "reply_comment", "graph_email", "graph_report",
            "pte_summarize_written_text",
        ),
        LISTENING to listOf(
            "listen_comprehension", "choose_response", "dictation", "conversation_scenario", "photo_description", "write_about_photo",
            "cambridge_listening_matching", "cambridge_sentence_completion", "pte_correct_summary", "pte_describe_image", "pte_group_discussion", "pte_incorrect_words",
            "pte_listening_gaps", "pte_listening_multiple", "pte_missing_word", "pte_retell_lecture", "pte_short_question", "pte_spoken_text",
        ),
    )
}
