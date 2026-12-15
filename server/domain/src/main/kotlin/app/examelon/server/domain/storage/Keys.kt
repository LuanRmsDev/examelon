package app.examelon.server.domain.storage

import app.examelon.server.domain.listenrepeat.Clip

/** Bucket layout of the listening recordings. */
object ListeningKeys {
    fun audio(fileName: String) = "listening/audio/$fileName"
    fun image(fileName: String) = "listening/images/$fileName"
}

/** Bucket layout shared by the loader and the dashboard. */
object ListenRepeatKeys {
    const val PREFIX = "listen-repeat"
    fun audio(id: String) = "$PREFIX/audio/$id.mp3"
}

/** Copy of the clip's metadata stored on the object (`x-amz-meta-*`). The database is the source of truth; this only makes the file self-describing. */
fun Clip.objectMetadata(license: String = "CC0-1.0"): Map<String, String> = mapOf(
    "clip-id" to id,
    "skill" to "speaking",
    "exercise" to "listen-repeat",
    "language" to "en",
    "accent" to accent,
    "length" to length.name.lowercase(),
    "word-count" to wordCount.toString(),
    "duration-ms" to durationMs.toString(),
    "text" to text,
    "source" to source,
    "source-clip" to sourceClip,
    "license" to license,
).mapValues { asciiSafe(it.value) }

/** The clip as stored in the database: the same data plus where its audio lives. */
fun Clip.withAudioKey(): Clip = copy(audioKey = ListenRepeatKeys.audio(id))

const val IMMUTABLE = "public, max-age=31536000, immutable"
