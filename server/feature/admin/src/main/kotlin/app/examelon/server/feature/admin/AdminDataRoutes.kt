package app.examelon.server.feature.admin

import app.examelon.server.domain.admin.AdminException
import app.examelon.server.domain.admin.AdminStatus
import app.examelon.server.domain.admin.AuditEntryDto
import app.examelon.server.domain.admin.AuditPageDto
import app.examelon.server.domain.admin.BulkActiveRequest
import app.examelon.server.domain.admin.BulkActiveResponse
import app.examelon.server.domain.admin.ClipPageDto
import app.examelon.server.domain.admin.DeleteUserRequest
import app.examelon.server.domain.admin.EditRequest
import app.examelon.server.domain.admin.ExerciseBulkStatus
import app.examelon.server.domain.admin.ExerciseSetEditDto
import app.examelon.server.domain.admin.GrantRequest
import app.examelon.server.domain.admin.ListeningTestWrite
import app.examelon.server.domain.admin.SessionResponse
import app.examelon.server.domain.admin.SpeakingBulkStatus
import app.examelon.server.domain.admin.StatusRequest
import app.examelon.server.domain.admin.SuspendRequest
import app.examelon.server.domain.exercises.ExerciseContent
import app.examelon.server.domain.exercises.SetFields
import app.examelon.shared.exercise.TaskTypes
import app.examelon.server.domain.listenrepeat.ClipQuery
import app.examelon.server.domain.listenrepeat.ClipSort
import app.examelon.server.domain.listenrepeat.NewClip
import app.examelon.server.domain.speaking.PromptFields
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.route
import io.ktor.utils.io.readRemaining
import kotlinx.io.readByteArray

/** The hand-written OpenAPI description of every endpoint, shown by Swagger UI at /admin/docs. */
private val openApiYaml: ByteArray by lazy {
    requireNotNull(AdminDeps::class.java.classLoader.getResourceAsStream("admin/openapi.yaml")) { "admin/openapi.yaml is missing" }.use { it.readBytes() }
}

private const val MAX_BUNDLE_BYTES = 500_000

