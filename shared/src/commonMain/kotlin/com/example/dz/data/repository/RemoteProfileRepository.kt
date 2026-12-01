package com.example.dz.data.repository

import com.example.dz.core.result.AppResult
import com.example.dz.data.local.LocalDataSource
import com.example.dz.data.mapper.ProfileMapper
import com.example.dz.data.remote.api.ProfileApi
import com.example.dz.data.remote.api.StartEmailChangeRequestDto
import com.example.dz.data.remote.runRemote
import com.example.dz.domain.model.EditableProfile
import com.example.dz.domain.model.ProfileImage
import com.example.dz.domain.model.UsernameAvailability
import com.example.dz.domain.repository.ProfileRepository

class RemoteProfileRepository(
    private val api: ProfileApi,
    private val local: LocalDataSource,
) : ProfileRepository {

    override suspend fun getEditableProfile(): AppResult<EditableProfile> =
        runRemote { ProfileMapper.toDomain(api.profile()) }.remembered()

    override suspend fun saveEditableProfile(profile: EditableProfile): AppResult<EditableProfile> =
        runRemote { ProfileMapper.toDomain(api.updateProfile(ProfileMapper.toRequest(profile))) }.remembered()

    override suspend fun checkUsername(username: String): AppResult<UsernameAvailability> =
        runRemote { ProfileMapper.toDomain(api.usernameAvailability(username)) }

    override suspend fun uploadImage(image: ProfileImage, jpeg: ByteArray): AppResult<EditableProfile> =
        runRemote { ProfileMapper.toDomain(api.uploadImage(image, jpeg)) }.remembered()

    override suspend fun removeImage(image: ProfileImage): AppResult<EditableProfile> =
        runRemote { ProfileMapper.toDomain(api.removeImage(image)) }.remembered()

    override suspend fun startEmailChange(newEmail: String, currentPassword: String?): AppResult<Unit> =
        runRemote { api.startEmailChange(StartEmailChangeRequestDto(newEmail, currentPassword)) }

    override suspend fun confirmEmailChange(code: String): AppResult<EditableProfile> =
        runRemote { ProfileMapper.toDomain(api.confirmEmailChange(code)) }.remembered()

    /**
     * Settings, Profile and Home read the name, email, photo, banner, speciality and visibility from the
     * session on this device, not the server, so whatever the server just answered with is written there
     * too, or those screens would go on showing the old ones. Any read of the profile counts.
     */
    private fun AppResult<EditableProfile>.remembered(): AppResult<EditableProfile> {
        if (this is AppResult.Success) {
            rememberIdentity(data.name, data.email, data.emailVerified)
            local.setUserAvatarUrl(data.avatarUrl)
            local.setUserProfileExtras(data.bannerUrl, data.speciality, data.specialityKind?.name, data.visibility.name)
        }
        return this
    }

    /**
     * Tokens are carried over exactly as they are. The email is the server's when it sent one, so a
     * change made on this device or another shows up everywhere; verified only ever turns on here,
     * since moving to a new address proves it.
     */
    private fun rememberIdentity(name: String, email: String?, emailVerified: Boolean) {
        val userId = local.getUserId() ?: return
        val token = local.getToken() ?: return
        local.saveUserSession(
            userId = userId,
            name = name,
            email = email ?: local.getUserEmail().orEmpty(),
            token = token,
            refreshToken = local.getRefreshToken(),
            emailVerified = local.isEmailVerified() || emailVerified,
        )
    }
}
