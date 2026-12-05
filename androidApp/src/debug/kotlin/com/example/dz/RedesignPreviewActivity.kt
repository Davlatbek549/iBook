package com.example.dz

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.example.dz.designsystem.theme.DZTheme
import com.example.dz.presentation.book.author_detail.*
import com.example.dz.presentation.payment.purchase_details.*
import com.example.dz.presentation.payment.payment_success.*
import com.example.dz.presentation.payment.payment_failed.*
import com.example.dz.presentation.payment.purchase_receipt.*
import com.example.dz.presentation.premium_membership.PremiumMembershipScreen
import com.example.dz.presentation.premium_membership.premiumPreviewState
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.example.dz.core.result.AppResult
import com.example.dz.domain.model.EditableProfile
import com.example.dz.domain.model.UsernameAvailability
import com.example.dz.domain.repository.ProfileRepository
import com.example.dz.domain.usecase.user.CheckUsernameUseCase
import com.example.dz.domain.usecase.user.GetEditableProfileUseCase
import com.example.dz.domain.usecase.user.SaveEditableProfileUseCase
import com.example.dz.domain.usecase.user.SaveProfileImageUseCase
import com.example.dz.domain.model.ProfileImage
import com.example.dz.presentation.profile.profile_edit.EditProfileScreen
import com.example.dz.presentation.profile.profile_edit.EditProfileViewModel
import com.example.dz.presentation.browse.BrowseEvent
import com.example.dz.presentation.browse.BrowseScreen
import com.example.dz.presentation.browse.BrowseViewModel
import com.example.dz.presentation.search.SearchViewModel
import org.koin.java.KoinJavaComponent.getKoin

/**
 * Debug-only visual fixtures. Launch with --es screen author|details|details-owned|details-off-sale|success|failed|
 * receipt|premium|premium-no-trial|premium-off-sale|membership|membership-trial|edit-profile|browse.
 */
class RedesignPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val screen = intent.getStringExtra("screen") ?: "author"
        val scale = intent.getFloatExtra("fontScale", 1f)
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                DZTheme {
                    when (screen) {
                        "author" -> AuthorsDetailsScreen(AuthorDetailViewModel("preview").uiState.value)
                        "author-empty" -> AuthorsDetailsScreen(AuthorDetailUiState(name = "Jacqueline Woodson", tagline = "Novelist · National Book Award winner",
                            booksCount = "34", readersCount = "212k", averageRating = "4.5", about = "Jacqueline Woodson writes spare, luminous novels about family, memory and belonging. Her work moves between generations with a poet’s ear for what’s left unsaid."))
                        "details" -> PurchaseDetailsScreen(PurchaseDetailsUiState(bookId = "preview", title = "Bestiary", author = "K-Ming Chang", price = "$4.99", store = StoreName.GooglePlay))
                        "details-owned" -> PurchaseDetailsScreen(PurchaseDetailsUiState(bookId = "preview", title = "Bestiary", author = "K-Ming Chang", store = StoreName.GooglePlay, owned = true))
                        "details-off-sale" -> PurchaseDetailsScreen(PurchaseDetailsUiState(bookId = "preview", title = "Bestiary", author = "K-Ming Chang"))
                        "success" -> PurchaseSuccessScreen(PaymentSuccessUiState(orderId = "GPA.3301-4417", bookId = "preview", title = "Bestiary", author = "K-Ming Chang", price = "$4.99", store = StoreName.GooglePlay, isLoading = false))
                        "failed" -> PurchaseFailedScreen(PaymentFailedUiState(StoreFailure.PaymentDeclined, StoreName.GooglePlay))
                        "receipt" -> PurchaseReceiptScreen(PurchaseReceiptUiState(orderId = "GPA.3301-4417-9921", bookId = "preview", title = "Bestiary", author = "K-Ming Chang", price = "$4.99", dateLabel = "15 Aug 2026", store = StoreName.GooglePlay))
                        "premium" -> PremiumMembershipScreen(premiumPreviewState())
                        "premium-no-trial" -> PremiumMembershipScreen(premiumPreviewState(trial = false))
                        "premium-off-sale" -> PremiumMembershipScreen(premiumPreviewState(onSale = false))
                        "membership" -> PremiumMembershipScreen(premiumPreviewState(member = true, trial = false))
                        "membership-trial" -> PremiumMembershipScreen(premiumPreviewState(member = true, trial = true))
                        "edit-profile" -> {
                            val vm = remember {
                                val profiles = InMemoryProfiles()
                                EditProfileViewModel(GetEditableProfileUseCase(profiles), SaveEditableProfileUseCase(profiles), CheckUsernameUseCase(profiles), SaveProfileImageUseCase(profiles))
                            }
                            val state by vm.uiState.collectAsState()
                            EditProfileScreen(uiState = state, onEvent = vm::onEvent)
                        }
                        // Browse with search on the app's real view models, without signing in first.
                        "browse" -> {
                            val browse = remember { getKoin().get<BrowseViewModel>() }
                            val search = remember { getKoin().get<SearchViewModel>() }
                            val browseState by browse.uiState.collectAsState()
                            val searchState by search.uiState.collectAsState()
                            BrowseScreen(
                                uiState = browseState,
                                searchState = searchState,
                                onSearchEvent = search::onEvent,
                                onMoodClick = { browse.onEvent(BrowseEvent.MoodClicked(it)) },
                                onSortClick = { browse.onEvent(BrowseEvent.SortClicked) },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Edit Profile against a profile held in memory, so the form works without an account or server. */
private class InMemoryProfiles : ProfileRepository {
    private var profile = EditableProfile(name = "Amelia Hart", username = "amelia.reads", email = "amelia@hart.co", emailVerified = true, bio = "Slow mornings, long novels")
    override suspend fun getEditableProfile() = AppResult.Success(profile)
    override suspend fun saveEditableProfile(profile: EditableProfile) = AppResult.Success(profile.also { this.profile = it })
    override suspend fun checkUsername(username: String) = AppResult.Success(UsernameAvailability(username, available = true))

    /** Stored as a data URI so Coil can show it back, as it would a server URL. */
    @OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
    override suspend fun uploadImage(image: ProfileImage, jpeg: ByteArray): AppResult<EditableProfile> {
        val url = "data:image/jpeg;base64," + kotlin.io.encoding.Base64.encode(jpeg)
        profile = if (image == ProfileImage.Photo) profile.copy(avatarUrl = url) else profile.copy(bannerUrl = url)
        return AppResult.Success(profile)
    }

    override suspend fun removeImage(image: ProfileImage): AppResult<EditableProfile> {
        profile = if (image == ProfileImage.Photo) profile.copy(avatarUrl = null) else profile.copy(bannerUrl = null)
        return AppResult.Success(profile)
    }

    /** Any code moves the account, so the flow can be walked through without a mailbox. */
    private var pendingEmail: String? = null

    override suspend fun startEmailChange(newEmail: String, currentPassword: String?): AppResult<Unit> {
        pendingEmail = newEmail
        return AppResult.Success(Unit)
    }

    override suspend fun confirmEmailChange(code: String): AppResult<EditableProfile> {
        profile = profile.copy(email = pendingEmail ?: profile.email, emailVerified = true)
        return AppResult.Success(profile)
    }
}
