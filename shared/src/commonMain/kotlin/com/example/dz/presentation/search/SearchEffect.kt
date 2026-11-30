package com.example.dz.presentation.search

sealed interface SearchEffect {
    data class NavigateToBook(val bookId: String) : SearchEffect
}
