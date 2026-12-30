package com.example.dz.presentation.navigation


import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.savedstate.read
import com.example.dz.core.auth.SessionEnded
import com.example.dz.presentation.book.author_detail.AuthorDetailEffect
import com.example.dz.presentation.book.author_detail.AuthorDetailViewModel
import com.example.dz.presentation.book.author_detail.AuthorsDetailsScreen
import com.example.dz.presentation.book.category_detail.CategoryDetailEffect
import com.example.dz.presentation.book.category_detail.CategoryDetailViewModel
import com.example.dz.presentation.book.category_detail.CategoryDetailScreen
import com.example.dz.presentation.book.pre_purchase.PrePurchaseEffect
import com.example.dz.presentation.book.pre_purchase.PrePurchaseViewModel
import com.example.dz.presentation.book.pre_purchase.PrePurchaseScreen
import com.example.dz.presentation.book.review.BookReviewEffect
import com.example.dz.presentation.book.review.BookReviewViewModel
import com.example.dz.presentation.book.review.BookReviewScreen
import com.example.dz.presentation.social.chat.ChatEffect
import com.example.dz.presentation.social.chat.ChatEvent
import com.example.dz.presentation.social.chat.ChatScreen
import com.example.dz.presentation.social.chat.ChatViewModel
import com.example.dz.presentation.collections.details.CollectionDetails
import com.example.dz.presentation.collections.details.CollectionDetailsEffect
import com.example.dz.presentation.collections.details.CollectionDetailsViewModel
import com.example.dz.presentation.collections.list.CollectionsScreen
import com.example.dz.presentation.collections.list.CollectionsEffect
import com.example.dz.presentation.collections.list.CollectionsViewModel
import com.example.dz.presentation.collections.edit.CollectionsEditScreen
import com.example.dz.presentation.collections.edit.CollectionsEditEffect
import com.example.dz.presentation.collections.edit.CollectionsEditViewModel
import com.example.dz.presentation.social.friends.FriendListEffect
import com.example.dz.presentation.social.friends.FriendListEvent
import com.example.dz.presentation.social.friends.FriendListScreen
import com.example.dz.presentation.social.friends.FriendListViewModel
import com.example.dz.presentation.auth.forgot_password.ForgotPasswordEffect
import com.example.dz.presentation.auth.forgot_password.ForgotPasswordScreen
import com.example.dz.presentation.auth.forgot_password.ForgotPasswordViewModel
import com.example.dz.presentation.social.friend_detail.FriendDetailEffect
import com.example.dz.presentation.social.friend_detail.FriendDetailViewModel
import com.example.dz.presentation.social.friend_detail.FriendScreen
import com.example.dz.presentation.goal.GoalEffect
import com.example.dz.presentation.goal.GoalScreen
import com.example.dz.presentation.goal.GoalViewModel
import com.example.dz.presentation.home.HomeEffect
import com.example.dz.presentation.home.HomeEvent
import com.example.dz.presentation.home.HomeScreen
import com.example.dz.presentation.home.HomeViewModel
import com.example.dz.presentation.social.invite_friends.InviteFriendList2Screen
import com.example.dz.presentation.social.invite_friends.InviteFriendsEffect
import com.example.dz.presentation.social.invite_friends.InviteFriendsViewModel
import com.example.dz.presentation.library.LibraryScreen
import com.example.dz.presentation.library.LibraryEffect
import com.example.dz.presentation.library.LibraryEvent
import com.example.dz.presentation.library.LibraryViewModel
import com.example.dz.presentation.auth.login.LoginEffect
import com.example.dz.presentation.auth.login.LoginScreen
import com.example.dz.presentation.auth.login.LoginViewModel
import com.example.dz.presentation.social.no_friends.NoFriendsEffect
import com.example.dz.presentation.social.no_friends.NoFriendsScreen
import com.example.dz.presentation.social.no_friends.NoFriendsViewModel
import com.example.dz.presentation.notifications.NotificationsEffect
import com.example.dz.presentation.notifications.NotificationsScreen
import com.example.dz.presentation.notifications.NotificationsViewModel
import com.example.dz.presentation.common.SystemBackHandler
import com.example.dz.presentation.onboarding.OnboardingEffect
import com.example.dz.presentation.onboarding.OnboardingScreen
import com.example.dz.presentation.onboarding.OnboardingViewModel
import com.example.dz.presentation.payment.payment_failed.PaymentFailedEffect
import com.example.dz.presentation.payment.payment_failed.PaymentFailedViewModel
import com.example.dz.presentation.payment.payment_failed.PurchaseFailedScreen
import com.example.dz.presentation.payment.payment_success.PaymentSuccessEffect
import com.example.dz.presentation.payment.payment_success.PaymentSuccessViewModel
import com.example.dz.presentation.payment.payment_success.PurchaseSuccessScreen
import com.example.dz.presentation.premium_membership.PremiumMembershipEffect
import com.example.dz.presentation.premium_membership.PremiumMembershipEvent
import com.example.dz.presentation.payment.purchase_history.PurchaseHistoryEffect
import com.example.dz.presentation.payment.purchase_history.PurchaseHistoryScreen
import com.example.dz.presentation.payment.purchase_history.PurchaseHistoryViewModel
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.presentation.premium_membership.PremiumMembershipScreen
import com.example.dz.presentation.premium_membership.PremiumMembershipViewModel
import com.example.dz.presentation.profile.ProfileEffect
import com.example.dz.presentation.profile.ProfileEvent
import com.example.dz.presentation.profile.ProfileScreen
import com.example.dz.presentation.profile.ProfileViewModel
import com.example.dz.presentation.payment.purchase_details.PurchaseDetailsEffect
import com.example.dz.presentation.payment.purchase_details.PurchaseDetailsScreen
import com.example.dz.presentation.payment.purchase_details.PurchaseDetailsViewModel
import com.example.dz.presentation.payment.purchase_receipt.PurchaseReceiptEffect
import com.example.dz.presentation.payment.purchase_receipt.PurchaseReceiptScreen
import com.example.dz.presentation.payment.purchase_receipt.PurchaseReceiptViewModel
import com.example.dz.presentation.reading.ReadingEffect
import com.example.dz.presentation.reading.ReadingScreen
import com.example.dz.presentation.reading.ReadingViewModel
import com.example.dz.presentation.search.SearchEffect
import com.example.dz.presentation.search.SearchEvent
import com.example.dz.presentation.search.SearchViewModel
import com.example.dz.presentation.settings.SettingsEffect
import com.example.dz.presentation.settings.SettingsScreen
import com.example.dz.presentation.settings.SettingsViewModel
import com.example.dz.presentation.auth.sign_up.SignUpEffect
import com.example.dz.presentation.auth.sign_up.SignUpScreen
import com.example.dz.presentation.auth.sign_up.SignUpViewModel
import com.example.dz.presentation.splash.SplashEffect
import com.example.dz.presentation.splash.SplashScreen
import com.example.dz.presentation.splash.SplashViewModel
import com.example.dz.presentation.browse.BrowseEffect
import com.example.dz.presentation.browse.BrowseEvent
import com.example.dz.presentation.browse.BrowseScreen
import com.example.dz.presentation.browse.BrowseViewModel
import com.example.dz.presentation.auth.new_password.NewPasswordEffect
import com.example.dz.presentation.auth.new_password.NewPasswordScreen
import com.example.dz.designsystem.components.organic.OrganicTabBar
import com.example.dz.designsystem.components.organic.organicBackdropSource
import com.example.dz.designsystem.components.organic.rememberOrganicBackdrop
import com.example.dz.presentation.auth.new_password.NewPasswordViewModel
import com.example.dz.presentation.auth.verification.VerificationEffect
import com.example.dz.presentation.auth.verification.VerificationEvent
import com.example.dz.presentation.auth.verification.VerificationPurpose
import com.example.dz.presentation.auth.verification.VerificationScreen
import com.example.dz.presentation.auth.verification.VerificationViewModel
import org.koin.mp.KoinPlatform
import org.koin.core.parameter.parametersOf
import com.example.dz.presentation.profile.change_email.ChangeEmailEffect
import com.example.dz.presentation.profile.change_email.ChangeEmailEvent
import com.example.dz.presentation.profile.change_email.ChangeEmailScreen
import com.example.dz.presentation.profile.change_email.ChangeEmailViewModel
import com.example.dz.presentation.profile.profile_edit.EditProfileEffect
import com.example.dz.presentation.profile.profile_edit.EditProfileEvent
import com.example.dz.presentation.profile.profile_edit.EditProfileScreen
import com.example.dz.presentation.profile.profile_edit.EditProfileViewModel
import com.example.dz.presentation.settings.SettingsEvent