fun Route.dataRoutes(d: AdminDeps) {
    val lr = d.listenRepeat

    get("/session") { call.admin(d) { who -> call.respond(SessionResponse(who.email, who.expiresAt.epochSecond)) } }
    get("/features") { call.admin(d) { call.respond(listOfNotNull(lr.card(), d.listening?.card(), d.speaking?.card()) + d.exercises?.cards().orEmpty()) } }
    get("/system") { call.admin(d) { call.respond(d.system()) } }
    get("/openapi.yaml") { call.admin(d) { call.respondBytes(openApiYaml, ContentType.parse("application/yaml")) } }

    get("/audit") {
        call.admin(d) {
            val q = call.request.queryParameters
            val page = d.audit.list(q["page"]?.toIntOrNull() ?: 1, q["pageSize"]?.toIntOrNull() ?: 50, q["action"]?.take(64))
            call.respond(AuditPageDto(page.items.map { AuditEntryDto(it.id, it.at.toString(), it.actor, it.action, it.target, it.detail, it.ip) }, page.total, page.page, page.pageSize))
        }
    }

    d.listening?.let { la ->
        route("/listening") {
            get("/tests") { call.admin(d) { call.respond(la.tests()) } }
            get("/passages") { call.admin(d) { call.respond(la.passages()) } }
            get("/unused-files") { call.admin(d) { call.respond(la.unusedFiles()) } }
            delete("/unused-files") { call.admin(d) { who -> call.respond(la.deleteUnusedFiles(who.email, call.clientIp())) } }

            post("/import") {
                call.adminOrImportToken(d) { actor ->
                    val form = call.readBundleForm()
                    val bundle = form.bundle ?: throw AdminException(AdminStatus.BadRequest, "Choose listening.json")
                    call.respond(HttpStatusCode.Created, la.import(actor, call.clientIp(), bundle, form.audio, form.status, form.images))
                }
            }

            get("/passages/{id}") { call.admin(d) { call.respond(la.passageDetail(call.contentId())) } }
            post("/passages") {
                call.admin(d) { who ->
                    val form = call.readBundleForm()
                    val bundle = form.bundle ?: throw AdminException(AdminStatus.BadRequest, "Send the recording")
                    call.respond(HttpStatusCode.Created, la.savePassage(who.email, call.clientIp(), null, bundle, form.audio))
                }
            }
            put("/passages/{id}") {
                call.admin(d) { who ->
                    val id = call.contentId()
                    val form = call.readBundleForm()
                    val bundle = form.bundle ?: throw AdminException(AdminStatus.BadRequest, "Send the recording")
                    call.respond(la.savePassage(who.email, call.clientIp(), id, bundle, form.audio))
                }
            }
            delete("/passages/{id}") {
                call.admin(d) { who ->
                    val id = call.contentId()
                    if (call.request.headers["X-Confirm-Delete"] != id) throw AdminException(AdminStatus.PreconditionFailed, "Type the id to confirm the deletion")
                    call.respond(la.deletePassage(who.email, call.clientIp(), id))
                }
            }

            get("/tests/{id}") { call.admin(d) { call.respond(la.testDetail(call.contentId())) } }
            post("/tests") {
                call.admin(d) { who ->
                    val body = runCatching { call.receive<ListeningTestWrite>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(HttpStatusCode.Created, la.saveTest(who.email, call.clientIp(), null, body))
                }
            }
            put("/tests/{id}") {
                call.admin(d) { who ->
                    val id = call.contentId()
                    val body = runCatching { call.receive<ListeningTestWrite>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(la.saveTest(who.email, call.clientIp(), id, body))
                }
            }
            delete("/tests/{id}") {
                call.admin(d) { who ->
                    val id = call.contentId()
                    if (call.request.headers["X-Confirm-Delete"] != id) throw AdminException(AdminStatus.PreconditionFailed, "Type the id to confirm the deletion")
                    call.respond(la.deleteTest(who.email, call.clientIp(), id))
                }
            }

            patch("/tests/{id}/status") {
                call.adminOrImportToken(d) { actor ->
                    val body = runCatching { call.receive<StatusRequest>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(la.setTestStatus(actor, call.clientIp(), call.contentId(), body.status))
                }
            }

            patch("/passages/{id}/status") {
                call.adminOrImportToken(d) { actor ->
                    val body = runCatching { call.receive<StatusRequest>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(la.setPassageStatus(actor, call.clientIp(), call.contentId(), body.status))
                }
            }
        }
    }

    d.users?.let { ua ->
        route("/users") {
            get {
                call.admin(d) {
                    val q = call.request.queryParameters
                    call.respond(ua.list(q["q"].orEmpty(), q["page"]?.toIntOrNull() ?: 1, q["pageSize"]?.toIntOrNull() ?: 25))
                }
            }
            get("/{userId}") { call.admin(d) { who -> call.respond(ua.detail(who.email, call.clientIp(), call.parameters["userId"].orEmpty())) } }
            put("/{userId}/suspended") {
                call.admin(d) { who ->
                    val body = runCatching { call.receive<SuspendRequest>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(ua.setSuspended(who.email, call.clientIp(), call.parameters["userId"].orEmpty(), body.suspended))
                }
            }
            post("/{userId}/delete") {
                call.admin(d) { who ->
                    val body = runCatching { call.receive<DeleteUserRequest>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    ua.delete(who.email, call.clientIp(), call.parameters["userId"].orEmpty(), body.confirmEmail)
                    call.respond(HttpStatusCode.NoContent)
                }
            }
        }
    }

    d.plans?.let { pa ->
        route("/plans") {
            get { call.admin(d) { call.respond(pa.overview()) } }
            get("/limits") { call.admin(d) { call.respond(pa.freeLimits()) } }
            put("/limits") {
                call.admin(d) { who ->
                    val body = runCatching { call.receive<app.examelon.shared.api.PlanLimits>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(pa.setFreeLimits(who.email, call.clientIp(), body))
                }
            }
            get("/by-email") { call.admin(d) { call.respond(pa.lookupByEmail(call.request.queryParameters["email"].orEmpty())) } }
            get("/{userId}") { call.admin(d) { call.respond(pa.lookup(call.parameters["userId"].orEmpty())) } }
            put("/{userId}") {
                call.admin(d) { who ->
                    val body = runCatching { call.receive<GrantRequest>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(pa.grant(who.email, call.clientIp(), call.parameters["userId"].orEmpty(), body.days, body.note))
                }
            }
            delete("/{userId}") {
                call.admin(d) { who -> call.respond(pa.revoke(who.email, call.clientIp(), call.parameters["userId"].orEmpty())) }
            }
        }
    }

    d.speaking?.let { sa ->
        route("/speaking") {
            get("/prompts") { call.admin(d) { call.respond(sa.prompts()) } }
            get("/prompts/{id}") { call.admin(d) { call.respond(sa.prompt(call.contentId())) } }
            post("/prompts") {
                call.admin(d) { who ->
                    val body = runCatching { call.receive<PromptFields>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(HttpStatusCode.Created, sa.save(who.email, call.clientIp(), null, body))
                }
            }
            put("/prompts/{id}") {
                call.admin(d) { who ->
                    val id = call.contentId()
                    val body = runCatching { call.receive<PromptFields>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(sa.save(who.email, call.clientIp(), id, body))
                }
            }
            post("/prompts/status") {
                call.adminOrImportToken(d) { actor ->
                    val body = runCatching { call.receive<SpeakingBulkStatus>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    body.ids.forEach { if (!app.examelon.server.domain.speaking.SpeakingContent.ID.matches(it)) throw AdminException(AdminStatus.BadRequest, "Invalid id") }
                    call.respond(sa.setStatusBulk(actor, call.clientIp(), body.ids, body.status))
                }
            }
            patch("/prompts/{id}/status") {
                call.adminOrImportToken(d) { actor ->
                    val body = runCatching { call.receive<StatusRequest>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(sa.setStatus(actor, call.clientIp(), call.contentId(), body.status))
                }
            }
            delete("/prompts/{id}") {
                call.admin(d) { who ->
                    val id = call.contentId()
                    if (call.request.headers["X-Confirm-Delete"] != id) throw AdminException(AdminStatus.PreconditionFailed, "Type the id to confirm the deletion")
                    call.respond(sa.delete(who.email, call.clientIp(), id))
                }
            }
            post("/import") {
                call.adminOrImportToken(d) { actor ->
                    // The bundle is text: read at most a little over the limit, so an oversized body is refused without being held whole.
                    val text = call.receiveChannel().readRemaining(MAX_BUNDLE_BYTES + 1L).readByteArray()
                    if (text.size > MAX_BUNDLE_BYTES) throw AdminException(AdminStatus.PayloadTooLarge, "speaking.json is too large")
                    call.respond(HttpStatusCode.Created, sa.import(actor, call.clientIp(), text.decodeToString(), call.request.queryParameters["status"] ?: "draft"))
                }
            }
        }
    }

    d.exercises?.let { ea ->
        route("/exercises") {
            get("/sets") { call.admin(d) { call.respond(ea.sets()) } }
            // The names learners see for each topic (task type), by skill: the dashboard shows them beside the codes.
            get("/task-types") { call.admin(d) { call.respond(TaskTypes.all()) } }
            get("/sets/{id}") { call.admin(d) { call.respond(ea.set(call.contentId()).let { s -> ExerciseSetEditDto(s.id, s.skill.wire, s.title, s.topic, s.level, s.exams, s.instructions, s.passage, s.timeLimitSec, s.items, s.status) }) } }
            post("/sets") {
                call.admin(d) { who ->
                    val body = runCatching { call.receive<SetFields>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(HttpStatusCode.Created, ea.save(who.email, call.clientIp(), null, body).id)
                }
            }
            put("/sets/{id}") {
                call.admin(d) { who ->
                    val body = runCatching { call.receive<SetFields>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(ea.save(who.email, call.clientIp(), call.contentId(), body).id)
                }
            }
            post("/sets/status") {
                call.adminOrImportToken(d) { actor ->
                    val body = runCatching { call.receive<ExerciseBulkStatus>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    body.ids.forEach { if (!ExerciseContent.ID.matches(it)) throw AdminException(AdminStatus.BadRequest, "Invalid id") }
                    call.respond(ea.setStatusBulk(actor, call.clientIp(), body.ids, body.status))
                }
            }
            patch("/sets/{id}/status") {
                call.adminOrImportToken(d) { actor ->
                    val body = runCatching { call.receive<StatusRequest>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                    call.respond(ea.setStatus(actor, call.clientIp(), call.contentId(), body.status))
                }
            }
            delete("/sets/{id}") {
                call.admin(d) { who ->
                    val id = call.contentId()
                    if (call.request.headers["X-Confirm-Delete"] != id) throw AdminException(AdminStatus.PreconditionFailed, "Type the id to confirm the deletion")
                    call.respond(ea.delete(who.email, call.clientIp(), id))
                }
            }
            post("/import") {
                call.adminOrImportToken(d) { actor ->
                    val text = call.receiveChannel().readRemaining(MAX_BUNDLE_BYTES + 1L).readByteArray()
                    if (text.size > MAX_BUNDLE_BYTES) throw AdminException(AdminStatus.PayloadTooLarge, "The bundle is too large")
                    call.respond(HttpStatusCode.Created, ea.import(actor, call.clientIp(), text.decodeToString(), call.request.queryParameters["status"] ?: "draft"))
                }
            }
        }
    }

    route("/listen-repeat") {
        get("/summary") { call.admin(d) { call.respond(lr.summary()) } }
        get("/accents") { call.admin(d) { call.respond(lr.accents()) } }

        get("/clips") {
            call.admin(d) {
                val q = call.request.queryParameters
                val sort = ClipSort.entries.firstOrNull { it.name.equals(q["sort"], ignoreCase = true) } ?: ClipSort.ID
                val page = lr.list(
                    ClipQuery(
                        text = q["q"]?.take(100), accent = q["accent"]?.take(64), length = q["length"]?.lowercase()?.takeIf { it in setOf("short", "medium", "long") },
                        active = q["active"]?.let { it == "true" }.takeIf { q["active"] in setOf("true", "false") },
                        sort = sort, descending = q["dir"] == "desc", page = q["page"]?.toIntOrNull() ?: 1, pageSize = q["pageSize"]?.toIntOrNull() ?: 25,
                    ),
                )
                call.respond(ClipPageDto(page.items, page.total, page.page, page.pageSize))
            }
        }

        post("/clips") {
            call.admin(d) { who ->
                val form = call.readForm()
                val audio = form.file ?: throw AdminException(AdminStatus.BadRequest, "Choose an MP3 file")
                val created = lr.create(
                    who.email, call.clientIp(),
                    NewClip(audio, form.fileName, form.fields["text"].orEmpty(), form.fields["accent"].orEmpty(), form.fields["license"]?.ifBlank { null },
                        form.fields["source"]?.ifBlank { null }, form.fields["allowDuplicateText"] == "true", form.fields["voice"]?.ifBlank { null }),
                )
                call.respond(HttpStatusCode.Created, created)
            }
        }

        patch("/clips/{id}") {
            call.admin(d) { who ->
                val body = runCatching { call.receive<EditRequest>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                call.respond(lr.edit(who.email, call.clientIp(), call.clipId(), body))
            }
        }

        put("/clips/{id}/audio") {
            call.admin(d) { who ->
                val audio = call.readForm().file ?: throw AdminException(AdminStatus.BadRequest, "Choose an MP3 file")
                call.respond(lr.replaceAudio(who.email, call.clientIp(), call.clipId(), audio))
            }
        }

        post("/clips/active") {
            call.admin(d) { who ->
                val body = runCatching { call.receive<BulkActiveRequest>() }.getOrNull() ?: throw AdminException(AdminStatus.BadRequest, "Invalid request")
                body.ids.forEach { requireClipId(it) }
                call.respond(BulkActiveResponse(lr.setActive(who.email, call.clientIp(), body.ids, body.active)))
            }
        }

        delete("/clips/{id}") {
            call.admin(d) { who ->
                val id = call.clipId()
                // Deleting is final, so the id must be typed back in the confirmation header.
                if (call.request.headers["X-Confirm-Delete"] != id) throw AdminException(AdminStatus.PreconditionFailed, "Type the clip id to confirm the deletion")
                call.respond(lr.delete(who.email, call.clientIp(), id))
            }
        }

        post("/refresh") {
            call.admin(d) { who -> call.respond(mapOf("clips" to lr.refreshCatalog(who.email, call.clientIp()))) }
        }
    }
}

private fun requireClipId(id: String) {
    if (!Regex("^[a-z0-9][a-z0-9-]{0,63}$").matches(id)) throw AdminException(AdminStatus.BadRequest, "Invalid clip id")
}

private fun ApplicationCall.clipId(): String = (parameters["id"] ?: "").also(::requireClipId)

private fun ApplicationCall.contentId(): String = (parameters["id"] ?: "").also {
    if (!app.examelon.server.domain.listening.ListeningBundle.ID.matches(it)) throw AdminException(AdminStatus.BadRequest, "Invalid id")
}
