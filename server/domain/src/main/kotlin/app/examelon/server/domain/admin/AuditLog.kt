package app.examelon.server.domain.admin

import app.examelon.server.domain.listenrepeat.Page
import java.time.Instant

data class AuditEntry(val id: Long, val at: Instant, val actor: String, val action: String, val target: String?, val detail: String?, val ip: String?)

/** Append-only record of what admins did. */
interface AuditLog {
    fun record(actor: String, action: String, target: String? = null, detail: String? = null, ip: String? = null)
    fun list(page: Int, pageSize: Int, action: String? = null): Page<AuditEntry>
}
