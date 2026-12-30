package com.example.dz.data.remote.api

import com.example.dz.core.error.AppError
import com.example.dz.data.remote.FriendRequestBackendException
import com.example.dz.data.remote.dto.ApiErrorDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/**
 * dz-server's `/friends`: who the reader is friends with, what each of them is reading, and the
 * requests waiting on them.
 */
interface SocialApi {
    suspend fun friends(): List<FriendDto>

    /** Answers 404 for anyone who is not an accepted friend, which `runRemote` maps to NotFound. */
    suspend fun friend(friendId: String): FriendDto

    suspend fun friendRequests(): List<FriendRequestDto>

    /** Answers with the requester, now a friend. 404 if the request is not pending for this reader. */
    suspend fun acceptRequest(requestId: String): FriendDto

    /** 204, no body. */
    suspend fun declineRequest(requestId: String)

    /** Real dz accounts the reader has no friendship or pending request with, at most 30. */
    suspend fun suggested(): List<SocialUserDto>

    /** 201. Refusals (already pending, already friends) come back as [FriendRequestBackendException]. */
    suspend fun sendRequest(targetUserId: String): FriendRequestDto

    /**
     * `PATCH /friends/{id}`: sets the reader's own mute or archive for one friend. A null flag is
     * left as it is. Answers with the friend as the reader now sees them; 404 if not friends.
     */
    suspend fun updateFriend(friendId: String, request: UpdateFriendDto): FriendDto

    /** `DELETE /friends/{id}`: 204, ends the friendship for both people. 404 if not friends. */
    suspend fun removeFriend(friendId: String)
}

class KtorSocialApi(private val client: HttpClient, private val baseUrl: String) : SocialApi {

    override suspend fun friends(): List<FriendDto> =
        client.get("$baseUrl/friends").body<FriendsResponseDto>().friends

    override suspend fun friend(friendId: String): FriendDto =
        client.get("$baseUrl/friends/${friendId.encodeURLPathPart()}").body()

    override suspend fun friendRequests(): List<FriendRequestDto> =
        client.get("$baseUrl/friends/requests").body<FriendRequestsResponseDto>().requests

    override suspend fun acceptRequest(requestId: String): FriendDto =
        client.post("$baseUrl/friends/requests/${requestId.encodeURLPathPart()}/accept").body()

    override suspend fun declineRequest(requestId: String) {
        client.post("$baseUrl/friends/requests/${requestId.encodeURLPathPart()}/decline")
    }

    override suspend fun updateFriend(friendId: String, request: UpdateFriendDto): FriendDto =
        client.patch("$baseUrl/friends/${friendId.encodeURLPathPart()}") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    override suspend fun removeFriend(friendId: String) {
        client.delete("$baseUrl/friends/${friendId.encodeURLPathPart()}")
    }

    override suspend fun suggested(): List<SocialUserDto> =
        client.get("$baseUrl/friends/suggested").body<SuggestedUsersResponseDto>().users

    override suspend fun sendRequest(targetUserId: String): FriendRequestDto =
        withFriendRequestErrors {
            client.post("$baseUrl/friends/requests") {
                contentType(ContentType.Application.Json)
                setBody(SendFriendRequestDto(targetUserId))
            }.body()
        }

    /**
     * Turns the server's `FriendErrorCode` refusals into [FriendRequestBackendException], so "already
     * asked" reaches the screen as itself rather than as "check your connection". Anything else is
     * rethrown for `runRemote` to map by status, the way `KtorProfileApi` does for profile edits.
     */
    private suspend fun <T> withFriendRequestErrors(block: suspend () -> T): T =
        try {
            block()
        } catch (error: ResponseException) {
            val code = runCatching { error.response.body<ApiErrorDto>().code }.getOrNull()
            val reason = AppError.FriendRequestReason.entries.firstOrNull { it.name == code }
            throw reason?.let(::FriendRequestBackendException) ?: error
        }
}

/** Wrapped by the server so pagination can be added later without changing the shape. */
@Serializable
data class FriendsResponseDto(val friends: List<FriendDto>)

@Serializable
data class FriendDto(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
    /** No presence tracking exists on the server yet, so today this is always `false`. */
    val isOnline: Boolean = false,
    /** The friend's most recently read unfinished book — progress above 0 and below 100. */
    val currentBook: FriendBookDto? = null,
    /**
     * The reader's own settings for this friend, never the friend's for the reader. Default false
     * so a list cached before the server sent them still reads.
     */
    val muted: Boolean = false,
    val archived: Boolean = false,
)

/** The body of `PATCH /friends/{id}`. Only the flag being changed is sent; nulls are left out. */
@Serializable
data class UpdateFriendDto(
    val muted: Boolean? = null,
    val archived: Boolean? = null,
)

/**
 * The server's `LibraryBookResponse`, cut to what a friend's screen shows. `isFavorite` and
 * `addedAt` are sent too and ignored.
 */
@Serializable
data class FriendBookDto(
    val bookId: String,
    val title: String,
    val author: String? = null,
    val coverUrl: String? = null,
    val description: String? = null,
    val textUrl: String? = null,
    val isFree: Boolean = true,
    val progressPercent: Int = 0,
    val lastReadAt: Instant? = null,
)

@Serializable
data class FriendRequestsResponseDto(val requests: List<FriendRequestDto>)

@Serializable
data class FriendRequestDto(
    val id: String,
    val fromUser: SocialUserDto,
    val createdAt: Instant,
)

/** The server's `FriendSummary`: the least it says about another reader. */
@Serializable
data class SocialUserDto(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
)

@Serializable
data class SuggestedUsersResponseDto(val users: List<SocialUserDto>)

@Serializable
data class SendFriendRequestDto(val targetUserId: String)
