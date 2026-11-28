package app.examelon.server.db

import app.examelon.server.listenrepeat.Clip
import javax.sql.DataSource

/** Reads and writes the `clips` table. */
interface ClipRepository {
    /** The active clips of an exercise, e.g. `listen-repeat`. */
    fun active(exercise: String): List<Clip>

    /** Inserts the clip, or updates it when the id already exists. */
    fun save(clip: Clip, exercise: String, skill: String, language: String, license: String)
}

class JdbcClipRepository(private val dataSource: DataSource) : ClipRepository {
    override fun active(exercise: String): List<Clip> = dataSource.connection.use { conn ->
        conn.prepareStatement(
            "SELECT id, text, accent, duration_ms, source, source_clip, audio_key FROM clips WHERE exercise = ? AND active = TRUE ORDER BY id",
        ).use { st ->
            st.setString(1, exercise)
            st.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) {
                        add(Clip(rs.getString(1), rs.getString(2), rs.getString(3), rs.getInt(4), rs.getString(5), rs.getString(6), rs.getString(7)))
                    }
                }
            }
        }
    }

    override fun save(clip: Clip, exercise: String, skill: String, language: String, license: String) {
        val audioKey = requireNotNull(clip.audioKey) { "Clip ${clip.id} has no audio key" }
        dataSource.connection.use { conn ->
            val updated = conn.prepareStatement(
                """UPDATE clips SET exercise = ?, skill = ?, language = ?, text = ?, accent = ?, length = ?, word_count = ?,
                   duration_ms = ?, audio_key = ?, source = ?, source_clip = ?, license = ?, active = TRUE WHERE id = ?""",
            ).use { st -> bind(st, clip, exercise, skill, language, license, audioKey); st.executeUpdate() }
            if (updated == 0) {
                conn.prepareStatement(
                    """INSERT INTO clips (exercise, skill, language, text, accent, length, word_count, duration_ms, audio_key,
                       source, source_clip, license, id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                ).use { st -> bind(st, clip, exercise, skill, language, license, audioKey); st.executeUpdate() }
            }
        }
    }

    private fun bind(
        st: java.sql.PreparedStatement, clip: Clip, exercise: String, skill: String, language: String,
        license: String, audioKey: String,
    ) {
        st.setString(1, exercise); st.setString(2, skill); st.setString(3, language); st.setString(4, clip.text)
        st.setString(5, clip.accent); st.setString(6, clip.length.name.lowercase()); st.setInt(7, clip.wordCount)
        st.setInt(8, clip.durationMs); st.setString(9, audioKey); st.setString(10, clip.source)
        st.setString(11, clip.sourceClip); st.setString(12, license); st.setString(13, clip.id)
    }
}
