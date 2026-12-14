package app.examelon.server.domain.profile

import app.examelon.server.core.InvalidInput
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
        // The name and the year of birth are given once, in the questions after sign-up; later saves keep what is stored.
        val kept = repository.find(userId)
        val fixed = if (kept == null) request.copy(displayName = ProfileOptions.cleanName(request.displayName))
        else request.copy(displayName = kept.displayName, birthYear = kept.birthYear)
        repository.save(userId, fixed)
        return profileOf(userId)
    }
}
