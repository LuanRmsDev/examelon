package app.examelon.server.domain.storage

/** Where an uploaded object ends up and how browsers and apps may cache it. */
data class ObjectUpload(
    val key: String,
    val bytes: ByteArray,
    val contentType: String,
    val cacheControl: String,
    /** Stored as `x-amz-meta-*`. Values must be US-ASCII; see [asciiSafe]. */
    val metadata: Map<String, String> = emptyMap(),
)

data class StorageUsage(val objects: Long, val bytes: Long)

/** One file in the bucket, as a listing shows it. */
data class StoredObject(val key: String, val bytes: Long, val lastModified: java.time.Instant)

/** What the server needs from the bucket. [R2Storage] is the real thing; tests use an in-memory one. */
interface ObjectStore {
    fun put(upload: ObjectUpload)
    fun delete(key: String)
    fun exists(key: String): Boolean
    fun usage(prefix: String): StorageUsage
    /** Every file whose key starts with [prefix]. */
    fun list(prefix: String): List<StoredObject>
    fun ping(): Boolean

    /** Null when the bucket answers, otherwise a short, secret-free reason for the System page. */
    fun problem(): String? = if (ping()) null else "Cannot reach the bucket"
}

/** S3 user metadata must be US-ASCII, so anything else is percent-encoded (decode with `URLDecoder`). */
fun asciiSafe(value: String): String =
    if (value.all { it.code in 32..126 }) value
    else java.net.URLEncoder.encode(value, Charsets.UTF_8).replace("+", "%20")
