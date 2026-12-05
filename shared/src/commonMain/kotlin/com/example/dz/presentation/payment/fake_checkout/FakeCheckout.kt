package com.example.dz.presentation.payment.fake_checkout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.dz.core.time.currentEpochMillis
import com.example.dz.data.billing.CardForm
import com.example.dz.data.billing.CardProblem
import com.example.dz.data.billing.FakeBook
import com.example.dz.data.billing.FakeCard
import com.example.dz.data.billing.FakeStoreAnswer
import com.example.dz.data.billing.FakeStoreBilling
import com.example.dz.data.billing.FakeStoreRequest
import com.example.dz.data.billing.FakeWallet
import com.example.dz.data.billing.TestCards
import com.example.dz.domain.billing.StoreProduct
import com.example.dz.domain.billing.addTo
import kotlinx.coroutines.delay

sealed interface FakeCheckoutStep {
    /** The order, its price, and the card paying: the handoff's "confirm order". */
    data object Confirm : FakeCheckoutStep

    /** Saved cards, which one is the default, and adding one: "payment methods". */
    data object Methods : FakeCheckoutStep

    /**
     * "Card details": adding a card when [editing] is null, otherwise changing a saved one's expiry
     * and name. With [payAfter], the new card pays for this order as soon as it is accepted.
     */
    data class CardDetails(val editing: FakeCard? = null, val payAfter: Boolean = false) : FakeCheckoutStep
}

/**
 * One trip through the test store's checkout, from the app's "Buy" to the store's answer. Debug
 * builds only: release builds show Apple's or Google's own payment sheet instead.
 *
 * The card that pays decides the answer (see [TestCards]); backing out of the first step cancels.
 */
class FakeCheckout(
    val request: FakeStoreRequest.Payment,
    private val wallet: FakeWallet,
    private val now: () -> Long = ::currentEpochMillis,
    /** A beat of "processing", so paying does not look like nothing happened. */
    private val processingMillis: Long = 900,
) {
    val product: StoreProduct get() = request.product

    /** The test store's book this pays for; null for Premium. */
    val book: FakeBook? = FakeStoreBilling.bookFor(request.product.id)

    /** When a free trial started now would end, i.e. the first day the store charges. */
    val trialEndsAtMillis: Long? = request.product.freeTrial?.addTo(now())

    var step: FakeCheckoutStep by mutableStateOf(FakeCheckoutStep.Confirm)
        private set
    var cards: List<FakeCard> by mutableStateOf(wallet.cards())
        private set
    var selectedCardId: String? by mutableStateOf(wallet.defaultCard()?.id)
        private set
    var receiptsByEmail: Boolean by mutableStateOf(wallet.receiptsByEmail)
        private set
    var form: CardForm by mutableStateOf(CardForm())
        private set

    /** Shown only after a try to save, so a half-typed number is not called wrong. */
    var problems: Set<CardProblem> by mutableStateOf(emptySet())
        private set
    var saveCard: Boolean by mutableStateOf(true)
    var isProcessing: Boolean by mutableStateOf(false)
        private set

    /** A card used once without saving it. */
    private var oneOffCard: FakeCard? = null

    /** The card paying for this order. */
    val selectedCard: FakeCard?
        get() = cards.firstOrNull { it.id == selectedCardId } ?: oneOffCard?.takeIf { it.id == selectedCardId }

    /** The way back from each step; out of the first one, the order is cancelled. */
    fun back() {
        if (isProcessing) return
        when (val current = step) {
            FakeCheckoutStep.Confirm -> request.answer(FakeStoreAnswer.Cancel)
            FakeCheckoutStep.Methods -> step = FakeCheckoutStep.Confirm
            is FakeCheckoutStep.CardDetails ->
                step = if (current.payAfter) FakeCheckoutStep.Confirm else FakeCheckoutStep.Methods
        }
    }

    fun openMethods() {
        step = FakeCheckoutStep.Methods
    }

    /** Picks [cardId] to pay this order and makes it the default, as tapping a card in the list does. */
    fun choose(cardId: String) {
        wallet.setDefault(cardId)
        refresh()
        selectedCardId = cardId
    }

    fun startAddingCard(payAfter: Boolean = false) {
        form = CardForm(holder = cards.firstOrNull()?.holder.orEmpty())
        problems = emptySet()
        saveCard = true
        step = FakeCheckoutStep.CardDetails(editing = null, payAfter = payAfter)
    }

    fun startEditing(card: FakeCard) {
        form = CardForm(expiry = TestCards.digits(card.expiry), holder = card.holder)
        problems = emptySet()
        step = FakeCheckoutStep.CardDetails(editing = card)
    }

    /**
     * Takes what was typed. The number, expiry and CVC are kept as bare digits; the card form
     * draws the spaces and the slash, so the cursor never jumps.
     */
    fun updateForm(next: CardForm) {
        form = next.copy(
            number = TestCards.digits(next.number).take(19),
            expiry = TestCards.digits(next.expiry).take(4),
            cvc = TestCards.digits(next.cvc).take(4),
        )
        if (problems.isNotEmpty()) problems = currentProblems()
    }

    /** Fills the form with a test card: the quick way to try each ending. */
    fun fillTestCard(number: String) {
        updateForm(form.copy(number = number, expiry = "12/30", cvc = "123", holder = form.holder.ifBlank { "Test reader" }))
    }

    fun changeReceiptsByEmail(on: Boolean) {
        wallet.receiptsByEmail = on
        receiptsByEmail = on
    }

    /** Saves the card details; a new card pays straight away when the step says so. */
    suspend fun submitCard() {
        val details = step as? FakeCheckoutStep.CardDetails ?: return
        val editing = details.editing
        if (editing != null) {
            // The number is not typed again when editing, so only what can change is checked.
            problems = currentProblems().intersect(setOf(CardProblem.Expiry, CardProblem.Holder))
            if (problems.isNotEmpty()) return
            wallet.edit(editing.id, form.expiry, form.holder)
            refresh()
            step = FakeCheckoutStep.Methods
            return
        }
        problems = currentProblems()
        if (problems.isNotEmpty()) return
        val card = wallet.add(form, save = saveCard, makeDefault = true) ?: return
        if (!saveCard) oneOffCard = card
        refresh()
        selectedCardId = card.id
        if (details.payAfter) pay(card) else step = FakeCheckoutStep.Methods
    }

    fun removeCard(card: FakeCard) {
        wallet.remove(card.id)
        refresh()
        if (selectedCardId == card.id) selectedCardId = wallet.defaultCard()?.id
        step = FakeCheckoutStep.Methods
    }

    /** Pays with the selected card, or asks for one first when there is none. */
    suspend fun pay() {
        if (isProcessing) return
        val card = selectedCard ?: return startAddingCard(payAfter = true)
        pay(card)
    }

    private suspend fun pay(card: FakeCard) {
        isProcessing = true
        delay(processingMillis)
        request.answer(card.outcome, card.label)
    }

    private fun currentProblems(): Set<CardProblem> = TestCards.check(form, now())

    private fun refresh() {
        cards = wallet.cards()
    }
}
