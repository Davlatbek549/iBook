package com.example.dz.core.di

import com.example.dz.core.auth.SessionEnded
import com.example.dz.data.remote.api.ReadingDataApi
import com.example.dz.data.remote.api.KtorReadingDataApi
import com.example.dz.data.remote.api.KtorProfileApi
import com.example.dz.data.remote.api.KtorSocialApi
import com.example.dz.data.remote.api.ChatApi
import com.example.dz.data.remote.api.KtorNotificationApi
import com.example.dz.data.remote.api.NotificationApi
import com.example.dz.data.remote.api.KtorChatApi
import com.example.dz.data.remote.api.SocialApi
import com.example.dz.data.remote.api.ProfileApi
import com.example.dz.data.repository.RemoteProfileRepository
import com.example.dz.domain.repository.ProfileRepository
import com.example.dz.domain.usecase.user.CheckUsernameUseCase
import com.example.dz.domain.usecase.user.GetEditableProfileUseCase
import com.example.dz.domain.usecase.user.SaveEditableProfileUseCase
import com.example.dz.domain.usecase.user.SaveProfileImageUseCase
import com.example.dz.domain.usecase.user.StartEmailChangeUseCase
import com.example.dz.domain.usecase.user.ConfirmEmailChangeUseCase
import com.example.dz.presentation.profile.change_email.ChangeEmailViewModel
import com.example.dz.data.sync.ReadingDataSync
import com.example.dz.data.repository.SyncedLibraryRepository
import com.example.dz.data.repository.SyncedCollectionRepository
import com.example.dz.data.local.CollectionLocalDataSource
import com.example.dz.data.local.GoalLocalDataSource
import com.example.dz.data.local.LibraryLocalDataSource
import com.example.dz.data.local.LocalDataSource
import com.example.dz.data.local.LocalDataSourceImpl
import com.example.dz.data.local.SocialCache
import com.example.dz.data.local.ReviewLocalDataSource
import com.example.dz.data.local.db.createDatabase
import com.example.dz.data.remote.api.ApiConfig
import com.example.dz.data.remote.api.AuthApi
import com.example.dz.data.remote.api.GutendexApi
import com.example.dz.data.remote.api.KtorAuthApi
import com.example.dz.data.remote.api.KtorGutendexApi
import com.example.dz.data.remote.api.KtorOpenLibraryApi
import com.example.dz.data.remote.api.OpenLibraryApi
import com.example.dz.data.remote.api.createAuthHttpClient
import com.example.dz.data.remote.api.createRemoteHttpClient
import com.example.dz.data.repository.RemoteChatRepository
import com.example.dz.data.repository.DownloadRepositoryImpl
import com.example.dz.data.repository.LocalDeviceDataRepository
import com.example.dz.data.repository.LocalSearchHistoryRepository
import com.example.dz.data.repository.LocalCollectionRepository
import com.example.dz.data.repository.LocalGoalRepository
import com.example.dz.data.repository.LocalReaderPreferencesRepository
import com.example.dz.data.repository.LocalReadingPositionRepository
import com.example.dz.data.repository.LocalReviewRepository
import com.example.dz.data.repository.LocalLibraryRepository
import com.example.dz.data.repository.MembershipRepositoryImpl
import com.example.dz.data.repository.PurchaseRepositoryImpl
import com.example.dz.data.billing.FakeStoreBilling
import com.example.dz.data.billing.FakeWallet
import com.example.dz.data.billing.PurchaseLedger
import com.example.dz.data.billing.UnavailableStoreBilling
import com.example.dz.domain.billing.StoreBilling
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.repository.PurchaseRepository
import com.example.dz.presentation.payment.purchase_history.PurchaseHistoryViewModel
import com.example.dz.data.repository.RemoteNotificationRepository
import com.example.dz.data.repository.RemoteAuthRepository
import com.example.dz.data.repository.RemoteBookRepository
import com.example.dz.data.repository.LocalHomeCatalogueRepository
import com.example.dz.domain.repository.HomeCatalogueRepository
import com.example.dz.data.repository.RemoteSocialRepository
import com.example.dz.data.repository.UserRepositoryImpl
import com.example.dz.domain.repository.AuthRepository
import com.example.dz.domain.repository.BookRepository
import com.example.dz.domain.repository.ChatRepository
import com.example.dz.domain.repository.CollectionRepository
import com.example.dz.domain.repository.DeviceDataRepository
import com.example.dz.domain.repository.SearchHistoryRepository
import com.example.dz.domain.repository.DownloadRepository
import com.example.dz.domain.repository.GoalRepository
import com.example.dz.domain.repository.ReaderPreferencesRepository
import com.example.dz.domain.repository.ReadingPositionRepository
import com.example.dz.domain.repository.ReviewRepository
import com.example.dz.domain.repository.LibraryRepository
import com.example.dz.domain.repository.MembershipRepository
import com.example.dz.domain.repository.NotificationRepository
import com.example.dz.domain.repository.SocialRepository
import com.example.dz.domain.repository.UserRepository
import com.example.dz.domain.usecase.account.DeleteAccountUseCase
import com.example.dz.domain.usecase.account.DiscardSignUpUseCase
import com.example.dz.domain.usecase.auth.GetCurrentUserUseCase
import com.example.dz.domain.usecase.auth.LoginUseCase
import com.example.dz.domain.usecase.auth.LogoutUseCase
import com.example.dz.domain.usecase.auth.SignInWithGoogleUseCase
import com.example.dz.domain.usecase.auth.RequestPasswordResetUseCase
import com.example.dz.domain.usecase.auth.ResendVerificationCodeUseCase
import com.example.dz.domain.usecase.auth.ResetPasswordUseCase
import com.example.dz.domain.usecase.auth.SignUpUseCase
import com.example.dz.domain.usecase.auth.VerifyEmailUseCase
import com.example.dz.domain.usecase.book.GetBookContentUseCase
import com.example.dz.domain.usecase.book.GetBookDetailsUseCase
import com.example.dz.domain.usecase.book.GetBookRatingsUseCase
import com.example.dz.domain.usecase.book.GetBooksByCategoryUseCase
import com.example.dz.domain.usecase.book.WarmUpHomeCatalogueUseCase
import com.example.dz.domain.usecase.book.GetCategoriesUseCase
import com.example.dz.domain.usecase.book.GetCategoryBookCountUseCase
import com.example.dz.domain.usecase.book.GetHomeBooksUseCase
import com.example.dz.domain.usecase.book.SearchBooksUseCase
import com.example.dz.domain.usecase.book.DeleteDownloadUseCase
import com.example.dz.domain.usecase.book.DownloadBookUseCase
import com.example.dz.domain.usecase.chat.GetChatsUseCase
import com.example.dz.domain.usecase.chat.GetMessagesUseCase
import com.example.dz.domain.usecase.chat.SendMessageUseCase
import com.example.dz.domain.usecase.collection.CreateCollectionUseCase
import com.example.dz.domain.usecase.collection.DeleteCollectionUseCase
import com.example.dz.domain.usecase.collection.GetCollectionDetailsUseCase
import com.example.dz.domain.usecase.collection.GetCollectionsUseCase
import com.example.dz.domain.usecase.collection.UpdateCollectionUseCase
import com.example.dz.domain.usecase.goal.GetReadingGoalUseCase
import com.example.dz.domain.usecase.goal.RecordReadingSessionUseCase
import com.example.dz.domain.usecase.library.AddToLibraryUseCase
import com.example.dz.domain.usecase.library.GetContinueReadingUseCase
import com.example.dz.domain.usecase.library.GetLibraryBooksUseCase
import com.example.dz.domain.usecase.library.UpdateReadingProgressUseCase
import com.example.dz.domain.usecase.notification.GetNotificationsUseCase
import com.example.dz.domain.usecase.notification.MarkNotificationAsReadUseCase
import com.example.dz.domain.usecase.review.DeleteMyReviewUseCase
import com.example.dz.domain.usecase.review.GetMyReviewUseCase
import com.example.dz.domain.usecase.review.SaveMyReviewUseCase
import com.example.dz.domain.usecase.search.GetRecentSearchesUseCase
import com.example.dz.domain.usecase.search.SaveRecentSearchUseCase
import com.example.dz.domain.usecase.social.GetFriendDetailsUseCase
import com.example.dz.domain.usecase.social.GetFriendsUseCase
import com.example.dz.domain.usecase.social.GetFriendRequestsUseCase
import com.example.dz.domain.usecase.social.AcceptFriendRequestUseCase
import com.example.dz.domain.usecase.social.DeclineFriendRequestUseCase
import com.example.dz.domain.usecase.social.GetSuggestedReadersUseCase
import com.example.dz.domain.usecase.social.SendFriendRequestUseCase
import com.example.dz.domain.usecase.social.SetFriendPreferencesUseCase
import com.example.dz.domain.usecase.social.RemoveFriendUseCase
import com.example.dz.domain.usecase.user.GetProfileUseCase
import com.example.dz.domain.usecase.user.UpdateProfileUseCase
import com.example.dz.presentation.auth.forgot_password.ForgotPasswordViewModel
import com.example.dz.presentation.auth.login.LoginViewModel
import com.example.dz.presentation.auth.sign_up.SignUpViewModel
import com.example.dz.presentation.auth.new_password.NewPasswordViewModel
import com.example.dz.presentation.auth.verification.VerificationPurpose
import com.example.dz.presentation.auth.verification.VerificationViewModel
import com.example.dz.presentation.book.author_detail.AuthorDetailViewModel
import com.example.dz.presentation.book.category_detail.CategoryDetailViewModel
import com.example.dz.presentation.book.pre_purchase.PrePurchaseViewModel
import com.example.dz.presentation.book.review.BookReviewViewModel
import com.example.dz.presentation.collections.details.CollectionDetailsViewModel
import com.example.dz.presentation.collections.edit.CollectionsEditViewModel
import com.example.dz.presentation.collections.list.CollectionsViewModel
import com.example.dz.presentation.goal.GoalViewModel
import com.example.dz.presentation.home.HomeViewModel
import com.example.dz.presentation.notifications.NotificationsViewModel
import com.example.dz.presentation.onboarding.OnboardingViewModel
import com.example.dz.presentation.splash.SplashViewModel
import com.example.dz.presentation.payment.payment_failed.PaymentFailedViewModel
import com.example.dz.presentation.payment.payment_success.PaymentSuccessViewModel
import com.example.dz.presentation.payment.purchase_details.PurchaseDetailsViewModel
import com.example.dz.presentation.payment.purchase_receipt.PurchaseReceiptViewModel
import com.example.dz.presentation.premium_membership.PremiumMembershipViewModel
import com.example.dz.presentation.profile.ProfileViewModel
import com.example.dz.presentation.reading.ReadingViewModel
import com.example.dz.presentation.settings.SettingsViewModel
import com.example.dz.presentation.social.chat.ChatViewModel
import com.example.dz.presentation.social.friend_detail.FriendDetailViewModel
import com.example.dz.presentation.social.friends.FriendListViewModel
import com.example.dz.presentation.social.invite_friends.InviteFriendsViewModel
import com.example.dz.presentation.social.no_friends.NoFriendsViewModel
import com.example.dz.presentation.library.LibraryViewModel
import com.example.dz.presentation.search.SearchViewModel
import com.example.dz.presentation.browse.BrowseViewModel
import com.russhwolf.settings.Settings
import io.ktor.client.HttpClient
import org.koin.core.context.startKoin
import org.koin.core.qualifier.named
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import com.example.dz.presentation.profile.profile_edit.EditProfileViewModel

