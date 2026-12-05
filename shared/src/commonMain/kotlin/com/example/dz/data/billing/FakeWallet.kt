package com.example.dz.data.billing

import com.example.dz.core.time.currentEpochMillis
import com.example.dz.core.time.localDate
import com.example.dz.data.local.LocalDataSource
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The test store's saved cards, for debug builds only.
 *
 * Release builds never collect a card: Apple and Google take the payment in their own sheet. This
 * wallet exists so the designed card screens (payment methods, card details, confirm order) can be
 * used end to end with fake cards. Like a real wallet it keeps only the brand, the last four digits
 * and the expiry; the full number is read once, to decide the brand and the test outcome, and dropped.
 */
class FakeWallet(
    private val local: LocalDataSource,
    private val now: () -> Long = ::currentEpochMillis,
) {
    /** Signed-out readers get a wallet that lasts until the app closes. */
    private var signedOut: StoredWallet? = null

    fun cards(): List<FakeCard> = read().cards.map { it.toCard() }

    /** The card the test store charges, and the one Premium "bills to". */
    fun defaultCard(): FakeCard? {
        val wallet = read()
        return (wallet.cards.firstOrNull { it.id == wallet.defaultId } ?: wallet.cards.firstOrNull())?.toCard()
    }

    fun setDefault(cardId: String) = update { wallet ->
        if (wallet.cards.none { it.id == cardId }) wallet else wallet.copy(defaultId = cardId)
    }

    /**
     * Keeps a new card, or null when [form] does not pass [TestCards.check]. A card that is
     * not saved for next time is still returned, so it can pay once.
     */
    fun add(form: CardForm, save: Boolean, makeDefault: Boolean): FakeCard? {
        if (TestCards.check(form, now()).isNotEmpty()) return null
        val digits = TestCards.digits(form.number)
        val card = StoredCard(
            id = "card-${now()}-${read().cards.size}",
            brand = TestCards.brandOf(digits).name,
            last4 = digits.takeLast(4),
            expiry = TestCards.formatExpiry(form.expiry),
            holder = form.holder.trim(),
            outcome = TestCards.outcomeOf(digits).name,
        )
        if (save) {
            update { wallet ->
                wallet.copy(cards = wallet.cards + card, defaultId = if (makeDefault || wallet.cards.isEmpty()) card.id else wallet.defaultId)
            }
        }
        return card.toCard()
    }

    /** Changes what can change on a saved card without its number: the expiry and the name. */
    fun edit(cardId: String, expiry: String, holder: String) = update { wallet ->
        wallet.copy(cards = wallet.cards.map {
            if (it.id == cardId) it.copy(expiry = TestCards.formatExpiry(expiry), holder = holder.trim()) else it
        })
    }

    fun remove(cardId: String) = update { wallet ->
        val left = wallet.cards.filterNot { it.id == cardId }
        wallet.copy(cards = left, defaultId = wallet.defaultId.takeIf { id -> left.any { it.id == id } } ?: left.firstOrNull()?.id)
    }

    var receiptsByEmail: Boolean
        get() = read().receiptsByEmail
        set(value) = update { it.copy(receiptsByEmail = value) }

    private fun read(): StoredWallet {
        val key = key() ?: return signedOut ?: seeded().also { signedOut = it }
        val stored = local.getSetting(key).takeIf { it.isNotBlank() }
            ?.let { runCatching { json.decodeFromString<StoredWallet>(it) }.getOrNull() }
        return stored ?: seeded().also { local.saveSetting(key, json.encodeToString(it)) }
    }

    private fun update(change: (StoredWallet) -> StoredWallet) {
        val next = change(read())
        val key = key()
        if (key == null) signedOut = next else local.saveSetting(key, json.encodeToString(next))
    }

    private fun key(): String? = local.getUserId()?.takeIf { it.isNotBlank() }?.let { "test_wallet_$it" }

    /** Three cards to start with, one for each way a payment can end. */
    private fun seeded(): StoredWallet {
        val holder = local.getUserName()?.takeIf { it.isNotBlank() } ?: "Test reader"
        val cards = listOf(
            StoredCard("seed-visa", CardBrand.Visa.name, "4242", "04/29", holder, FakeStoreAnswer.Pay.name),
            StoredCard("seed-uzcard", CardBrand.Uzcard.name, "0002", "11/28", holder, FakeStoreAnswer.Decline.name),
            StoredCard("seed-humo", CardBrand.Humo.name, "3220", "08/30", holder, FakeStoreAnswer.Wait.name),
        )
        return StoredWallet(cards = cards, defaultId = cards.first().id)
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}

enum class CardBrand(val label: String) {
    Visa("Visa"),
    Mastercard("Mastercard"),
    Humo("Humo"),
    Uzcard("Uzcard"),
    Other("Card"),
}

data class FakeCard(
    val id: String,
    val brand: CardBrand,
    val last4: String,
    val expiry: String,
    val holder: String,
    /** How the test store answers when this card pays. */
    val outcome: FakeStoreAnswer,
) {
    /** "Visa •••• 4242": all a receipt ever shows of a card. */
    val label: String get() = "${brand.label} •••• $last4"
}

/** What the card details form holds, as typed. */
data class CardForm(
    val number: String = "",
    val expiry: String = "",
    val cvc: String = "",
    val holder: String = "",
)

enum class CardProblem { Number, Expiry, Cvc, Holder }

/**
 * Test card numbers, after the convention payment providers use in their sandboxes. Any number
 * that passes the checks pays, except that one ending 0002 is declined and one ending 3220 waits
 * for approval, whatever its brand.
 */
object TestCards {
    const val PAYS = "4242 4242 4242 4242"
    const val DECLINED = "4000 0000 0000 0002"
    const val WAITS = "4000 0000 0000 3220"

    fun digits(input: String): String = input.filter { it in '0'..'9' }

    fun brandOf(number: String): CardBrand {
        val d = digits(number)
        val two = d.take(2).toIntOrNull() ?: -1
        val four = d.take(4).toIntOrNull() ?: -1
        return when {
            d.startsWith("9860") -> CardBrand.Humo
            d.startsWith("8600") || d.startsWith("5614") -> CardBrand.Uzcard
            d.startsWith("4") -> CardBrand.Visa
            two in 51..55 || four in 2221..2720 -> CardBrand.Mastercard
            else -> CardBrand.Other
        }
    }

    /** Uzbekistan's own cards are paid with an SMS code rather than a CVC. */
    fun needsCvc(number: String): Boolean = brandOf(number) !in setOf(CardBrand.Humo, CardBrand.Uzcard)

    fun outcomeOf(number: String): FakeStoreAnswer = when (digits(number).takeLast(4)) {
        "0002" -> FakeStoreAnswer.Decline
        "3220" -> FakeStoreAnswer.Wait
        else -> FakeStoreAnswer.Pay
    }

    /** What is wrong with [form], if anything, as of [nowMillis]. Empty means it can pay. */
    fun check(form: CardForm, nowMillis: Long): Set<CardProblem> = buildSet {
        val d = digits(form.number)
        val brand = brandOf(d)
        val numberOk = when (brand) {
            CardBrand.Humo, CardBrand.Uzcard -> d.length == 16
            else -> d.length in 13..19 && passesLuhn(d)
        }
        if (!numberOk) add(CardProblem.Number)
        if (!expiryOk(form.expiry, nowMillis)) add(CardProblem.Expiry)
        if (needsCvc(d) && digits(form.cvc).length !in 3..4) add(CardProblem.Cvc)
        if (form.holder.isBlank()) add(CardProblem.Holder)
    }

    /** "MM/YY", this month or later. */
    fun expiryOk(expiry: String, nowMillis: Long): Boolean {
        val d = digits(expiry)
        if (d.length != 4) return false
        val month = d.take(2).toInt()
        val year = 2000 + d.takeLast(2).toInt()
        if (month !in 1..12) return false
        val today = localDate(nowMillis)
        return year > today.year || (year == today.year && month >= today.month)
    }

    fun passesLuhn(digits: String): Boolean {
        if (digits.isEmpty()) return false
        var sum = 0
        digits.reversed().forEachIndexed { index, char ->
            var n = char - '0'
            if (index % 2 == 1) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
        }
        return sum % 10 == 0
    }

    /** Groups of four as typed: "4242 4242 42". */
    fun formatNumber(input: String): String = digits(input).take(19).chunked(4).joinToString(" ")

    /** "0429" → "04/29", keeping what has been typed so far. */
    fun formatExpiry(input: String): String {
        val d = digits(input).take(4)
        return if (d.length <= 2) d else d.take(2) + "/" + d.drop(2)
    }
}

@Serializable
private data class StoredWallet(
    val cards: List<StoredCard> = emptyList(),
    val defaultId: String? = null,
    val receiptsByEmail: Boolean = true,
)

@Serializable
private data class StoredCard(
    val id: String,
    val brand: String,
    val last4: String,
    val expiry: String,
    val holder: String,
    val outcome: String,
)

private fun StoredCard.toCard() = FakeCard(
    id = id,
    brand = CardBrand.entries.firstOrNull { it.name == brand } ?: CardBrand.Other,
    last4 = last4,
    expiry = expiry,
    holder = holder,
    outcome = FakeStoreAnswer.entries.firstOrNull { it.name == outcome } ?: FakeStoreAnswer.Pay,
)