@Composable
fun DZNavGraph() {
    val navController = rememberNavController()
    val currentRoute by navController.currentBackStackEntryAsState()
    val route = currentRoute?.destination?.route

    val bottomBarHiddenRoutes = setOf(
        Routes.SPLASH,
        Routes.ONBOARDING,
        Routes.LOGIN,
        Routes.SIGN_UP,
        Routes.FORGOT_PASSWORD,
        Routes.VERIFICATION,
        Routes.NEW_PASSWORD,
        // Browse, where searching also happens, is pushed from a tab and carries its own way back.
        // It is not a tab itself, so the bar here would show five destinations with none current.
        Routes.BROWSE,
        Routes.PRE_PURCHASE,
        Routes.BOOK_REVIEW,
        Routes.AUTHOR_DETAIL,
        Routes.CATEGORY_DETAIL,
        Routes.COLLECTION_DETAIL,
        Routes.COLLECTIONS_EDIT,
        Routes.GOAL,
        Routes.FRIEND_DETAIL,
        Routes.CHAT,
        Routes.NOTIFICATIONS,
        Routes.INVITE_FRIENDS,
        Routes.NO_FRIENDS,
        Routes.SETTINGS,
        Routes.PREMIUM_MEMBERSHIP,
        Routes.PROFILE_EDIT,
        Routes.CHANGE_EMAIL,
        Routes.READING,
        Routes.PURCHASE_DETAILS,
        Routes.PURCHASE_RECEIPT,
        Routes.PURCHASE_HISTORY,
        Routes.PAYMENT_SUCCESS,
        Routes.PAYMENT_FAILED
    )

    val showBottomBar = route != null && route !in bottomBarHiddenRoutes

    // The server refused to renew the session, which is already cleared on this device. Whatever
    // screen asked can only show "sign in to continue" with a Try again that cannot work, so
    // everything is replaced with sign-in, the address filled in and a word on why.
    val sessionEnded = remember { KoinPlatform.getKoin().get<SessionEnded>() }
    val ending by sessionEnded.pending.collectAsStateWithLifecycle()
    LaunchedEffect(ending) {
        val current = ending ?: return@LaunchedEffect
        if (navController.currentDestination?.route != Routes.LOGIN) {
            navController.navigate(Routes.login(current.email.orEmpty(), sessionEnded = true)) {
                popUpTo(0) { inclusive = true }
            }
        }
        sessionEnded.consume(current)
    }

    /**
     * Switches tabs without growing the back stack.
     *
     * This used to pop up to the graph's start destination, which is Splash — and Splash is popped
     * inclusively the moment a session lands, so by the time anyone touches a tab that `popUpTo`
     * matched nothing and every switch pushed another entry. Four taps around the bar meant four
     * presses of back to leave.
     *
     * Home is the anchor instead: it is the first tab and what every route into the app lands on,
     * so back from any other tab returns to Home, and back from Home leaves. Each tab keeps its own
     * scroll position and stack through save/restore.
     */
    fun navigateBottomTab(selectedRoute: String) {
        navController.navigate(selectedRoute) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val tabBarBackdrop = rememberOrganicBackdrop()

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Routes.SPLASH,
            modifier = Modifier
                .fillMaxSize()
                // Recording the screen into a layer costs something every frame, so only the
                // screens that actually carry the glass bar pay for it. Auth and pushed screens
                // draw straight through.
                .then(
                    if (showBottomBar) {
                        Modifier.organicBackdropSource(tabBarBackdrop)
                    } else {
                        Modifier
                    }
                )
        ) {
            composable(Routes.SPLASH) {
                val splashViewModel = koinViewModel<SplashViewModel>()

                LaunchedEffect(splashViewModel) {
                    splashViewModel.effects.collect { effect ->
                        when (effect) {
                            SplashEffect.NavigateToHome -> navController.navigate(Routes.HOME) {
                                popUpTo(Routes.SPLASH) { inclusive = true }
                            }
                            SplashEffect.NavigateToOnboarding -> navController.navigate(Routes.ONBOARDING) {
                                popUpTo(Routes.SPLASH) { inclusive = true }
                            }
                            SplashEffect.NavigateToLogin -> navController.navigate(Routes.login()) {
                                popUpTo(Routes.SPLASH) { inclusive = true }
                            }
                            is SplashEffect.NavigateToVerification -> navController.navigate(
                                Routes.verification(VerificationPurpose.VerifyEmail, effect.email)
                            ) {
                                popUpTo(Routes.SPLASH) { inclusive = true }
                            }
                        }
                    }
                }

                SplashScreen()
            }

            composable(Routes.ONBOARDING) {
                val onboardingViewModel = koinViewModel<OnboardingViewModel>()

                LaunchedEffect(onboardingViewModel) {
                    onboardingViewModel.effects.collect { effect ->
                        when (effect) {
                            OnboardingEffect.NavigateToSignUp -> navController.navigate(Routes.SIGN_UP) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                            }
                        }
                    }
                }

                OnboardingScreen(onEvent = onboardingViewModel::onEvent)
            }

            composable(
                Routes.LOGIN,
                // Declared with defaults so that navigating with neither still matches this
                // destination — signing out and a session-less splash both do.
                arguments = listOf(
                    navArgument("email") { type = NavType.StringType; defaultValue = "" },
                    navArgument("reset") { type = NavType.BoolType; defaultValue = false },
                    navArgument("ended") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { backStackEntry ->
                val email = backStackEntry.stringArgument("email", "")
                val passwordJustReset = backStackEntry.booleanArgument("reset", false)
                val sessionEnded = backStackEntry.booleanArgument("ended", false)
                val loginViewModel = koinLoginViewModel(email, passwordJustReset, sessionEnded)
                val uiState by loginViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(loginViewModel) {
                    loginViewModel.effects.collect { effect ->
                        when (effect) {
                            LoginEffect.NavigateToHome -> navController.navigate(Routes.HOME) {
                                popUpTo(Routes.LOGIN) { inclusive = true }
                            }
                            // Sign-in stays underneath, so backing out leads somewhere useful:
                            // back to signing in, perhaps as someone else.
                            is LoginEffect.NavigateToVerification -> navController.navigate(
                                Routes.verification(VerificationPurpose.VerifyEmail, effect.email)
                            )
                            is LoginEffect.NavigateToForgotPassword ->
                                navController.navigate(Routes.forgotPassword(effect.email))
                            LoginEffect.NavigateToSignUp -> navController.navigate(Routes.SIGN_UP) {
                                popUpTo(Routes.LOGIN) { inclusive = true }
                            }
                        }
                    }
                }

                LoginScreen(
                    uiState = uiState,
                    onEvent = loginViewModel::onEvent
                )
            }

            composable(Routes.SIGN_UP) {
                val signUpViewModel = koinViewModel<SignUpViewModel>()
                val uiState by signUpViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(signUpViewModel) {
                    signUpViewModel.effects.collect { effect ->
                        when (effect) {
                            SignUpEffect.NavigateToHome -> navController.navigate(Routes.HOME) {
                                popUpTo(0) { inclusive = true }
                            }
                            is SignUpEffect.NavigateToVerification ->
                                navController.navigate(
                                    Routes.verification(
                                        VerificationPurpose.VerifyEmail,
                                        effect.email,
                                        accountJustCreated = effect.accountJustCreated,
                                    )
                                )
                            SignUpEffect.NavigateToLogin -> navController.navigate(Routes.login()) {
                                popUpTo(Routes.SIGN_UP) { inclusive = true }
                            }
                        }
                    }
                }

                SignUpScreen(
                    uiState = uiState,
                    onEvent = signUpViewModel::onEvent
                )
            }

            composable(
                Routes.FORGOT_PASSWORD,
                arguments = listOf(
                    navArgument("email") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { backStackEntry ->
                val forgotPasswordViewModel =
                    koinForgotPasswordViewModel(backStackEntry.stringArgument("email", ""))
                val uiState by forgotPasswordViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(forgotPasswordViewModel) {
                    forgotPasswordViewModel.effects.collect { effect ->
                        when (effect) {
                            is ForgotPasswordEffect.NavigateToVerification ->
                                navController.navigate(
                                    Routes.verification(VerificationPurpose.ResetPassword, effect.email)
                                )
                            ForgotPasswordEffect.NavigateBack -> navController.popBackStack()
                        }
                    }
                }

                ForgotPasswordScreen(
                    uiState = uiState,
                    onEvent = forgotPasswordViewModel::onEvent
                )
            }

            composable(
                Routes.VERIFICATION,
                arguments = listOf(
                    navArgument("created") { type = NavType.BoolType; defaultValue = false },
                ),
            ) { backStackEntry ->
                val email = backStackEntry.stringArgument("email", "")
                val purpose = backStackEntry.stringArgument(
                    "purpose",
                    VerificationPurpose.VerifyEmail.name
                ).toVerificationPurpose()
                val accountJustCreated = backStackEntry.booleanArgument("created", false)
                val verificationViewModel =
                    koinVerificationViewModel(email, purpose, accountJustCreated)
                val uiState by verificationViewModel.uiState.collectAsStateWithLifecycle()

                // Backing out of a sign-up deletes the account the form just made, and the
                // system's back has to go the same way as the arrow. Left to the nav host, it
                // would pop the screen and leave the account behind.
                SystemBackHandler(enabled = accountJustCreated) {
                    verificationViewModel.onEvent(VerificationEvent.BackClicked)
                }

                LaunchedEffect(verificationViewModel) {
                    verificationViewModel.effects.collect { effect ->
                        when (effect) {
                            VerificationEffect.NavigateToHome -> navController.navigate(Routes.HOME) {
                                popUpTo(0) { inclusive = true }
                            }
                            is VerificationEffect.NavigateToNewPassword ->
                                navController.navigate(
                                    Routes.newPassword(effect.email, effect.code)
                                )
                            // Nothing to pop means the splash opened this screen directly, on a
                            // relaunch that found an unverified session. Backing out of that is
                            // giving the session up, which only the view model can do — so it is
                            // handed back rather than left as a button that does nothing.
                            VerificationEffect.NavigateBack ->
                                if (navController.previousBackStackEntry != null) {
                                    navController.popBackStack()
                                } else {
                                    verificationViewModel.onEvent(VerificationEvent.AbandonSession)
                                }
                            VerificationEffect.NavigateToLogin ->
                                navController.navigate(Routes.login()) {
                                    popUpTo(0) { inclusive = true }
                                }
                        }
                    }
                }

                VerificationScreen(
                    uiState = uiState,
                    onEvent = verificationViewModel::onEvent
                )
            }

            composable(Routes.NEW_PASSWORD) { backStackEntry ->
                val email = backStackEntry.stringArgument("email", "")
                val code = backStackEntry.stringArgument("code", "")
                val newPasswordViewModel = koinNewPasswordViewModel(email, code)
                val uiState by newPasswordViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(newPasswordViewModel) {
                    newPasswordViewModel.effects.collect { effect ->
                        when (effect) {
                            // A reset issues no session, so this goes to sign-in, not Home. The
                            // whole reset stack goes with it: back into a spent code is a dead end.
                            // The address travels along, so the reader signs in without retyping
                            // the one they have just proved they own.
                            is NewPasswordEffect.NavigateToLogin ->
                                navController.navigate(
                                    Routes.login(effect.email, passwordJustReset = true)
                                ) {
                                    popUpTo(0) { inclusive = true }
                                }
                            NewPasswordEffect.NavigateBack -> navController.popBackStack()
                        }
                    }
                }

                NewPasswordScreen(
                    uiState = uiState,
                    onEvent = newPasswordViewModel::onEvent
                )
            }

            composable(Routes.HOME) {
                val homeViewModel = koinViewModel<HomeViewModel>()
                val uiState by homeViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(homeViewModel) {
                    homeViewModel.effects.collect { effect ->
                        when (effect) {
                            is HomeEffect.NavigateToBook -> navController.navigate(Routes.prePurchase(effect.bookId))
                            is HomeEffect.NavigateToReading -> navController.navigate(Routes.reading(effect.bookId))
                            HomeEffect.NavigateToFriends -> navigateBottomTab(Routes.FRIEND_LIST)
                            is HomeEffect.NavigateToChat ->
                                navController.navigate(Routes.chat(routeKey(effect.friendId)))
                            is HomeEffect.NavigateToFriendDetail ->
                                navController.navigate(Routes.friendDetail(routeKey(effect.friendId)))
                            HomeEffect.NavigateToGoal -> navController.navigate(Routes.GOAL)
                            is HomeEffect.NavigateToCategory ->
                                navController.navigate(Routes.categoryDetail(effect.categoryId))
                            // The handoff calls both routes to Profile intentional; they are the same
                            // destination, so the avatar switches tabs rather than pushing a second copy.
                            HomeEffect.NavigateToProfile -> navigateBottomTab(Routes.PROFILE_TAB)
                        }
                    }
                }

                LifecycleResumeEffect(homeViewModel) {
                    homeViewModel.onEvent(HomeEvent.Resumed)
                    onPauseOrDispose { }
                }

                HomeScreen(
                    uiState = uiState,
                    onKeepReadingClick = { homeViewModel.onEvent(HomeEvent.KeepReadingClicked) },
                    onSearchClick = { navController.navigate(Routes.BROWSE) },
                    onSeeAllClick = { navController.navigate(Routes.BROWSE) },
                    onBookClick = { bookId -> homeViewModel.onEvent(HomeEvent.BookClicked(bookId)) },
                    onPresenceClick = { homeViewModel.onEvent(HomeEvent.PresenceClicked) },
                    onFriendClick = { id -> homeViewModel.onEvent(HomeEvent.FriendClicked(id)) },
                    onFriendAvatarClick = { id -> homeViewModel.onEvent(HomeEvent.FriendAvatarClicked(id)) },
                    onGoalClick = { homeViewModel.onEvent(HomeEvent.GoalClicked) },
                    onCategoryClick = { id -> homeViewModel.onEvent(HomeEvent.CategoryClicked(id)) },
                    onProfileClick = { homeViewModel.onEvent(HomeEvent.ProfileClicked) },
                    onRetryClick = { homeViewModel.onEvent(HomeEvent.RetryClicked) },
                )
            }

            composable(Routes.LIBRARY) {
                val libraryViewModel = koinViewModel<LibraryViewModel>()
                val uiState by libraryViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(libraryViewModel) {
                    libraryViewModel.effects.collect { effect ->
                        when (effect) {
                            is LibraryEffect.NavigateToBook -> navController.navigate(Routes.reading(effect.bookId))
                            is LibraryEffect.NavigateToCollection ->
                                navController.navigate(Routes.collectionDetail(effect.collectionId))
                            LibraryEffect.NavigateToCollections -> navController.navigate(Routes.COLLECTIONS)
                            // Library's search circle, like Home's, opens Browse, where the bar takes a query
                            // from a reader who can name what they are after.
                            LibraryEffect.NavigateToSearch -> navController.navigate(Routes.BROWSE)
                            LibraryEffect.NavigateToGoal -> navController.navigate(Routes.GOAL)
                        }
                    }
                }

                // Finishing a book in the reader moves it between shelves, so the shelf is
                // re-read on the way back rather than left as it was when the tab was last opened.
                LifecycleResumeEffect(libraryViewModel) {
                    libraryViewModel.onEvent(LibraryEvent.Resumed)
                    onPauseOrDispose { }
                }

                LibraryScreen(
                    uiState = uiState,
                    onFilterSelect = { libraryViewModel.onEvent(LibraryEvent.FilterSelected(it)) },
                    onSearchClick = { libraryViewModel.onEvent(LibraryEvent.SearchClicked) },
                    onBookClick = { bookId -> libraryViewModel.onEvent(LibraryEvent.BookClicked(bookId)) },
                    onCollectionClick = { id -> libraryViewModel.onEvent(LibraryEvent.CollectionClicked(id)) },
                    onCollectionsClick = { libraryViewModel.onEvent(LibraryEvent.CollectionsClicked) },
                    onNewCollectionClick = { navController.navigate(Routes.collectionsEdit(NEW_COLLECTION_ID)) }
                )
            }

            // Browse and Search are one screen. Each keeps its own view model — the genres and the
            // query live and fail separately — so ending a search hands back a grid that never left.
            composable(Routes.BROWSE) {
                val browseViewModel = koinViewModel<BrowseViewModel>()
                val searchViewModel = koinViewModel<SearchViewModel>()
                val uiState by browseViewModel.uiState.collectAsStateWithLifecycle()
                val searchState by searchViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(browseViewModel) {
                    browseViewModel.effects.collect { effect ->
                        when (effect) {
                            BrowseEffect.NavigateBack -> navController.popBackStack()
                            is BrowseEffect.NavigateToCategory ->
                                navController.navigate(Routes.categoryDetail(effect.categoryId))
                        }
                    }
                }

                LaunchedEffect(searchViewModel) {
                    searchViewModel.effects.collect { effect ->
                        when (effect) {
                            is SearchEffect.NavigateToBook -> navController.navigate(Routes.prePurchase(effect.bookId))
                        }
                    }
                }

                // A book opened from the results may have gone onto the shelf, so which results say
                // "In your library" is read again on the way back.
                LifecycleResumeEffect(searchViewModel) {
                    searchViewModel.onEvent(SearchEvent.Resumed)
                    onPauseOrDispose { }
                }

                BrowseScreen(
                    uiState = uiState,
                    searchState = searchState,
                    onBackClick = { browseViewModel.onEvent(BrowseEvent.BackClicked) },
                    onSearchEvent = searchViewModel::onEvent,
                    onMoodClick = { mood -> browseViewModel.onEvent(BrowseEvent.MoodClicked(mood)) },
                    onSortClick = { browseViewModel.onEvent(BrowseEvent.SortClicked) },
                    onCategoryClick = { id -> browseViewModel.onEvent(BrowseEvent.CategoryClicked(id)) }
                )
            }

            composable(Routes.PROFILE_TAB) {
                val profileViewModel = koinViewModel<ProfileViewModel>()
                val uiState by profileViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(profileViewModel) {
                    profileViewModel.effects.collect { effect ->
                        when (effect) {
                            ProfileEffect.NavigateToSettings -> navController.navigate(Routes.SETTINGS)
                            ProfileEffect.NavigateToFriends -> navigateBottomTab(Routes.FRIEND_LIST)
                            ProfileEffect.NavigateToInviteFriends -> navController.navigate(Routes.INVITE_FRIENDS)
                            ProfileEffect.NavigateToReadingGoal -> navController.navigate(Routes.GOAL)
                            ProfileEffect.NavigateToMembership -> navController.navigate(Routes.PREMIUM_MEMBERSHIP)
                            ProfileEffect.NavigateToNotifications -> navController.navigate(Routes.NOTIFICATIONS)
                            // Clear the whole stack: every screen behind this one belongs to
                            // the session that was just signed out.
                            ProfileEffect.NavigateToLogin -> navController.navigate(Routes.login()) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                }

                LifecycleResumeEffect(profileViewModel) {
                    profileViewModel.onEvent(ProfileEvent.Resumed)
                    onPauseOrDispose { }
                }

                ProfileScreen(
                    uiState = uiState,
                    onEvent = profileViewModel::onEvent
                )
            }

            composable(Routes.PRE_PURCHASE) { backStackEntry ->
                val bookId = backStackEntry.stringArgument("bookId", "book")
                val prePurchaseViewModel = koinPrePurchaseViewModel(bookId)
                val uiState by prePurchaseViewModel.uiState.collectAsStateWithLifecycle()

                // Refresh the offline badge when returning from the reader after a download/delete.
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    prePurchaseViewModel.refreshDownloadState()
                }

                LaunchedEffect(prePurchaseViewModel) {
                    prePurchaseViewModel.effects.collect { effect ->
                        when (effect) {
                            PrePurchaseEffect.NavigateBack -> navController.popBackStack()
                            is PrePurchaseEffect.NavigateToReading -> navController.navigate(Routes.reading(effect.bookId))
                            is PrePurchaseEffect.NavigateToPurchase -> navController.navigate(Routes.purchaseDetails(effect.bookId))
                            is PrePurchaseEffect.NavigateToAuthor -> navController.navigate(Routes.authorDetail(effect.authorId))
                            PrePurchaseEffect.NavigateToCollections -> navController.navigate(Routes.COLLECTIONS)
                            is PrePurchaseEffect.NavigateToBook -> navController.navigate(Routes.prePurchase(effect.bookId))
                            is PrePurchaseEffect.NavigateToReviews -> navController.navigate(Routes.bookReview(effect.bookId))
                        }
                    }
                }

                PrePurchaseScreen(
                    uiState = uiState,
                    onEvent = prePurchaseViewModel::onEvent
                )
            }

            composable(Routes.READING) { backStackEntry ->
                val bookId = backStackEntry.stringArgument("bookId", "book")
                val readingViewModel = koinReadingViewModel(bookId)
                val uiState by readingViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(readingViewModel) {
                    readingViewModel.effects.collect { effect ->
                        when (effect) {
                            ReadingEffect.NavigateBack -> navController.popBackStack()
                            is ReadingEffect.NavigateToComments -> navController.navigate(Routes.bookReview(effect.bookId))
                        }
                    }
                }

                ReadingScreen(
                    uiState = uiState,
                    onEvent = readingViewModel::onEvent
                )
            }

            composable(Routes.BOOK_REVIEW) { backStackEntry ->
                val bookId = backStackEntry.stringArgument("bookId", "book")
                val bookReviewViewModel = koinBookReviewViewModel(bookId)
                val uiState by bookReviewViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(bookReviewViewModel) {
                    bookReviewViewModel.effects.collect { effect ->
                        when (effect) {
                            BookReviewEffect.NavigateBack -> navController.popBackStack()
                        }
                    }
                }

                BookReviewScreen(
                    uiState = uiState,
                    onEvent = bookReviewViewModel::onEvent
                )
            }

            composable(Routes.PURCHASE_DETAILS) { backStackEntry ->
                val bookId = backStackEntry.stringArgument("bookId", "book")
                val purchaseDetailsViewModel = koinPurchaseDetailsViewModel(bookId)
                val uiState by purchaseDetailsViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(purchaseDetailsViewModel) {
                    purchaseDetailsViewModel.effects.collect { effect ->
                        when (effect) {
                            PurchaseDetailsEffect.NavigateBack -> navController.popBackStack()
                            // The book page behind is out of date once the book is owned.
                            is PurchaseDetailsEffect.NavigateToSuccess -> navController.navigate(Routes.paymentSuccess(effect.orderId)) {
                                popUpTo(Routes.PRE_PURCHASE) { inclusive = true }
                            }
                            is PurchaseDetailsEffect.NavigateToFailure -> navController.navigate(Routes.paymentFailed(effect.reason))
                            is PurchaseDetailsEffect.NavigateToReading -> navController.navigate(Routes.reading(effect.bookId))
                            PurchaseDetailsEffect.NavigateToPremium -> navController.navigate(Routes.PREMIUM_MEMBERSHIP)
                        }
                    }
                }

                PurchaseDetailsScreen(
                    uiState = uiState,
                    onEvent = purchaseDetailsViewModel::onEvent
                )
            }

            composable(Routes.PURCHASE_RECEIPT) { backStackEntry ->
                val orderId = backStackEntry.stringArgument("orderId", "")
                val purchaseReceiptViewModel = koinPurchaseReceiptViewModel(orderId)
                val uiState by purchaseReceiptViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(purchaseReceiptViewModel) {
                    purchaseReceiptViewModel.effects.collect { effect ->
                        when (effect) {
                            PurchaseReceiptEffect.NavigateBack -> navController.popBackStack()
                            is PurchaseReceiptEffect.NavigateToReading -> navController.navigate(Routes.reading(effect.bookId))
                        }
                    }
                }

                PurchaseReceiptScreen(
                    uiState = uiState,
                    onEvent = purchaseReceiptViewModel::onEvent
                )
            }

            composable(Routes.PURCHASE_HISTORY) {
                val purchaseHistoryViewModel = koinViewModel<PurchaseHistoryViewModel>()
                val uiState by purchaseHistoryViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(purchaseHistoryViewModel) {
                    purchaseHistoryViewModel.effects.collect { effect ->
                        when (effect) {
                            PurchaseHistoryEffect.NavigateBack -> navController.popBackStack()
                            is PurchaseHistoryEffect.NavigateToReceipt -> navController.navigate(Routes.purchaseReceipt(effect.orderId))
                        }
                    }
                }

                PurchaseHistoryScreen(
                    uiState = uiState,
                    onEvent = purchaseHistoryViewModel::onEvent
                )
            }

            composable(Routes.PAYMENT_SUCCESS) { backStackEntry ->
                val orderId = backStackEntry.stringArgument("orderId", "")
                val paymentSuccessViewModel = koinPaymentSuccessViewModel(orderId)
                val uiState by paymentSuccessViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(paymentSuccessViewModel) {
                    paymentSuccessViewModel.effects.collect { effect ->
                        when (effect) {
                            PaymentSuccessEffect.NavigateToHome -> navController.navigate(Routes.HOME) {
                                popUpTo(Routes.HOME) { inclusive = false }
                            }
                            is PaymentSuccessEffect.NavigateToReceipt -> navController.navigate(Routes.purchaseReceipt(effect.orderId))
                            is PaymentSuccessEffect.NavigateToReading -> navController.navigate(Routes.reading(effect.bookId)) {
                                popUpTo(Routes.HOME) { inclusive = false }
                            }
                        }
                    }
                }

                PurchaseSuccessScreen(
                    uiState = uiState,
                    onEvent = paymentSuccessViewModel::onEvent
                )
            }

            composable(Routes.PAYMENT_FAILED) { backStackEntry ->
                val reason = backStackEntry.stringArgument("reason", "")
                val paymentFailedViewModel = koinPaymentFailedViewModel(reason)
                val uiState by paymentFailedViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(paymentFailedViewModel) {
                    paymentFailedViewModel.effects.collect { effect ->
                        when (effect) {
                            // Back to the book's purchase screen, where Buy opens the store again.
                            PaymentFailedEffect.NavigateBack -> navController.popBackStack()
                        }
                    }
                }

                PurchaseFailedScreen(
                    uiState = uiState,
                    onEvent = paymentFailedViewModel::onEvent
                )
            }

            composable(Routes.CATEGORY_DETAIL) { backStackEntry ->
                val categoryId = backStackEntry.stringArgument("categoryName", "horror")
                val categoryDetailViewModel = koinCategoryDetailViewModel(categoryId)
                val uiState by categoryDetailViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(categoryDetailViewModel) {
                    categoryDetailViewModel.effects.collect { effect ->
                        when (effect) {
                            CategoryDetailEffect.NavigateBack -> navController.popBackStack()
                            is CategoryDetailEffect.NavigateToBook -> navController.navigate(Routes.prePurchase(effect.bookId))
                        }
                    }
                }

                CategoryDetailScreen(
                    uiState = uiState,
                    onEvent = categoryDetailViewModel::onEvent
                )
            }

            composable(Routes.AUTHOR_DETAIL) { backStackEntry ->
                val authorId = backStackEntry.stringArgument("authorId", "author")
                val authorViewModel = koinAuthorDetailViewModel(authorId)
                val uiState by authorViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(authorViewModel) {
                    authorViewModel.effects.collect { effect ->
                        when (effect) {
                            AuthorDetailEffect.NavigateBack -> navController.popBackStack()
                            is AuthorDetailEffect.NavigateToBook ->
                                navController.navigate(Routes.prePurchase(effect.bookId))
                        }
                    }
                }

                AuthorsDetailsScreen(
                    uiState = uiState,
                    onEvent = authorViewModel::onEvent
                )
            }

            composable(Routes.COLLECTIONS) {
                val collectionsViewModel = koinViewModel<CollectionsViewModel>()
                val uiState by collectionsViewModel.uiState.collectAsStateWithLifecycle()

                // Refresh when this entry comes back to the foreground (e.g. after "New collection").
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    collectionsViewModel.refresh()
                }

                LaunchedEffect(collectionsViewModel) {
                    collectionsViewModel.effects.collect { effect ->
                        when (effect) {
                            CollectionsEffect.NavigateBack -> navController.popBackStack()
                            is CollectionsEffect.NavigateToDetail ->
                                navController.navigate(Routes.collectionDetail(routeKey(effect.collectionId)))
                            is CollectionsEffect.NavigateToEdit ->
                                navController.navigate(Routes.collectionsEdit(effect.collectionId))
                        }
                    }
                }

                CollectionsScreen(
                    uiState = uiState,
                    onEvent = collectionsViewModel::onEvent
                )
            }

            composable(Routes.COLLECTION_DETAIL) { backStackEntry ->
                val collectionId = backStackEntry.stringArgument("collectionId", "collection")
                val collectionDetailsViewModel = koinCollectionDetailsViewModel(collectionId)
                val uiState by collectionDetailsViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(collectionDetailsViewModel) {
                    collectionDetailsViewModel.effects.collect { effect ->
                        when (effect) {
                            CollectionDetailsEffect.NavigateBack -> navController.popBackStack()
                            is CollectionDetailsEffect.NavigateToEdit ->
                                navController.navigate(Routes.collectionsEdit(effect.collectionId))
                            is CollectionDetailsEffect.NavigateToBook ->
                                navController.navigate(Routes.prePurchase(routeKey(effect.bookId)))
                        }
                    }
                }

                CollectionDetails(
                    uiState = uiState,
                    onEvent = collectionDetailsViewModel::onEvent
                )
            }

            composable(Routes.COLLECTIONS_EDIT) { backStackEntry ->
                val collectionId = backStackEntry.stringArgument("collectionId", "new")
                val collectionsEditViewModel = koinCollectionsEditViewModel(collectionId)
                val uiState by collectionsEditViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(collectionsEditViewModel) {
                    collectionsEditViewModel.effects.collect { effect ->
                        when (effect) {
                            CollectionsEditEffect.NavigateBack -> navController.popBackStack()
                        }
                    }
                }

                CollectionsEditScreen(
                    uiState = uiState,
                    onEvent = collectionsEditViewModel::onEvent
                )
            }

            composable(Routes.SETTINGS) { settingsEntry ->
                val settingsViewModel = koinViewModel<SettingsViewModel>()
                val uiState by settingsViewModel.uiState.collectAsStateWithLifecycle()

                // Edit Profile leaves this flag on the way back after a save. Read once, then cleared,
                // so a later return from anywhere else does not say "Profile updated" again.
                val profileUpdated by settingsEntry.savedStateHandle
                    .getStateFlow(PROFILE_UPDATED_RESULT, false)
                    .collectAsStateWithLifecycle()
                LaunchedEffect(profileUpdated) {
                    if (profileUpdated) {
                        settingsEntry.savedStateHandle[PROFILE_UPDATED_RESULT] = false
                        settingsViewModel.onEvent(SettingsEvent.ProfileUpdated)
                    }
                }
                val accountChanged by settingsEntry.savedStateHandle
                    .getStateFlow(ACCOUNT_CHANGED_RESULT, false)
                    .collectAsStateWithLifecycle()
                LaunchedEffect(accountChanged) {
                    if (accountChanged) {
                        settingsEntry.savedStateHandle[ACCOUNT_CHANGED_RESULT] = false
                        settingsViewModel.onEvent(SettingsEvent.AccountChanged)
                    }
                }

                LaunchedEffect(settingsViewModel) {
                    settingsViewModel.effects.collect { effect ->
                        when (effect) {
                            SettingsEffect.NavigateBack -> navController.popBackStack()
                            SettingsEffect.NavigateToEditProfile -> {
                                navController.navigate(Routes.profileEdit())
                            }
                            SettingsEffect.NavigateToProfileVisibility -> {
                                navController.navigate(Routes.profileEdit(Routes.EDIT_PROFILE_VISIBILITY))
                            }
                            SettingsEffect.NavigateToLogin -> navController.navigate(Routes.login()) {
                                popUpTo(0) { inclusive = true }
                            }
                        }
                    }
                }

                SettingsScreen(
                    uiState = uiState,
                    onEvent = settingsViewModel::onEvent
                )
            }

            composable(
                Routes.PROFILE_EDIT,
                arguments = listOf(
                    navArgument("section") { type = NavType.StringType; nullable = true; defaultValue = null },
                ),
            ) { editProfileEntry ->
                val editProfileViewModel = koinViewModel<EditProfileViewModel>()

                val uiState by editProfileViewModel.uiState
                    .collectAsStateWithLifecycle()

                // Change email leaves the new address here on the way back. Read once, then
                // cleared, so returning from anywhere else does not apply it again.
                val changedEmail by editProfileEntry.savedStateHandle
                    .getStateFlow<String?>(EMAIL_CHANGED_RESULT, null)
                    .collectAsStateWithLifecycle()
                LaunchedEffect(changedEmail) {
                    changedEmail?.let { email ->
                        editProfileEntry.savedStateHandle[EMAIL_CHANGED_RESULT] = null
                        editProfileViewModel.onEvent(EditProfileEvent.EmailChanged(email))
                    }
                }

                LaunchedEffect(editProfileViewModel) {
                    editProfileViewModel.effects.collect { effect ->
                        when (effect) {
                            EditProfileEffect.NavigateBack -> {
                                // Leaving without saving can still follow a change made on the
                                // spot — a new email — which the screen behind has to pick up.
                                if (editProfileViewModel.uiState.value.emailJustChanged) {
                                    navController.previousBackStackEntry?.savedStateHandle?.set(ACCOUNT_CHANGED_RESULT, true)
                                }
                                navController.popBackStack()
                            }
                            EditProfileEffect.Saved -> {
                                navController.previousBackStackEntry?.savedStateHandle?.set(PROFILE_UPDATED_RESULT, true)
                                navController.popBackStack()
                            }
                            is EditProfileEffect.OpenChangeEmail ->
                                navController.navigate(Routes.changeEmail(effect.currentEmail, effect.asksPassword))
                        }
                    }
                }

                EditProfileScreen(
                    uiState = uiState,
                    onEvent = editProfileViewModel::onEvent,
                    startAtVisibility = editProfileEntry.stringArgument("section", "") == Routes.EDIT_PROFILE_VISIBILITY,
                )
            }

            composable(
                Routes.CHANGE_EMAIL,
                arguments = listOf(
                    navArgument("password") { type = NavType.BoolType; defaultValue = true },
                ),
            ) { backStackEntry ->
                val currentEmail = backStackEntry.stringArgument("email", "")
                val asksPassword = backStackEntry.booleanArgument("password", true)
                val changeEmailViewModel = koinChangeEmailViewModel(currentEmail, asksPassword)
                val uiState by changeEmailViewModel.uiState.collectAsStateWithLifecycle()

                // The system back gesture steps back through the flow like the arrow does, so it
                // cannot skip from the code straight out of the screen.
                SystemBackHandler(enabled = true) { changeEmailViewModel.onEvent(ChangeEmailEvent.BackClicked) }

                LaunchedEffect(changeEmailViewModel) {
                    changeEmailViewModel.effects.collect { effect ->
                        when (effect) {
                            ChangeEmailEffect.NavigateBack -> navController.popBackStack()
                            is ChangeEmailEffect.Changed -> {
                                navController.previousBackStackEntry?.savedStateHandle?.set(EMAIL_CHANGED_RESULT, effect.email)
                                navController.popBackStack()
                            }
                        }
                    }
                }

                ChangeEmailScreen(uiState = uiState, onEvent = changeEmailViewModel::onEvent)
            }

            composable(Routes.NOTIFICATIONS) {
                val notificationsViewModel = koinViewModel<NotificationsViewModel>()
                val uiState by notificationsViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(notificationsViewModel) {
                    notificationsViewModel.effects.collect { effect ->
                        when (effect) {
                            NotificationsEffect.NavigateBack -> navController.popBackStack()
                            NotificationsEffect.NavigateToFriends -> navigateBottomTab(Routes.FRIEND_LIST)
                        }
                    }
                }

                NotificationsScreen(
                    uiState = uiState,
                    onEvent = notificationsViewModel::onEvent
                )
            }

            composable(Routes.GOAL) {
                val goalViewModel = koinViewModel<GoalViewModel>()
                val uiState by goalViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(goalViewModel) {
                    goalViewModel.effects.collect { effect ->
                        when (effect) {
                            GoalEffect.NavigateBack -> navController.popBackStack()
                            is GoalEffect.NavigateToReading -> navController.navigate(Routes.reading(effect.bookId))
                        }
                    }
                }

                GoalScreen(
                    uiState = uiState,
                    onEvent = goalViewModel::onEvent
                )
            }

            composable(Routes.PREMIUM_MEMBERSHIP) {
                val premiumMembershipViewModel = koinViewModel<PremiumMembershipViewModel>()
                val uiState by premiumMembershipViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(premiumMembershipViewModel) {
                    premiumMembershipViewModel.effects.collect { effect ->
                        when (effect) {
                            PremiumMembershipEffect.NavigateBack -> navController.popBackStack()
                            PremiumMembershipEffect.NavigateToBillingHistory -> navController.navigate(Routes.PURCHASE_HISTORY)
                        }
                    }
                }

                LifecycleResumeEffect(premiumMembershipViewModel) {
                    premiumMembershipViewModel.onEvent(PremiumMembershipEvent.Resumed)
                    onPauseOrDispose { }
                }

                PremiumMembershipScreen(
                    uiState = uiState,
                    onEvent = premiumMembershipViewModel::onEvent
                )
            }

            composable(Routes.FRIEND_LIST) {
                val friendListViewModel = koinViewModel<FriendListViewModel>()
                val uiState by friendListViewModel.uiState.collectAsStateWithLifecycle()

                // Driven off uiState (always current) rather than a one-shot effect: load()
                // can resolve before this composable's effect collector even attaches (there's
                // no real network latency to outrun on a local/stubbed backend), and a
                // zero-buffer SharedFlow just drops an emission nobody was listening for yet.
                // popUpTo(inclusive) removes this entry so returning from NoFriends can't land
                // back on a fresh composition that re-evaluates isEmpty and bounces forward again.
                LaunchedEffect(uiState.isEmpty) {
                    if (uiState.isEmpty) {
                        navController.navigate(Routes.NO_FRIENDS) {
                            popUpTo(Routes.FRIEND_LIST) { inclusive = true }
                        }
                    }
                }

                LaunchedEffect(friendListViewModel) {
                    friendListViewModel.effects.collect { effect ->
                        when (effect) {
                            FriendListEffect.NavigateToInvite -> navController.navigate(Routes.INVITE_FRIENDS)
                            is FriendListEffect.NavigateToChat ->
                                navController.navigate(Routes.chat(routeKey(effect.friendId)))
                            is FriendListEffect.NavigateToFriendDetail ->
                                navController.navigate(Routes.friendDetail(routeKey(effect.friendId)))
                        }
                    }
                }

                // Coming back from a chat is when a badge goes down: opening the thread marked it read.
                LifecycleResumeEffect(friendListViewModel) {
                    friendListViewModel.onEvent(FriendListEvent.ScreenResumed)
                    onPauseOrDispose { }
                }

                FriendListScreen(
                    uiState = uiState,
                    onEvent = friendListViewModel::onEvent
                )
            }

            composable(Routes.FRIEND_DETAIL) { backStackEntry ->
                val friendId = backStackEntry.stringArgument("friendId", "friend")
                val friendDetailViewModel = koinFriendDetailViewModel(friendId)
                val uiState by friendDetailViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(friendDetailViewModel) {
                    friendDetailViewModel.effects.collect { effect ->
                        when (effect) {
                            FriendDetailEffect.NavigateBack -> navController.popBackStack()
                            // Opened from that friend's chat header, Message goes back to the chat
                            // rather than stacking a second copy of it.
                            is FriendDetailEffect.NavigateToChat -> {
                                val previous = navController.previousBackStackEntry
                                val chatKey = routeKey(effect.friendId)
                                if (previous?.destination?.route == Routes.CHAT &&
                                    previous.stringArgument("friendId", "") == chatKey
                                ) {
                                    navController.popBackStack()
                                } else {
                                    navController.navigate(Routes.chat(chatKey))
                                }
                            }
                        }
                    }
                }

                FriendScreen(
                    uiState = uiState,
                    onEvent = friendDetailViewModel::onEvent
                )
            }

            composable(Routes.CHAT) { backStackEntry ->
                val friendId = backStackEntry.stringArgument("friendId", "friend")
                val chatViewModel = koinChatViewModel(friendId)
                val uiState by chatViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(chatViewModel) {
                    chatViewModel.effects.collect { effect ->
                        when (effect) {
                            ChatEffect.NavigateBack -> navController.popBackStack()
                            // When chat was opened from that friend's detail, going "to" it is going
                            // back — otherwise Header → Detail → Message → Header stacks copies.
                            is ChatEffect.NavigateToFriendDetail -> {
                                val previous = navController.previousBackStackEntry
                                val detailKey = routeKey(effect.friendId)
                                if (previous?.destination?.route == Routes.FRIEND_DETAIL &&
                                    previous.stringArgument("friendId", "") == detailKey
                                ) {
                                    navController.popBackStack()
                                } else {
                                    navController.navigate(Routes.friendDetail(detailKey))
                                }
                            }
                        }
                    }
                }

                // Replies are checked for only while the thread is in front of the reader.
                LifecycleResumeEffect(chatViewModel) {
                    chatViewModel.onEvent(ChatEvent.ScreenResumed)
                    onPauseOrDispose { chatViewModel.onEvent(ChatEvent.ScreenPaused) }
                }

                ChatScreen(
                    uiState = uiState,
                    onEvent = chatViewModel::onEvent
                )
            }

            composable(Routes.INVITE_FRIENDS) {
                val inviteFriendsViewModel = koinViewModel<InviteFriendsViewModel>()
                val uiState by inviteFriendsViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(inviteFriendsViewModel) {
                    inviteFriendsViewModel.effects.collect { effect ->
                        when (effect) {
                            InviteFriendsEffect.NavigateBack -> navController.popBackStack()
                        }
                    }
                }

                InviteFriendList2Screen(
                    uiState = uiState,
                    onEvent = inviteFriendsViewModel::onEvent
                )
            }

            composable(Routes.NO_FRIENDS) {
                val noFriendsViewModel = koinViewModel<NoFriendsViewModel>()
                val noFriendsState by noFriendsViewModel.uiState.collectAsStateWithLifecycle()

                LaunchedEffect(noFriendsViewModel) {
                    noFriendsViewModel.effects.collect { effect ->
                        when (effect) {
                            NoFriendsEffect.NavigateBack -> navController.popBackStack()
                            NoFriendsEffect.NavigateToInvite -> navController.navigate(Routes.INVITE_FRIENDS)
                        }
                    }
                }

                NoFriendsScreen(
                    uiState = noFriendsState,
                    onEvent = noFriendsViewModel::onEvent
                )
            }
        }

        if (showBottomBar) {
            OrganicTabBar(
                tabs = bottomNavItems,
                currentRoute = route,
                backdrop = tabBarBackdrop,
                onTabClick = { selectedRoute ->
                    navigateBottomTab(selectedRoute)
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .zIndex(2f)
            )
        }
    }
}

/** The id the edit screen reads as "this shelf does not exist yet" — see CollectionsEditViewModel. */
private const val NEW_COLLECTION_ID = "new"

/** Set on Settings' back-stack entry when Edit Profile saves, so Settings can say "Profile updated". */
private const val PROFILE_UPDATED_RESULT = "profile_updated"

/** Set on Edit Profile's back-stack entry when Change email finishes: the new address. */
private const val EMAIL_CHANGED_RESULT = "email_changed"

/** Set on Settings' back-stack entry when Edit Profile leaves after an email change, unsaved or not. */
private const val ACCOUNT_CHANGED_RESULT = "account_changed"

private val UnsafeRouteCharacters = Regex("[^A-Za-z0-9_-]+")

private fun routeKey(value: String): String =
    value.trim()
        .replace(UnsafeRouteCharacters, "-")
        .trim('-')
        .lowercase()
        .ifBlank { "item" }

private fun NavBackStackEntry.stringArgument(key: String, defaultValue: String): String =
    arguments?.read { getStringOrNull(key) } ?: defaultValue

private fun NavBackStackEntry.booleanArgument(key: String, defaultValue: Boolean): Boolean =
    arguments?.read { if (contains(key)) getBoolean(key) else defaultValue } ?: defaultValue

@Composable
private inline fun <reified VM : ViewModel> koinViewModel(): VM {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel { koin.get<VM>() }
}

@Composable
private fun koinLoginViewModel(email: String, passwordJustReset: Boolean, sessionEnded: Boolean): LoginViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "login-$email-$passwordJustReset-$sessionEnded") {
        koin.get<LoginViewModel> { parametersOf(email, passwordJustReset, sessionEnded) }
    }
}

@Composable
private fun koinForgotPasswordViewModel(email: String): ForgotPasswordViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "forgot-password-$email") {
        koin.get<ForgotPasswordViewModel> { parametersOf(email) }
    }
}

