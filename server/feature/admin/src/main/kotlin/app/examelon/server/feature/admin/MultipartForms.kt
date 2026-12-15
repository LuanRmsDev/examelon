package app.examelon.server.feature.admin

import app.examelon.server.domain.admin.AdminException
import app.examelon.server.domain.admin.AdminStatus
import app.examelon.server.domain.listening.ListeningAdmin
import app.examelon.server.domain.listenrepeat.ListenRepeatAdmin
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receiveMultipart
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray

class Form(val fields: Map<String, String>, val file: ByteArray?, val fileName: String?)

suspend fun ApplicationCall.readForm(): Form {
    val fields = mutableMapOf<String, String>()
    var file: ByteArray? = null
    var fileName: String? = null
    // The parser also refuses anything over this limit, but by failing the whole request, so say no first and cleanly.
    val limit = ListenRepeatAdmin.MAX_AUDIO_BYTES + 256 * 1024L
    if ((request.headers[HttpHeaders.ContentLength]?.toLongOrNull() ?: 0L) > limit) {
        throw AdminException(AdminStatus.PayloadTooLarge, "The upload is too large. Audio files can be up to 2 MB")
    }
    try {
        receiveMultipart(formFieldLimit = limit).forEachPart { part ->
            when (part) {
                is PartData.FormItem -> if (fields.size < 20) fields[part.name.orEmpty()] = part.value
                is PartData.FileItem -> if (part.name == "file" && file == null) {
                    file = part.provider().readRemaining(ListenRepeatAdmin.MAX_AUDIO_BYTES + 1L).readByteArray()
                    fileName = part.originalFileName
                }
                else -> {}
            }
            part.dispose()
        }
    } catch (e: java.io.IOException) {
        throw AdminException(AdminStatus.PayloadTooLarge, "The upload is too large. Audio files can be up to 2 MB")
    }
    return Form(fields, file, fileName)
}

class BundleForm(val bundle: String?, val audio: Map<String, ByteArray>, val status: String, val images: Map<String, ByteArray> = emptyMap())

/** `bundle` is listening.json, each `audio` part is a recording, and `status` (optional) is where new content starts. */
suspend fun ApplicationCall.readBundleForm(): BundleForm {
    var bundle: String? = null
    val audio = mutableMapOf<String, ByteArray>()
    val images = mutableMapOf<String, ByteArray>()
    var status = "draft"
    var total = 0L
    try {
        // A ceiling for the parser; the checks below enforce the real limits as each part is read.
        receiveMultipart(formFieldLimit = ListeningAdmin.MAX_BUNDLE_BYTES + ListeningAdmin.MAX_FILES * (ListeningAdmin.MAX_AUDIO_BYTES + ListeningAdmin.MAX_IMAGE_BYTES).toLong()).forEachPart { part ->
            when (part) {
                is PartData.FormItem -> if (part.name == "status") status = part.value.trim()
                is PartData.FileItem -> when (part.name) {
                    "bundle" -> {
                        val bytes = part.provider().readRemaining(ListeningAdmin.MAX_BUNDLE_BYTES + 1L).readByteArray()
                        if (bytes.size > ListeningAdmin.MAX_BUNDLE_BYTES) throw AdminException(AdminStatus.PayloadTooLarge, "listening.json is too large")
                        bundle = bytes.decodeToString()
                    }
                    "audio" -> {
                        val name = part.originalFileName.orEmpty()
                        if (audio.size >= ListeningAdmin.MAX_FILES) throw AdminException(AdminStatus.PayloadTooLarge, "At most ${ListeningAdmin.MAX_FILES} audio files per import")
                        val bytes = part.provider().readRemaining(ListeningAdmin.MAX_AUDIO_BYTES + 1L).readByteArray()
                        total += bytes.size
                        if (total > ListeningAdmin.MAX_TOTAL_AUDIO_BYTES) throw AdminException(AdminStatus.PayloadTooLarge, "The audio files add up to more than ${ListeningAdmin.MAX_TOTAL_AUDIO_BYTES / 1_000_000} MB. Import fewer recordings at a time")
                        audio[name] = bytes
                    }
                    "image" -> {
                        val name = part.originalFileName.orEmpty()
                        if (images.size >= ListeningAdmin.MAX_FILES) throw AdminException(AdminStatus.PayloadTooLarge, "At most ${ListeningAdmin.MAX_FILES} images per import")
                        val bytes = part.provider().readRemaining(ListeningAdmin.MAX_IMAGE_BYTES + 1L).readByteArray()
                        if (bytes.size > ListeningAdmin.MAX_IMAGE_BYTES) throw AdminException(AdminStatus.PayloadTooLarge, "An image is larger than ${ListeningAdmin.MAX_IMAGE_BYTES / 1_000} KB")
                        images[name] = bytes
                    }
                }
                else -> {}
            }
            part.dispose()
        }
    } catch (e: java.io.IOException) {
        throw AdminException(AdminStatus.PayloadTooLarge, "The upload is too large")
    }
    return BundleForm(bundle, audio, status, images)
}
