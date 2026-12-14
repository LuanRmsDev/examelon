package app.examelon.domain.exercises

import app.examelon.shared.api.ExerciseFacets
import app.examelon.shared.api.ExerciseResult
import app.examelon.shared.api.ExerciseSet
import app.examelon.shared.api.ExerciseSetList
import app.examelon.shared.api.ExerciseSkill
import app.examelon.shared.api.ExerciseSubmit

/** Sets asked for at a time. Small on purpose: the bank can be thousands of sets. */
const val SET_PAGE_SIZE = 10

/** What the exercise screens need from the server. A fake stands in for it in tests. */
interface ExerciseBackend {
    suspend fun facets(skill: ExerciseSkill): ExerciseFacets

    /** One page of sets from a random order. The first call (`seed` null) starts an order; send its seed back with the next offset. */
    suspend fun sets(skill: ExerciseSkill, topic: String?, level: String?, seed: Long?, offset: Int, limit: Int = SET_PAGE_SIZE): ExerciseSetList
    suspend fun set(id: String): ExerciseSet
    suspend fun submit(setId: String, request: ExerciseSubmit): ExerciseResult
}
