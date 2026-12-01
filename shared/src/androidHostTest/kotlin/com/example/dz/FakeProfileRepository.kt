package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.EditableProfile
import com.example.dz.domain.model.ProfileImage
import com.example.dz.domain.model.UsernameAvailability
import com.example.dz.domain.repository.ProfileRepository

/**
 * The server's `/users/me`, answering reads with [answer]. Unreachable by default, which is what a
 * screen that only refreshes in the background should shrug off. Profile writes are not part of the
 * tests that use it; an email change answers with [startAnswer] and [confirmAnswer], and is recorded
 * in [emailChangeCalls].
 */
class FakeProfileRepository(
    var answer: AppResult<EditableProfile> = AppResult.Error(AppError.Network),
    var startAnswer: AppResult<Unit> = AppResult.Success(Unit),
    var confirmAnswer: AppResult<EditableProfile> = AppResult.Error(AppError.Network),
) : ProfileRepository {
    var reads = 0
        private set

    val emailChangeCalls = mutableListOf<String>()

    override suspend fun getEditableProfile(): AppResult<EditableProfile> {
        reads++
        return answer
    }

    override suspend fun saveEditableProfile(profile: EditableProfile): AppResult<EditableProfile> = error("unused")
    override suspend fun checkUsername(username: String): AppResult<UsernameAvailability> = error("unused")
    override suspend fun uploadImage(image: ProfileImage, jpeg: ByteArray): AppResult<EditableProfile> = error("unused")
    override suspend fun removeImage(image: ProfileImage): AppResult<EditableProfile> = error("unused")

    override suspend fun startEmailChange(newEmail: String, currentPassword: String?): AppResult<Unit> {
        emailChangeCalls += "start $newEmail ${currentPassword ?: "-"}"
        return startAnswer
    }

    override suspend fun confirmEmailChange(code: String): AppResult<EditableProfile> {
        emailChangeCalls += "confirm $code"
        return confirmAnswer
    }
}
