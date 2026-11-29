package com.example.dz

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.EditableProfile
import com.example.dz.domain.model.ProfileImage
import com.example.dz.domain.model.UsernameAvailability
import com.example.dz.domain.repository.ProfileRepository

/**
 * The server's `/users/me`, answering reads with [answer]. Unreachable by default, which is what a
 * screen that only refreshes in the background should shrug off. Writes are not part of the tests
 * that use it.
 */
class FakeProfileRepository(
    var answer: AppResult<EditableProfile> = AppResult.Error(AppError.Network),
) : ProfileRepository {
    var reads = 0
        private set

    override suspend fun getEditableProfile(): AppResult<EditableProfile> {
        reads++
        return answer
    }

    override suspend fun saveEditableProfile(profile: EditableProfile): AppResult<EditableProfile> = error("unused")
    override suspend fun checkUsername(username: String): AppResult<UsernameAvailability> = error("unused")
    override suspend fun uploadImage(image: ProfileImage, jpeg: ByteArray): AppResult<EditableProfile> = error("unused")
    override suspend fun removeImage(image: ProfileImage): AppResult<EditableProfile> = error("unused")
}