@Composable
private fun koinAuthorDetailViewModel(authorId: String): AuthorDetailViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "author-$authorId") {
        koin.get<AuthorDetailViewModel> { parametersOf(authorId) }
    }
}

@Composable
private fun koinPrePurchaseViewModel(bookId: String): PrePurchaseViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "pre-purchase-$bookId") {
        koin.get<PrePurchaseViewModel> { parametersOf(bookId) }
    }
}

@Composable
private fun koinChangeEmailViewModel(currentEmail: String, asksPassword: Boolean): ChangeEmailViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "change-email") {
        koin.get<ChangeEmailViewModel> { parametersOf(currentEmail, asksPassword) }
    }
}

@Composable
private fun koinVerificationViewModel(
    email: String,
    purpose: VerificationPurpose,
    accountJustCreated: Boolean,
): VerificationViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "verification-${purpose.name}-$email") {
        koin.get<VerificationViewModel> { parametersOf(email, purpose, accountJustCreated) }
    }
}

@Composable
private fun koinNewPasswordViewModel(email: String, code: String): NewPasswordViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "new-password-$email") {
        koin.get<NewPasswordViewModel> { parametersOf(email, code) }
    }
}

/** An unknown or missing value falls back to the safer of the two — verifying, not resetting. */
private fun String.toVerificationPurpose(): VerificationPurpose =
    VerificationPurpose.entries.firstOrNull { it.name == this } ?: VerificationPurpose.VerifyEmail