fun startKoinIfNeeded(useFakeStore: Boolean) {
    if (KoinPlatform.getKoinOrNull() == null) {
        startKoin {
            modules(coreModule, platformModule, billingModule(useFakeStore))
        }
    }
}

/**
 * Who takes payments. Debug builds get the fake store, which asks on screen how each payment ends;
 * release builds sell nothing until Apple In-App Purchase and Google Play Billing are connected.
 */
fun billingModule(useFakeStore: Boolean) = module {
    single<StoreBilling> { if (useFakeStore) FakeStoreBilling() else UnavailableStoreBilling }
    // The test store's saved cards. Never registered in a release build, which collects no card.
    if (useFakeStore) single { FakeWallet(get()) }
}

/** Qualifier for the authenticated app-API client, distinct from the public book client. */
private const val AUTH_HTTP_CLIENT = "authHttpClient"

val coreModule = module {

    // ── Local storage ────────────────────────────────────────────────────────
    single { Settings() }
    single<LocalDataSource> { LocalDataSourceImpl(get()) }

    // ── SQLDelight database (DatabaseDriverFactory + FileStorage come from platformModule) ──
    single { createDatabase(get()) }
    single { LibraryLocalDataSource(get()) }
    single { GoalLocalDataSource(get()) }
    single { CollectionLocalDataSource(get()) }
    single { ReviewLocalDataSource(get()) }

    // ── App backend API (our own dz-server) ─────────────────────────────────
    single { ApiConfig() }
    single { SessionEnded() }
    single(named(AUTH_HTTP_CLIENT)) {
        val sessionEnded = get<SessionEnded>()
        createAuthHttpClient(local = get(), config = get(), onSessionEnded = sessionEnded::report)
    }
    single<AuthApi> {
        val config = get<ApiConfig>()
        KtorAuthApi(client = get(named(AUTH_HTTP_CLIENT)), baseUrl = config.baseUrl)
    }

    // ── Person B — User & Commerce (local / session-backed) ─────────────────
    single<ReadingDataApi> { KtorReadingDataApi(get(named(AUTH_HTTP_CLIENT)), get<ApiConfig>().baseUrl) }
    single { ReadingDataSync(get(), get(), get(), get()) }
    single<AuthRepository> { RemoteAuthRepository(get(), get(), get()) }
    single<UserRepository> { UserRepositoryImpl(get()) }
    single<ProfileApi> { KtorProfileApi(get(named(AUTH_HTTP_CLIENT)), get<ApiConfig>().baseUrl) }
    single<ProfileRepository> { RemoteProfileRepository(get(), get()) }
    factory { GetEditableProfileUseCase(get()) }
    factory { SaveEditableProfileUseCase(get()) }
    factory { CheckUsernameUseCase(get()) }
    factory { SaveProfileImageUseCase(get()) }
    factory { StartEmailChangeUseCase(get()) }
    factory { ConfirmEmailChangeUseCase(get()) }
    single<SocialApi> { KtorSocialApi(get(named(AUTH_HTTP_CLIENT)), get<ApiConfig>().baseUrl) }
    single { SocialCache(get()) }
    single<SocialRepository> { RemoteSocialRepository(get(), get()) }
    single<ChatApi> { KtorChatApi(get(named(AUTH_HTTP_CLIENT)), get<ApiConfig>().baseUrl) }
    single<ChatRepository> { RemoteChatRepository(get(), get(), get()) }
    single<NotificationApi> { KtorNotificationApi(get(named(AUTH_HTTP_CLIENT)), get<ApiConfig>().baseUrl) }
    single<NotificationRepository> { RemoteNotificationRepository(get(), get()) }
    // Payments: the store (see billingModule) takes them; the ledger keeps what was bought.
    single { PurchaseLedger(get()) }
    single<MembershipRepository> { MembershipRepositoryImpl(get(), get()) }
    single<PurchaseRepository> { PurchaseRepositoryImpl(get(), get(), get()) }

    // ── Person A — Book content (remote Gutendex/OpenLibrary) ───────────────
    single<HttpClient> { createRemoteHttpClient() }
    single<GutendexApi> { KtorGutendexApi(get()) }
    single<OpenLibraryApi> { KtorOpenLibraryApi(get()) }
    single<BookRepository> { RemoteBookRepository(get(), get(), get()) }
    single<HomeCatalogueRepository> { LocalHomeCatalogueRepository(get()) }
    single<LibraryRepository> { SyncedLibraryRepository(get(), get()) }
    single<GoalRepository> { LocalGoalRepository(get()) }
    single<ReaderPreferencesRepository> { LocalReaderPreferencesRepository(get()) }
    single<ReadingPositionRepository> { LocalReadingPositionRepository(get(), get()) }
    single<ReviewRepository> { LocalReviewRepository(get()) }
    single<CollectionRepository> { SyncedCollectionRepository(get(), get()) }

    // ── Offline downloads (Phase 3) ──────────────────────────────────────────
    single<DownloadRepository> {
        com.example.dz.data.repository.AccountDownloadRepository(DownloadRepositoryImpl(get(), get(), get()), get())
    }
    single<DeviceDataRepository> { LocalDeviceDataRepository(get(), get(), get(), get(), get(), get()) }
    single<SearchHistoryRepository> { LocalSearchHistoryRepository(get()) }

    factory { EditProfileViewModel(get(), get(), get(), get()) }
    factory { (currentEmail: String, asksPassword: Boolean) ->
        ChangeEmailViewModel(currentEmail, asksPassword, get(), get())
    }
    factory { LoginUseCase(get()) }
    factory { SignUpUseCase(get()) }
    factory { SignInWithGoogleUseCase(get()) }
    factory { VerifyEmailUseCase(get()) }
    factory { ResendVerificationCodeUseCase(get()) }
    factory { RequestPasswordResetUseCase(get()) }
    factory { ResetPasswordUseCase(get()) }
    factory { LogoutUseCase(get()) }
    factory { DeleteAccountUseCase(get(), get()) }
    factory { DiscardSignUpUseCase(get()) }
    factory { GetCurrentUserUseCase(get()) }
    factory { GetProfileUseCase(get(), get()) }
    factory { UpdateProfileUseCase(get()) }

    factory { SearchBooksUseCase(get()) }
    factory { GetHomeBooksUseCase(get()) }
    factory { GetBooksByCategoryUseCase(get()) }
    factory { WarmUpHomeCatalogueUseCase(get()) }
    factory { GetBookDetailsUseCase(get()) }
    factory { GetBookRatingsUseCase(get()) }
    factory { GetMyReviewUseCase(get()) }
    factory { SaveMyReviewUseCase(get()) }
    factory { DeleteMyReviewUseCase(get()) }
    factory { GetCategoriesUseCase(get()) }
    factory { GetCategoryBookCountUseCase(get()) }
    factory { GetRecentSearchesUseCase(get()) }
    factory { SaveRecentSearchUseCase(get()) }
    factory { GetBookContentUseCase(repository = get(), downloadRepository = get()) }
    factory { DownloadBookUseCase(get()) }
    factory { DeleteDownloadUseCase(get()) }

    factory { AddToLibraryUseCase(get()) }
    factory { GetLibraryBooksUseCase(get()) }
    factory { GetContinueReadingUseCase(get()) }
    factory { GetReadingGoalUseCase(get(), get()) }
    factory { RecordReadingSessionUseCase(get()) }
    factory { UpdateReadingProgressUseCase(get()) }

    factory { GetCollectionsUseCase(get()) }
    factory { GetCollectionDetailsUseCase(get()) }
    factory { CreateCollectionUseCase(get()) }
    factory { UpdateCollectionUseCase(get()) }
    factory { DeleteCollectionUseCase(get()) }

    factory { GetFriendsUseCase(get()) }
    factory { GetFriendRequestsUseCase(get()) }
    factory { AcceptFriendRequestUseCase(get()) }
    factory { DeclineFriendRequestUseCase(get()) }
    factory { GetFriendDetailsUseCase(get()) }
    factory { GetSuggestedReadersUseCase(get()) }
    factory { SendFriendRequestUseCase(get()) }
    factory { SetFriendPreferencesUseCase(get()) }
    factory { RemoveFriendUseCase(get()) }

    factory { GetChatsUseCase(get()) }
    factory { GetMessagesUseCase(get()) }
    factory { SendMessageUseCase(get()) }

    factory { GetNotificationsUseCase(get()) }
    factory { MarkNotificationAsReadUseCase(get()) }



    // Presentation MVI stores
    factory { (email: String, passwordJustReset: Boolean, sessionEnded: Boolean) ->
        LoginViewModel(email, passwordJustReset, sessionEnded, get(), get())
    }
    factory { SignUpViewModel(get(), get()) }
    factory { (email: String) -> ForgotPasswordViewModel(email, get()) }
    factory { (email: String, purpose: VerificationPurpose, accountJustCreated: Boolean) ->
        VerificationViewModel(email, purpose, accountJustCreated, get(), get(), get(), get(), get(), get())
    }
    factory { (email: String, code: String) -> NewPasswordViewModel(email, code, get()) }
    factory { HomeViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    factory { LibraryViewModel(get(), get(), get(), get()) }
    factory { SearchViewModel(get(), get(), get(), get()) }
    factory { BrowseViewModel(get(), get()) }
    factory { (authorId: String) -> AuthorDetailViewModel(authorId) }
    factory { (bookId: String) -> PrePurchaseViewModel(bookId, get(), get(), get(), get(), get(), get(), get(), get()) }
    factory { (bookId: String) -> BookReviewViewModel(bookId, get(), get(), get(), get(), get()) }
    factory { (categoryId: String) -> CategoryDetailViewModel(categoryId, get(), get()) }

    factory { CollectionsViewModel(get()) }
    factory { (collectionId: String) -> CollectionDetailsViewModel(collectionId, get(), get(), get()) }
    factory { (collectionId: String) -> CollectionsEditViewModel(collectionId, get(), get(), get(), get(), get()) }

    factory { GoalViewModel(get(), get()) }

    factory { PremiumMembershipViewModel(get(), get()) }

    factory { NotificationsViewModel(get(), get()) }

    factory { SplashViewModel(get(), get(), get()) }
    factory { OnboardingViewModel(get()) }

    factory { (bookId: String) -> PurchaseDetailsViewModel(bookId, get()) }
    factory { (orderId: String) -> PurchaseReceiptViewModel(orderId, get()) }
    factory { PurchaseHistoryViewModel(get()) }
    factory { (orderId: String) -> PaymentSuccessViewModel(orderId, get()) }
    factory { (reason: StoreFailure) -> PaymentFailedViewModel(reason, get<PurchaseRepository>().store) }

    factory { ProfileViewModel(get(), get(), get(), get(), get()) }
    factory { (bookId: String) -> ReadingViewModel(bookId, get(), get(), get(), get(), get(), get(), get(), get()) }
    factory { SettingsViewModel(get(), get(), get(), get(), get()) }

    factory { FriendListViewModel(get(), get(), get(), get(), get(), get(), get()) }
    factory { (friendId: String) -> FriendDetailViewModel(friendId, get()) }
    factory { (friendId: String) -> ChatViewModel(friendId, get(), get(), get()) }
    factory { InviteFriendsViewModel(get(), get()) }
    factory { NoFriendsViewModel(get()) }
}
