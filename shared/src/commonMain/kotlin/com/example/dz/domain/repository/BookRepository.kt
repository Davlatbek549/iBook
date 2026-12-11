package com.example.dz.domain.repository

import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.BookRatings
import com.example.dz.domain.model.Category

interface BookRepository {
    suspend fun searchBooks(query: String): AppResult<List<Book>>
    /**
     * Home's Picked for you. Asking while the same request is already on its way joins it rather
     * than sending another, and a recent answer is reused; [getBooksByCategory] does the same. The
     * splash relies on this to start Home's catalogue early (see
     * [com.example.dz.domain.usecase.book.WarmUpHomeCatalogueUseCase]).
     */
    suspend fun getHomeBooks(): AppResult<List<Book>>
    suspend fun getBooksByCategory(categoryId: String): AppResult<List<Book>>
    suspend fun getBookDetails(bookId: String): AppResult<Book>
    /**
     * How other readers scored [bookId], or `null` when nobody has — which includes every Project
     * Gutenberg title, since Gutenberg counts downloads and not opinions.
     */
    suspend fun getBookRatings(bookId: String): AppResult<BookRatings?>

    suspend fun getCategories(): AppResult<List<Category>>

    /**
     * How many books the catalogue files under [categoryId] — the count a genre tile carries.
     * A separate call from [getBooksByCategory] because a tile needs the number, not the books.
     */
    suspend fun getCategoryBookCount(categoryId: String): AppResult<Int>

    /** Fetches the raw plain-text body of a book from its remote [textUrl]. */
    suspend fun getBookText(textUrl: String): AppResult<String>
}
