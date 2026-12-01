package com.example.dz.data.remote.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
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
