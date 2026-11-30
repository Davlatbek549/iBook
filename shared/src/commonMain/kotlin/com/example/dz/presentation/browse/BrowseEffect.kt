package com.example.dz.presentation.browse

sealed interface BrowseEffect {
    data object NavigateBack : BrowseEffect
    data class NavigateToCategory(val categoryId: String) : BrowseEffect
}
