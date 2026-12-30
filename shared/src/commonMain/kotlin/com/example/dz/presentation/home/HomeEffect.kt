package com.example.dz.presentation.home

sealed interface HomeEffect {
    data class NavigateToBook(val bookId: String) : HomeEffect
    data class NavigateToReading(val bookId: String) : HomeEffect
    data object NavigateToFriends : HomeEffect
    data class NavigateToChat(val friendId: String) : HomeEffect
    data class NavigateToFriendDetail(val friendId: String) : HomeEffect
    data object NavigateToGoal : HomeEffect
    data class NavigateToCategory(val categoryId: String) : HomeEffect
    data object NavigateToProfile : HomeEffect
}