@Composable
private fun koinBookReviewViewModel(bookId: String): BookReviewViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "book-review-$bookId") {
        koin.get<BookReviewViewModel> { parametersOf(bookId) }
    }
}

@Composable
private fun koinCategoryDetailViewModel(categoryId: String): CategoryDetailViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "category-detail-$categoryId") {
        koin.get<CategoryDetailViewModel> { parametersOf(categoryId) }
    }
}

@Composable
private fun koinCollectionDetailsViewModel(collectionId: String): CollectionDetailsViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "collection-details-$collectionId") {
        koin.get<CollectionDetailsViewModel> { parametersOf(collectionId) }
    }
}

@Composable
private fun koinCollectionsEditViewModel(collectionId: String): CollectionsEditViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "collections-edit-$collectionId") {
        koin.get<CollectionsEditViewModel> { parametersOf(collectionId) }
    }
}

@Composable
private fun koinPurchaseDetailsViewModel(bookId: String): PurchaseDetailsViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "purchase-details-$bookId") {
        koin.get<PurchaseDetailsViewModel> { parametersOf(bookId) }
    }
}

@Composable
private fun koinPurchaseReceiptViewModel(orderId: String): PurchaseReceiptViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "purchase-receipt-$orderId") {
        koin.get<PurchaseReceiptViewModel> { parametersOf(orderId) }
    }
}

