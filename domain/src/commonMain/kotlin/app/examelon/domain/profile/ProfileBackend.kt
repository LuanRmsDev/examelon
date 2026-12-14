package app.examelon.domain.profile

import app.examelon.shared.api.ProfileRequest
import app.examelon.shared.api.ProfileResponse

/** What the app needs from the server about what the learner said about themselves. A fake stands in for it in tests. */
interface ProfileBackend {
    suspend fun profile(): ProfileResponse
    suspend fun save(request: ProfileRequest): ProfileResponse
}
