package com.example.dz.data.mapper

import com.example.dz.data.remote.api.FriendBookDto
import com.example.dz.data.remote.api.FriendDto
import com.example.dz.data.remote.api.FriendRequestDto
import com.example.dz.data.remote.api.SocialUserDto
import com.example.dz.domain.model.Author
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.Friend
import com.example.dz.domain.model.FriendRequest
import com.example.dz.domain.model.SocialUser

/** Between dz-server's friends JSON and the domain's [Friend]. */
object SocialMapper {

    fun toDomain(dto: FriendDto): Friend = Friend(
        id = dto.id,
        name = dto.name,
        avatarUrl = dto.avatarUrl,
        isOnline = dto.isOnline,
        currentBook = dto.currentBook?.let(::toBook),
        currentBookProgressPercent = dto.currentBook?.progressPercent,
        lastReadAt = dto.currentBook?.lastReadAt,
        muted = dto.muted,
        archived = dto.archived,
    )

    fun toDomain(dto: FriendRequestDto): FriendRequest = FriendRequest(
        id = dto.id,
        from = toDomain(dto.fromUser),
        sentAt = dto.createdAt,
    )

    fun toDomain(dto: SocialUserDto): SocialUser = SocialUser(id = dto.id, name = dto.name, avatarUrl = dto.avatarUrl)

    /** The server sends one author name, or none; the domain keeps a list. */
    private fun toBook(dto: FriendBookDto): Book = Book(
        id = dto.bookId,
        title = dto.title,
        authors = dto.author?.let { listOf(Author(it, it)) }.orEmpty(),
        coverUrl = dto.coverUrl,
        description = dto.description,
        isFree = dto.isFree,
        textUrl = dto.textUrl,
    )
}
