package app.examelon.server.profile

import app.examelon.server.platform.InvalidInput
import app.examelon.shared.api.ProfileOptions
import app.examelon.shared.api.ProfileRequest
import app.examelon.shared.api.ProfileResponse
import java.time.Clock
import java.time.ZoneOffset

/** The learner's answers about themselves. The rules (which codes are allowed, the minimum age) are the shared ones the app draws its pickers from. */
class ProfileService(private val repository: ProfileRepository, private val clock: Clock = Clock.systemUTC()) {
    fun profileOf(userId: String): ProfileResponse {
        val p = repository.find(userId) ?: return ProfileResponse()
        return ProfileResponse(true, p.nativeLanguage, p.goals, p.targetExam, p.dailyMinutes, p.displayName, p.birthYear, p.country)
    }

    fun save(userId: String, request: ProfileRequest): ProfileResponse {
        val year = clock.instant().atZone(ZoneOffset.UTC).year
        ProfileOptions.problem(request, year)?.let { throw InvalidInput(it) }
        repository.save(userId, request.copy(displayName = ProfileOptions.cleanName(request.displayName)))
        return profileOf(userId)
    }
}
