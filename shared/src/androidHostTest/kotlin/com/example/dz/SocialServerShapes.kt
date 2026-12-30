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

    /** What `PATCH /friends/{id}` answers after a mute: the same friend, with the reader's flags. */
    val MAYA_MUTED = """
        {"id":"$MAYA_ID","name":"Maya Okonjo","avatarUrl":null,"isOnline":false,"currentBook":null,
         "muted":true,"archived":false}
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

    const val ME_ID = "e2b7c1d4-9a3f-4e68-b0c5-7d1a6f2e8b93"

    /**
     * The thread with Maya, oldest first. Hers to me was read when I opened the thread (the server
     * marks them read as it answers); mine to her she has not opened yet.
     */
    val MESSAGES = """
        {"messages":[
          {"id":"m-1","senderId":"$MAYA_ID","recipientId":"$ME_ID","text":"Finished The Bear last night.",
           "createdAt":"2026-11-30T21:04:52.118406Z","readAt":"2026-12-01T09:20:03.700012Z"},
          {"id":"m-2","senderId":"$ME_ID","recipientId":"$MAYA_ID","text":"Take the minute.",
           "createdAt":"2026-12-01T09:21:10.004500Z","readAt":null}
        ]}
    """.trimIndent()

    /**
     * `GET /chats`: `ChatsResponse`, one `ChatResponse` per accepted friend. Maya has written twice
     * since I last opened our thread; Sena and I have never written, so `lastMessage` is null.
     */
    val CHATS = """
        {"chats":[
          {"friend":{"id":"$MAYA_ID","name":"Maya Okonjo","avatarUrl":"https://cdn.example.com/u/maya.jpg"},
           "lastMessage":{"id":"m-5","senderId":"$MAYA_ID","recipientId":"$ME_ID","text":"Which chapter?",
             "createdAt":"2026-12-01T09:40:00.000300Z","readAt":null},
           "unreadCount":2},
          {"friend":{"id":"$SENA_ID","name":"Sena Aydin","avatarUrl":null},
           "lastMessage":null,
           "unreadCount":0}
        ]}
    """.trimIndent()

    /** What `POST /messages/{friendId}` answers with, 201. */
    val SENT = """
        {"id":"m-3","senderId":"$ME_ID","recipientId":"$MAYA_ID","text":"Reading it after this one.",
         "createdAt":"2026-12-01T09:30:00.250000Z","readAt":null}
    """.trimIndent()

    /** A blank or over-long text, refused by bean validation. */
    const val MESSAGE_INVALID = """{"code":"ValidationFailed","message":"Message text is required","fieldErrors":{"text":"Message text is required"}}"""

    /** `GET /friends/suggested`: `SuggestedUsersResponse`, a list of `FriendSummary`. */
    val SUGGESTED = """
        {"users":[
          {"id":"$ROSA_ID","name":"Rosa Iqbal","avatarUrl":null},
          {"id":"f1a6c3e8-2b9d-4e7a-a5c0-3d8b6f1e9c24","name":"Tomas Élan","avatarUrl":"https://cdn.example.com/u/tomas.jpg"}
        ]}
    """.trimIndent()

    /** `POST /friends/requests`, 201: the new request, from me. */
    val REQUEST_SENT = """
        {"id":"d9e2b5a7-4c1f-4b83-9e6d-0a7c3f5b2e81","fromUser":{"id":"$ME_ID","name":"Amelia Hart","avatarUrl":null},
         "createdAt":"2026-12-01T10:00:00.000001Z"}
    """.trimIndent()

    // `FriendException` refusals, as `ApiExceptionHandler.handleFriend` writes them.
    const val ALREADY_PENDING = """{"code":"AlreadyPending","message":"A friend request is already pending between you two","fieldErrors":null}"""
    const val ALREADY_FRIENDS = """{"code":"AlreadyFriends","message":"You're already friends with this user","fieldErrors":null}"""
    const val SELF_REQUEST = """{"code":"SelfRequest","message":"You can't send a friend request to yourself","fieldErrors":null}"""
    const val USER_NOT_FOUND = """{"code":"UserNotFound","message":"Profile not found","fieldErrors":null}"""

    /**
     * `GET /notifications`, newest first, as `NotificationService.notify` writes them for a chat
     * message and a friend request — plus a category this build has never heard of.
     */
    val NOTIFICATIONS = """
        {"notifications":[
          {"id":"n-3","category":"Chat","title":"Maya Okonjo","message":"Take the minute.","isRead":false,
           "createdAt":"2026-12-01T09:21:10.010422Z"},
          {"id":"n-2","category":"Friends","title":"New friend request","message":"Rosa Iqbal wants to be friends",
           "isRead":true,"createdAt":"2026-11-30T08:02:11.512930Z"},
          {"id":"n-1","category":"Badges","title":"Something new","message":"A kind the app does not know yet",
           "isRead":false,"createdAt":"2026-11-02T18:40:00Z"}
        ]}
    """.trimIndent()

    /** `PATCH /notifications/n-3/read`: the notification, now read. */
    val NOTIFICATION_READ = """
        {"id":"n-3","category":"Chat","title":"Maya Okonjo","message":"Take the minute.","isRead":true,
         "createdAt":"2026-12-01T09:21:10.010422Z"}
    """.trimIndent()

    const val NOTIFICATION_NOT_FOUND = """{"code":"NotificationNotFound","message":"Notification not found","fieldErrors":null}"""
}
