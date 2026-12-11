package com.example.dz

import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.BookRatings
import com.example.dz.domain.model.Category
import com.example.dz.domain.repository.BookRepository
import com.example.dz.domain.usecase.book.WarmUpHomeCatalogueUseCase

/** A catalogue with nothing in it, for tests of screens that touch the catalogue only in passing. */
internal object EmptyCatalogue : BookRepository {
    override suspend fun searchBooks(query: String): AppResult<List<Book>> = AppResult.Success(emptyList())
    override suspend fun getHomeBooks(): AppResult<List<Book>> = AppResult.Success(emptyList())
    override suspend fun getBooksByCategory(categoryId: String): AppResult<List<Book>> = AppResult.Success(emptyList())
    override suspend fun getBookDetails(bookId: String): AppResult<Book> = AppResult.Success(Book(id = bookId, title = ""))
    override suspend fun getBookRatings(bookId: String): AppResult<BookRatings?> = AppResult.Success(null)
    override suspend fun getCategories(): AppResult<List<Category>> = AppResult.Success(emptyList())
    override suspend fun getCategoryBookCount(categoryId: String): AppResult<Int> = AppResult.Success(0)
    override suspend fun getBookText(textUrl: String): AppResult<String> = AppResult.Success("")
}

/** What the splash starts, with nothing to start: for splash tests that are about where it goes. */
internal fun noCatalogueWarmUp() = WarmUpHomeCatalogueUseCase(EmptyCatalogue)