@Composable
private fun koinPaymentSuccessViewModel(orderId: String): PaymentSuccessViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "payment-success-$orderId") {
        koin.get<PaymentSuccessViewModel> { parametersOf(orderId) }
    }
}

/** An unknown reason in the route reads as "something went wrong", never a crash. */
@Composable
private fun koinPaymentFailedViewModel(reason: String): PaymentFailedViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    val failure = StoreFailure.entries.firstOrNull { it.name == reason } ?: StoreFailure.Unknown
    return viewModel(key = "payment-failed-${failure.name}") {
        koin.get<PaymentFailedViewModel> { parametersOf(failure) }
    }
}

@Composable
private fun koinReadingViewModel(bookId: String): ReadingViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "reading-$bookId") {
        koin.get<ReadingViewModel> { parametersOf(bookId) }
    }
}

@Composable
private fun koinFriendDetailViewModel(friendId: String): FriendDetailViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "friend-detail-$friendId") {
        koin.get<FriendDetailViewModel> { parametersOf(friendId) }
    }
}

@Composable
private fun koinChatViewModel(friendId: String): ChatViewModel {
    val koin = remember { KoinPlatform.getKoin() }
    return viewModel(key = "chat-$friendId") {
        koin.get<ChatViewModel> { parametersOf(friendId) }
    }
}
