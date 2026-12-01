package com.example.dz.data.remote.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/** dz-server's `/friends`: who the reader is friends with, and what each of them is reading. */
interface SocialApi {
    suspend fun friends(): List<FriendDto>

    /** Answers 404 for anyone who is not an accepted friend, which `runRemote` maps to NotFound. */
    suspend fun friend(friendId: String): FriendDto
}

class KtorSocialApi(private val client: HttpClient, private val baseUrl: String) : SocialApi {

    override suspend fun friends(): List<FriendDto> =
        client.get("$baseUrl/friends").body<FriendsResponseDto>().friends

    override suspend fun friend(friendId: String): FriendDto =
        client.get("$baseUrl/friends/${friendId.encodeURLPathPart()}").body()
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
