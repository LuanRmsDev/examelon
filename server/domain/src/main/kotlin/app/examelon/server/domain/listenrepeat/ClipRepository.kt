package app.examelon.server.domain.listenrepeat

interface ClipRepository {
    fun active(exercise: String): List<Clip>

    /** Inserts the clip, or updates it when the id already exists. */
    fun save(clip: Clip, exercise: String, skill: String, language: String, license: String)
}
