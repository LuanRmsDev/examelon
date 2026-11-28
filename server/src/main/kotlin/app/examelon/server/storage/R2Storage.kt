package app.examelon.server.storage

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.S3Configuration
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest
import software.amazon.awssdk.services.s3.model.HeadBucketRequest
import software.amazon.awssdk.services.s3.model.HeadObjectRequest
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request
import software.amazon.awssdk.services.s3.model.NoSuchKeyException
import software.amazon.awssdk.services.s3.model.PutObjectRequest
import software.amazon.awssdk.services.s3.model.S3Exception
import org.slf4j.LoggerFactory
import java.net.URI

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

/** What the server needs from the bucket. [R2Storage] is the real thing; tests use an in-memory one. */
interface ObjectStore {
    fun put(upload: ObjectUpload)
    fun delete(key: String)
    fun exists(key: String): Boolean
    fun usage(prefix: String): StorageUsage
    fun ping(): Boolean

    /** Null when the bucket answers, otherwise a short, secret-free reason for the System page. */
    fun problem(): String? = if (ping()) null else "Cannot reach the bucket"
}

/** Write access to the Cloudflare R2 bucket. Only the server (and the migration task) holds these credentials. */
class R2Storage(
    private val bucket: String,
    private val client: S3Client,
) : ObjectStore, AutoCloseable {
    override fun delete(key: String) {
        client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build())
    }

    override fun exists(key: String): Boolean = try {
        client.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build()); true
    } catch (e: NoSuchKeyException) { false }

    override fun usage(prefix: String): StorageUsage {
        var objects = 0L
        var bytes = 0L
        client.listObjectsV2Paginator(ListObjectsV2Request.builder().bucket(bucket).prefix(prefix).build()).forEach { page ->
            page.contents().forEach { objects++; bytes += it.size() }
        }
        return StorageUsage(objects, bytes)
    }

    override fun ping(): Boolean = problem() == null

    override fun problem(): String? = try {
        client.headBucket(HeadBucketRequest.builder().bucket(bucket).build()); null
    } catch (e: S3Exception) {
        val code = e.awsErrorDetails()?.errorCode()
        log.warn("Bucket check failed: HTTP {} {}", e.statusCode(), code)
        when (e.statusCode()) {
            403 -> "Access denied (HTTP 403). Check the R2 keys, their permission and that R2_BUCKET is exactly the bucket name"
            404 -> "Bucket \"$bucket\" does not exist. Check R2_BUCKET"
            else -> "The bucket answered HTTP ${e.statusCode()}${code?.let { " ($it)" }.orEmpty()}"
        }
    } catch (e: Exception) {
        log.warn("Bucket check failed", e)
        "Cannot reach R2 (${e.javaClass.simpleName})"
    }

    override fun put(upload: ObjectUpload) {
        client.putObject(
            PutObjectRequest.builder()
                .bucket(bucket)
                .key(upload.key)
                .contentType(upload.contentType)
                .cacheControl(upload.cacheControl)
                .metadata(upload.metadata)
                .build(),
            RequestBody.fromBytes(upload.bytes),
        )
    }

    override fun close() = client.close()

    companion object {
        private val log = LoggerFactory.getLogger(R2Storage::class.java)

        /** R2 bucket names: 3 to 63 lowercase letters, digits and hyphens. A stray ")" or space is a typo. */
        val BUCKET_NAME = Regex("^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$")

        /**
         * Reads `R2_ACCOUNT_ID`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY` and `R2_BUCKET`.
         * Fails with the list of missing variables.
         */
        val WRITE_SETTINGS = listOf("R2_ACCOUNT_ID", "R2_ACCESS_KEY_ID", "R2_SECRET_ACCESS_KEY", "R2_BUCKET")

        /** Which of the write settings are not set. */
        fun missingSettings(): List<String> = WRITE_SETTINGS.filter { System.getenv(it).isNullOrBlank() }

        fun fromEnv(): R2Storage {
            fun env(name: String) = System.getenv(name)?.takeIf { it.isNotBlank() }
            val names = WRITE_SETTINGS
            val missing = names.filter { env(it) == null }
            require(missing.isEmpty()) { "Missing environment variables: ${missing.joinToString()}" }
            require(BUCKET_NAME.matches(env("R2_BUCKET")!!)) { "R2_BUCKET is not a valid bucket name (lowercase letters, digits and hyphens only)" }
            val client = S3Client.builder()
                .endpointOverride(URI.create("https://${env("R2_ACCOUNT_ID")}.r2.cloudflarestorage.com"))
                .region(Region.of("auto"))
                .credentialsProvider(
                    StaticCredentialsProvider.create(AwsBasicCredentials.create(env("R2_ACCESS_KEY_ID"), env("R2_SECRET_ACCESS_KEY"))),
                )
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .httpClient(UrlConnectionHttpClient.create())
                .build()
            return R2Storage(env("R2_BUCKET")!!, client)
        }
    }
}

/** S3 user metadata must be US-ASCII, so anything else is percent-encoded (decode with `URLDecoder`). */
fun asciiSafe(value: String): String =
    if (value.all { it.code in 32..126 }) value
    else java.net.URLEncoder.encode(value, Charsets.UTF_8).replace("+", "%20")
