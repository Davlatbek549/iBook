package com.example.dz

import com.example.dz.core.result.AppResult
import com.example.dz.data.billing.CardBrand
import com.example.dz.data.billing.CardForm
import com.example.dz.data.billing.CardProblem
import com.example.dz.data.billing.FakeStoreAnswer
import com.example.dz.data.billing.FakeStoreBilling
import com.example.dz.data.billing.FakeStoreRequest
import com.example.dz.data.billing.FakeWallet
import com.example.dz.data.billing.PurchaseLedger
import com.example.dz.data.billing.TestCards
import com.example.dz.data.repository.PurchaseRepositoryImpl
import com.example.dz.domain.billing.DzProducts
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StorePurchaseResult
import com.example.dz.domain.model.Author
import com.example.dz.domain.model.Book
import com.example.dz.domain.model.BookRatings
import com.example.dz.domain.model.Category
import com.example.dz.domain.model.PurchaseOutcome
import com.example.dz.domain.repository.BookRepository
import com.example.dz.presentation.payment.fake_checkout.FakeCheckout
import com.example.dz.presentation.payment.fake_checkout.FakeCheckoutStep
import com.example.dz.presentation.payment.purchase_receipt.toPurchaseReceiptUiState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FakeCheckoutTest {
    /** Mid-December 2026, so "12/30" is in the future and "11/26" is past. */
    private val now = 1_797_000_000_000L

    private fun local(user: String = "alice") = FakeLocalDataSource().apply {
        saveUserSession(user, "Alice Reader", "$user@example.com", "token", "refresh", true)
    }

    // ── Test cards ────────────────────────────────────────────────────────────

    @Test fun testCardsAreRecognisedLikeRealOnes() {
        assertEquals(CardBrand.Visa, TestCards.brandOf(TestCards.PAYS))
        assertEquals(CardBrand.Mastercard, TestCards.brandOf("5555 5555 5555 4444"))
        assertEquals(CardBrand.Mastercard, TestCards.brandOf("2223 0031 2200 3222"))
        assertEquals(CardBrand.Humo, TestCards.brandOf("9860 1234 5678 9012"))
        assertEquals(CardBrand.Uzcard, TestCards.brandOf("8600 1234 5678 9012"))
        assertTrue(listOf(TestCards.PAYS, TestCards.DECLINED, TestCards.WAITS).all { TestCards.passesLuhn(TestCards.digits(it)) })
        assertFalse(TestCards.passesLuhn("4242424242424241"))
    }

    @Test fun theNumberDecidesHowAPaymentEnds() {
        assertEquals(FakeStoreAnswer.Pay, TestCards.outcomeOf(TestCards.PAYS))
        assertEquals(FakeStoreAnswer.Decline, TestCards.outcomeOf(TestCards.DECLINED))
        assertEquals(FakeStoreAnswer.Wait, TestCards.outcomeOf(TestCards.WAITS))
    }

    @Test fun theFormSaysWhatIsWrong() {
        val good = CardForm(TestCards.PAYS, "12/30", "123", "Alice Reader")
        assertEquals(emptySet(), TestCards.check(good, now))
        assertEquals(setOf(CardProblem.Number), TestCards.check(good.copy(number = "4242 4242 4242 4241"), now))
        assertEquals(setOf(CardProblem.Expiry), TestCards.check(good.copy(expiry = "11/26"), now))
        assertEquals(setOf(CardProblem.Expiry), TestCards.check(good.copy(expiry = "13/30"), now))
        assertEquals(setOf(CardProblem.Cvc, CardProblem.Holder), TestCards.check(good.copy(cvc = "1", holder = " "), now))
        // Humo and Uzcard are confirmed by SMS, so they need no CVC and no check digit.
        assertEquals(emptySet(), TestCards.check(CardForm("9860 1234 5678 9012", "12/30", "", "Alice"), now))
        assertEquals("4242 4242 42", TestCards.formatNumber("42424242a42"))
        assertEquals("04/29", TestCards.formatExpiry("0429"))
    }

    // ── Wallet ────────────────────────────────────────────────────────────────

    @Test fun walletStartsWithOneCardForEachEnding() {
        val wallet = FakeWallet(local(), now = { now })
        val cards = wallet.cards()
        assertEquals(listOf(FakeStoreAnswer.Pay, FakeStoreAnswer.Decline, FakeStoreAnswer.Wait), cards.map { it.outcome })
        assertEquals("Visa •••• 4242", wallet.defaultCard()?.label)
        assertEquals("Alice Reader", cards.first().holder)
    }

    @Test fun walletKeepsOnlyTheLastFourDigitsAndEachAccountsOwnCards() {
        val local = local("alice")
        val wallet = FakeWallet(local, now = { now })
        val card = wallet.add(CardForm("5555 5555 5555 4444", "12/30", "123", "Alice"), save = true, makeDefault = true)!!
        assertEquals("4444", card.last4)
        assertEquals(card.id, wallet.defaultCard()?.id)
        assertFalse(local.getSetting("test_wallet_alice").contains("5555555555554444"))
        assertFalse(local.getSetting("test_wallet_alice").contains("123"), "the CVC is never kept")

        local.saveUserSession("bob", "Bob", "bob@example.com", "t", "r", true)
        assertEquals(3, wallet.cards().size, "Bob gets his own starting cards")
        local.saveUserSession("alice", "Alice Reader", "alice@example.com", "t", "r", true)
        assertEquals(4, wallet.cards().size)

        wallet.remove(card.id)
        assertEquals("seed-visa", wallet.defaultCard()?.id, "removing the default hands it to another card")
        assertNull(wallet.add(CardForm("1234", "12/30", "123", "Alice"), save = true, makeDefault = true))
    }

    // ── Checkout ──────────────────────────────────────────────────────────────

    private class Trip(val store: FakeStoreBilling, val result: kotlinx.coroutines.Deferred<StorePurchaseResult>, val checkout: FakeCheckout)

    /** Starts buying [productId] and returns the checkout the test store opens for it. */
    private suspend fun TestScope.startBuying(productId: String, wallet: FakeWallet): Trip {
        val store = FakeStoreBilling(now = { now })
        val result = async(start = CoroutineStart.UNDISPATCHED) { store.purchase(productId) }
        val request = store.request.filterIsInstance<FakeStoreRequest.Payment>().first()
        return Trip(store, result, FakeCheckout(request, wallet, now = { now }, processingMillis = 0))
    }

    @Test fun payingWithTheDefaultCardPutsItOnTheReceipt() = runTest {
        val trip = startBuying(DzProducts.book("gutenberg-1342"), FakeWallet(local(), now = { now }))
        assertEquals("Pride and Prejudice", trip.checkout.book?.title)
        trip.checkout.pay()
        val paid = assertIs<StorePurchaseResult.Purchased>(trip.result.await())
        assertEquals("Visa •••• 4242", paid.receipt.paymentLabel)
    }

    @Test fun choosingAnotherCardChangesTheEnding() = runTest {
        val wallet = FakeWallet(local(), now = { now })
        val trip = startBuying(DzProducts.PREMIUM_MONTHLY, wallet)
        trip.checkout.openMethods()
        trip.checkout.choose("seed-uzcard")
        assertEquals("seed-uzcard", wallet.defaultCard()?.id, "the chosen card becomes the default")
        trip.checkout.back()
        assertEquals(FakeCheckoutStep.Confirm, trip.checkout.step)
        trip.checkout.pay()
        assertEquals(StorePurchaseResult.Failed(StoreFailure.PaymentDeclined), trip.result.await())
    }

    @Test fun aNewCardIsCheckedThenPays() = runTest {
        val wallet = FakeWallet(local(), now = { now })
        val trip = startBuying(DzProducts.book("gutenberg-11"), wallet)
        val checkout = trip.checkout
        checkout.startAddingCard(payAfter = true)
        checkout.updateForm(CardForm("4242 4242", "1", "", "Alice"))
        checkout.submitCard()
        assertEquals(setOf(CardProblem.Number, CardProblem.Expiry, CardProblem.Cvc), checkout.problems)
        assertIs<FakeCheckoutStep.CardDetails>(checkout.step)

        checkout.fillTestCard(TestCards.WAITS)
        checkout.saveCard = false
        checkout.submitCard()
        assertEquals(StorePurchaseResult.Pending, trip.result.await())
        assertEquals(3, wallet.cards().size, "an unsaved card is not kept")
    }

    @Test fun editingACardChangesOnlyItsExpiryAndName() = runTest {
        val wallet = FakeWallet(local(), now = { now })
        val trip = startBuying(DzProducts.PREMIUM_YEARLY, wallet)
        val visa = wallet.defaultCard()!!
        trip.checkout.startEditing(visa)
        trip.checkout.updateForm(trip.checkout.form.copy(expiry = "1/1"))
        trip.checkout.submitCard()
        assertEquals(setOf(CardProblem.Expiry), trip.checkout.problems)
        trip.checkout.updateForm(trip.checkout.form.copy(expiry = "0931", holder = "A. Reader"))
        trip.checkout.submitCard()
        assertEquals(FakeCheckoutStep.Methods, trip.checkout.step)
        assertEquals("09/31", wallet.defaultCard()?.expiry)
        assertEquals("A. Reader", wallet.defaultCard()?.holder)
        assertEquals("4242", wallet.defaultCard()?.last4)
        trip.checkout.back()
        trip.checkout.back()
        assertEquals(StorePurchaseResult.Cancelled, trip.result.await(), "backing out of the order cancels it")
    }

    // ── What the store sells ──────────────────────────────────────────────────

    @Test fun onlyTheTestStoresBooksAreForSaleAndABoughtOneIsOwned() = runTest {
        val store = FakeStoreBilling(now = { now })
        val ledger = PurchaseLedger(local())
        val repo = PurchaseRepositoryImpl(store, ledger, Books(Book("gutenberg-1342", "Pride and Prejudice", authors = listOf(Author("a", "Jane Austen")))))
        assertEquals("$4.99", (repo.bookSale("gutenberg-1342") as AppResult.Success).data.price)
        assertNull((repo.bookSale("gutenberg-2701") as AppResult.Success).data.price, "Moby Dick stays free")

        val offer = (repo.bookOffer("gutenberg-1342") as AppResult.Success).data
        val paying = async(start = CoroutineStart.UNDISPATCHED) {
            store.request.filterIsInstance<FakeStoreRequest.Payment>().first().answer(FakeStoreAnswer.Pay, "Visa •••• 4242")
        }
        val outcome = assertIs<PurchaseOutcome.Completed>(repo.buyBook(offer))
        paying.await()
        assertTrue((repo.bookSale("gutenberg-1342") as AppResult.Success).data.owned)
        assertEquals("Visa •••• 4242", outcome.record.toPurchaseReceiptUiState().paymentLabel)
        assertEquals("Visa •••• 4242", ledger.all().single().paymentLabel, "the card survives storage")
    }

    private class Books(private vararg val books: Book) : BookRepository {
        override suspend fun getBookDetails(bookId: String): AppResult<Book> =
            books.firstOrNull { it.id == bookId }?.let { AppResult.Success(it) }
                ?: AppResult.Error(com.example.dz.core.error.AppError.NotFound)
        override suspend fun searchBooks(query: String): AppResult<List<Book>> = AppResult.Success(books.toList())
        override suspend fun getHomeBooks(): AppResult<List<Book>> = AppResult.Success(books.toList())
        override suspend fun getBooksByCategory(categoryId: String): AppResult<List<Book>> = AppResult.Success(emptyList())
        override suspend fun getBookRatings(bookId: String): AppResult<BookRatings?> = AppResult.Success(null)
        override suspend fun getCategories(): AppResult<List<Category>> = AppResult.Success(emptyList())
        override suspend fun getCategoryBookCount(categoryId: String): AppResult<Int> = AppResult.Success(0)
        override suspend fun getBookText(textUrl: String): AppResult<String> = AppResult.Success("")
    }
}
