package com.example.dz.core.error

sealed interface AppError {
    data object Network : AppError

    /**
     * The request ran out of time rather than failing. Distinct from [Network] because the
     * connection is fine and the advice is different: waiting helps, checking the wifi does not.
     * It also says nothing about whether the server did the work — a sign-up that times out may
     * well have created the account.
     */
    data object Timeout : AppError
    data object NotFound : AppError
    data object Unauthorized : AppError
    data class Unknown(val message: String? = null) : AppError

    /**
     * Auth backend rejected the credentials or the account operation. [reason] is specific enough
     * for the UI to show distinct wrong-password / duplicate-email / weak-password states.
     */
    data class Auth(val reason: AuthReason) : AppError

    /**
     * dz-server refused a profile edit for a reason Edit Profile shows against one field rather
     * than as a general failure.
     */
    data class Profile(val reason: ProfileReason) : AppError

    /**
     * dz-server refused a friend request for a reason the screen shows as a state of that one
     * person, not as a failure: already asked, or already friends.
     */
    data class FriendRequest(val reason: FriendRequestReason) : AppError

    /** The server's `FriendErrorCode`, by name. */
    enum class FriendRequestReason {
        AlreadyPending,
        AlreadyFriends,
        SelfRequest,
        InvalidTarget,
    }

    enum class ProfileReason {
        UsernameTaken,
        DateOfBirthLocked,
        GenderLocked,
        InvalidDateOfBirth,

        /** Validation failed on something the app should have caught first. */
        Invalid,

        // Photo and banner uploads. The app crops to the exact size, so the first three mean a
        // bug or a damaged file rather than something the person did.
        ImageUnreadable,
        ImageWrongShape,
        ImageTooSmall,
        ImageTooLarge,

        /** The server has nowhere to keep photos yet (no storage configured). */
        PhotosUnavailable,

        // Changing the email.
        /** The new address is the one the account already has. */
        SameEmail,

        /** Another account already signs in with the new address. */
        EmailTaken,

        /** The current password given for an email change is wrong. */
        WrongPassword,

        /** The code mailed to the new address is wrong, expired or already used. */
        WrongCode,

        /** Too many wrong codes, or another code asked for too soon. */
        TooManyAttempts,
    }

    enum class AuthReason {
        InvalidCredentials,
        EmailAlreadyInUse,
        InvalidEmail,
        WeakPassword,
        UserDisabled,
        TooManyAttempts,
        Unknown
    }
}
