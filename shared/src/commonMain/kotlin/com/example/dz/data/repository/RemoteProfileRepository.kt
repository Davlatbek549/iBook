package com.example.dz.data.repository

import com.example.dz.core.result.AppResult
import com.example.dz.data.local.LocalDataSource
import com.example.dz.data.mapper.ProfileMapper
import com.example.dz.data.remote.api.ProfileApi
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

    /**
     * Settings, Profile and Home read the name, photo, banner, speciality and visibility from the session on
     * this device, not the server, so whatever the server just answered with is written there too,
     * or those screens would go on showing the old ones. Any read of the profile counts.
     */
    private fun AppResult<EditableProfile>.remembered(): AppResult<EditableProfile> {
        if (this is AppResult.Success) {
            rememberName(data.name)
            local.setUserAvatarUrl(data.avatarUrl)
            local.setUserProfileExtras(data.bannerUrl, data.speciality, data.specialityKind?.name, data.visibility.name)
        }
        return this
    }

    /** Tokens and the verified flag are carried over exactly as they are. */
    private fun rememberName(name: String) {
        val userId = local.getUserId() ?: return
        val token = local.getToken() ?: return
        local.saveUserSession(
            userId = userId,
            name = name,
            email = local.getUserEmail().orEmpty(),
            token = token,
            refreshToken = local.getRefreshToken(),
            emailVerified = local.isEmailVerified(),
        )
    }
}
