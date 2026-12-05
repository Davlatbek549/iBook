package com.example.dz.data.repository

import com.example.dz.core.error.AppError
import com.example.dz.core.result.AppResult
import com.example.dz.data.billing.PurchaseLedger
import com.example.dz.data.billing.recordedIn
import com.example.dz.domain.billing.DzProducts
import com.example.dz.domain.billing.StoreBilling
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.model.BookOffer
import com.example.dz.domain.model.BookSale
import com.example.dz.domain.model.PurchaseOutcome
import com.example.dz.domain.model.PurchaseRecord
import com.example.dz.domain.model.PurchasedItem
import com.example.dz.domain.repository.BookRepository
import com.example.dz.domain.repository.PurchaseRepository

class PurchaseRepositoryImpl(
    private val billing: StoreBilling,
    private val ledger: PurchaseLedger,
    private val books: BookRepository,
) : PurchaseRepository {

    override val store: StoreName? get() = billing.store

    override suspend fun bookOffer(bookId: String): AppResult<BookOffer> {
        val book = when (val result = books.getBookDetails(bookId)) {
            is AppResult.Success -> result.data
            is AppResult.Error -> return result
        }
        val owned = ownsBook(bookId)
        val product = if (owned) {
            null
        } else {
            when (val result = billing.products(listOf(DzProducts.book(bookId)))) {
                is AppResult.Success -> result.data.firstOrNull()
                is AppResult.Error -> return result
            }
        }
        return AppResult.Success(BookOffer(book, product, owned, billing.store))
    }

    override suspend fun bookSale(bookId: String): AppResult<BookSale> {
        if (ownsBook(bookId)) return AppResult.Success(BookSale(price = null, owned = true))
        return when (val result = billing.products(listOf(DzProducts.book(bookId)))) {
            is AppResult.Success -> AppResult.Success(BookSale(price = result.data.firstOrNull()?.displayPrice, owned = false))
            is AppResult.Error -> result
        }
    }

    private fun ownsBook(bookId: String): Boolean =
        ledger.all().any { (it.item as? PurchasedItem.Book)?.bookId == bookId }

    override suspend fun buyBook(offer: BookOffer): PurchaseOutcome {
        val store = billing.store ?: return PurchaseOutcome.Failed(StoreFailure.Unavailable)
        val product = offer.product ?: return PurchaseOutcome.Failed(StoreFailure.NotForSale)
        val book = offer.book
        return billing.purchase(product.id).recordedIn(ledger) { receipt ->
            PurchaseRecord(
                orderId = receipt.orderId,
                productId = product.id,
                item = PurchasedItem.Book(
                    bookId = book.id,
                    title = book.title,
                    author = book.authors.firstOrNull()?.name.orEmpty(),
                    coverUrl = book.coverUrl,
                ),
                price = product.displayPrice,
                purchasedAtMillis = receipt.purchasedAtMillis,
                store = store,
                paymentLabel = receipt.paymentLabel,
            )
        }
    }

    override suspend fun history(): AppResult<List<PurchaseRecord>> = AppResult.Success(ledger.all())

    override suspend fun purchase(orderId: String): AppResult<PurchaseRecord> =
        ledger.all().firstOrNull { it.orderId == orderId }
            ?.let { AppResult.Success(it) }
            ?: AppResult.Error(AppError.NotFound)

    /**
     * Only Premium plans come back for now: the store's product list says enough to rebuild one.
     * A book's receipt names a product, not a book, so books wait for dz-server, which will keep
     * that link.
     */
    override suspend fun restore(): AppResult<Int> {
        val receipts = when (val result = billing.restore()) {
            is AppResult.Success -> result.data
            is AppResult.Error -> return result
        }
        val store = billing.store ?: return AppResult.Success(0)
        val known = ledger.all().map { it.orderId }.toSet()
        val missing = receipts.filter { it.orderId !in known && DzProducts.isPremium(it.productId) }
        if (missing.isEmpty()) return AppResult.Success(0)

        val plans = when (val result = billing.products(missing.map { it.productId }.distinct())) {
            is AppResult.Success -> result.data.associateBy { it.id }
            is AppResult.Error -> return result
        }
        var restored = 0
        for (receipt in missing) {
            val plan = plans[receipt.productId] ?: continue
            val period = plan.billingPeriod ?: continue
            ledger.add(
                PurchaseRecord(
                    orderId = receipt.orderId,
                    productId = receipt.productId,
                    item = PurchasedItem.Premium(billingPeriod = period, freeTrial = receipt.freeTrial),
                    price = plan.displayPrice,
                    purchasedAtMillis = receipt.purchasedAtMillis,
                    store = store,
                    paymentLabel = receipt.paymentLabel,
                )
            )
            restored++
        }
        return AppResult.Success(restored)
    }
}
