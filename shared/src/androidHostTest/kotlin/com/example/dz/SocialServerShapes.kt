package com.example.dz

/**
 * dz-server's social responses, written field for field from its DTOs at 227c613:
 * `friends/dto/FriendDtos.kt`, `library/dto/LibraryDtos.kt`, `chat/dto/ChatDtos.kt` and
 * `notifications/dto/NotificationDtos.kt`.
 *
 * Not captured from a running server: that needs Postgres, and neither Docker nor a local Postgres
 * was available when these were written. What is real is how Spring's Jackson writes them: every
 * field, nulls included, and `Instant`s as ISO-8601 strings with the microseconds Postgres
 * `timestamptz` keeps — which is the part a hand-written fixture usually gets wrong. Fields the app
 * ignores (`isFavorite`, `addedAt`) are left in, so a test proves they are tolerated.
 */
internal object SocialServerShapes {

    const val MAYA_ID = "5b1f0a5e-3c55-4d1c-9a57-0f6a2f0f9c11"
    const val SENA_ID = "a7c3e9d2-1b44-4f0e-8d61-2c9b7e5a4f30"

    /** Maya is mid-book, last read at 09:15:30.482913 UTC; Sena has nothing open. */
    val FRIENDS = """
        {"friends":[
          {"id":"$MAYA_ID","name":"Maya Okonjo","avatarUrl":"https://cdn.example.com/u/maya.jpg","isOnline":false,
           "currentBook":{"bookId":"gutenberg-1342","title":"Snow Country","author":"Yasunari Kawabata",
             "coverUrl":"https://covers.example.com/1342.jpg","description":null,"textUrl":"https://www.gutenberg.org/ebooks/1342.txt.utf-8",
             "isFree":true,"isFavorite":false,"progressPercent":55,
             "addedAt":"2026-11-02T18:40:00.120554Z","lastReadAt":"2026-12-01T09:15:30.482913Z"}},
          {"id":"$SENA_ID","name":"Sena Aydin","avatarUrl":null,"isOnline":false,"currentBook":null}
        ]}
    """.trimIndent()

    val MAYA = """
        {"id":"$MAYA_ID","name":"Maya Okonjo","avatarUrl":null,"isOnline":false,
         "currentBook":{"bookId":"gutenberg-1342","title":"Snow Country","author":null,"coverUrl":null,
           "description":null,"textUrl":null,"isFree":true,"isFavorite":true,"progressPercent":12,
           "addedAt":"2026-11-02T18:40:00Z","lastReadAt":null}}
    """.trimIndent()

    /** What `ApiExceptionHandler` answers for a friend that is not one. */
    const val FRIEND_NOT_FOUND = """{"code":"FriendNotFound","message":"Not friends with this user","fieldErrors":null}"""

    const val ROSA_ID = "0e9d4b8a-6f21-4c3e-b5a7-91d2c8e4f6a3"
    const val REQUEST_ID = "c4f8a2e1-7d3b-4a96-8e05-b1f6d9c2a7e8"

    /** One pending request, from Rosa, sent at 08:02:11.5 UTC. */
    val FRIEND_REQUESTS = """
        {"requests":[
          {"id":"$REQUEST_ID","fromUser":{"id":"$ROSA_ID","name":"Rosa Iqbal","avatarUrl":null},
           "createdAt":"2026-12-01T08:02:11.500194Z"}
        ]}
    """.trimIndent()

    /** What accepting Rosa's request answers with: Rosa, now a friend, with nothing open. */
    val ROSA = """{"id":"$ROSA_ID","name":"Rosa Iqbal","avatarUrl":null,"isOnline":false,"currentBook":null}"""

    const val REQUEST_NOT_FOUND = """{"code":"FriendRequestNotFound","message":"Friend request not found","fieldErrors":null}"""
}
