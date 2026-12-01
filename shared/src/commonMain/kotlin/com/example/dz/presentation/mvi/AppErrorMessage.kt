package com.example.dz.presentation.mvi

import com.example.dz.core.common.AppConstants
import com.example.dz.core.error.AppError

internal fun AppError.toPresentationMessage(): String =
    when (this) {
        AppError.Network -> "Could not load data. Check your connection and try again."
        // Deliberately does not blame the connection, and does not claim the request failed:
        // the server may have finished the work after the app stopped waiting.
        AppError.Timeout ->
            "The server is taking longer than usual. Give it a moment and try again."
        AppError.NotFound -> "We could not find that item."
        AppError.Unauthorized -> "Please sign in to continue."
        is AppError.Unknown -> message ?: "Something went wrong."
        is AppError.Auth -> when (reason) {
            AppError.AuthReason.InvalidCredentials -> "Email or password is incorrect."
            AppError.AuthReason.EmailAlreadyInUse -> "An account with this email already exists."
            AppError.AuthReason.InvalidEmail -> "Please enter a valid email address."
            AppError.AuthReason.WeakPassword ->
                "Password is too short. Use at least ${AppConstants.PASSWORD_MIN_LENGTH} characters."
            AppError.AuthReason.UserDisabled -> "This account has been disabled."
            AppError.AuthReason.TooManyAttempts -> "Too many attempts. Please try again later."
            AppError.AuthReason.Unknown -> "Sign-in failed. Please try again."
        }
        is AppError.Profile -> when (reason) {
            AppError.ProfileReason.UsernameTaken -> "That username is taken. Try another one."
            AppError.ProfileReason.DateOfBirthLocked ->
                "Your date of birth is already set. Contact support to change it."
            AppError.ProfileReason.GenderLocked -> "Your gender is already set. Contact support to change it."
            AppError.ProfileReason.InvalidDateOfBirth -> "Check the year of your date of birth."
            AppError.ProfileReason.Invalid -> "Something in your profile isn't valid. Check it and try again."
            AppError.ProfileReason.ImageUnreadable,
            AppError.ProfileReason.ImageWrongShape,
            AppError.ProfileReason.ImageTooSmall -> "That picture couldn't be used. Try another one."
            AppError.ProfileReason.ImageTooLarge -> "That picture is too large. Try a smaller one."
            AppError.ProfileReason.PhotosUnavailable -> "Photos can't be saved yet. Try again later."
            AppError.ProfileReason.SameEmail -> "That's already your email."
            AppError.ProfileReason.EmailTaken -> "Another account already uses that email."
            AppError.ProfileReason.WrongPassword -> "That password isn't right."
            AppError.ProfileReason.WrongCode -> "That code isn't right. Check it, or send a new one."
            AppError.ProfileReason.TooManyAttempts -> "Too many tries. Wait a minute, then send a new code."
        }
        is AppError.FriendRequest -> when (reason) {
            AppError.FriendRequestReason.AlreadyPending -> "A friend request is already waiting between you two."
            AppError.FriendRequestReason.AlreadyFriends -> "You're already friends."
            AppError.FriendRequestReason.SelfRequest,
            AppError.FriendRequestReason.InvalidTarget -> "That reader couldn't be added."
        }
    }
