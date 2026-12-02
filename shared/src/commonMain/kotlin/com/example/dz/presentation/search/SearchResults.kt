package com.example.dz.presentation.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.components.organic.ORGANIC_GUTTER
import com.example.dz.designsystem.components.organic.OrganicCard
import com.example.dz.designsystem.components.organic.OrganicFieldLabel
import com.example.dz.designsystem.components.organic.OrganicListRow
import com.example.dz.designsystem.components.organic.OrganicRowChevron
import com.example.dz.designsystem.components.organic.OrganicSkeleton
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.OrganicShape
import com.example.dz.designsystem.theme.organicBodyFontFamily
import com.example.dz.domain.model.Book
import com.example.dz.presentation.common.priceLabel
import com.example.dz.presentation.common.uniqueLazyKeys
import dz.shared.generated.resources.Res
import dz.shared.generated.resources.search_in_library
import dz.shared.generated.resources.search_no_results
import dz.shared.generated.resources.search_recent
import dz.shared.generated.resources.search_result_one
import dz.shared.generated.resources.search_results
import dz.shared.generated.resources.search_searching
import org.jetbrains.compose.resources.stringResource

/**
 * Search's half of Browse: what a query found, laid into Browse's own list in place of the moods and
 * the genre grid. There is no Search screen; the bar on Browse is the field, and this is everything
 * under it while there is a query.
 *
 * Layout from `dz-all-screens.html` (`#scr-search`), on Browse's 24dp gutter. Each item pads itself,
 * because Browse's list pads per item — its mood row has to run to the screen's edge.
 *
 * One state at a time: the error if the search failed; grey rows while it is on its way (or waiting
 * for typing to pause); a note if nothing matched; otherwise the count and the books.
 */
internal fun LazyListScope.searchResults(
    uiState: SearchUiState,
    onBookClick: (String) -> Unit,
) {
    val books = uiState.books
    val resultsFor = uiState.resultsFor
    val errorMessage = uiState.errorMessage

    when {
        errorMessage != null -> item(key = "search-error", contentType = "note") {
            SearchNote(text = errorMessage)
        }

        // A row of grey shapes says "results are coming, and this is what they will look like"; the
        // word alone leaves the screen blank under it. Before the first answer the typing pause
        // counts too, or the grid would vanish into an empty screen for the length of it.
        uiState.isLoading || resultsFor == null -> {
            item(key = "search-status", contentType = "label") {
                OrganicFieldLabel(
                    text = stringResource(Res.string.search_searching),
                    modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                )
            }
            items(SEARCHING_SKELETON_ROWS, key = { "search-skeleton-$it" }, contentType = { "skeleton" }) {
                ResultRowSkeleton()
            }
        }

        books.isEmpty() -> item(key = "search-empty", contentType = "note") {
            SearchNote(text = stringResource(Res.string.search_no_results, resultsFor))
        }

        else -> {
            item(key = "search-status", contentType = "label") {
                OrganicFieldLabel(
                    text = if (books.size == 1) {
                        stringResource(Res.string.search_result_one)
                    } else {
                        stringResource(Res.string.search_results, books.size)
                    },
                    modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
                )
            }
            val bookKeys = books.uniqueLazyKeys { it.id }
            items(books.size, key = { "book:" + bookKeys[it] }, contentType = { "book" }) { index ->
                val book = books[index]
                ResultRow(
                    book = book,
                    inLibrary = uiState.isInLibrary(book),
                    onClick = { onBookClick(book.id) },
                )
            }
        }
    }
}

/** The reader's recent queries as neutral pills, shown while the bar has focus and nothing in it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecentSearches(
    recentSearches: List<String>,
    onRecentClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ORGANIC_GUTTER),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OrganicFieldLabel(text = stringResource(Res.string.search_recent))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            recentSearches.forEach { recent ->
                RecentChip(text = recent, onClick = { onRecentClick(recent) })
            }
        }
    }
}

/**
 * A result: the 52 × 76 cover of a library row, bare rather than carded, ending in a chevron. Under
 * the author it says the one thing worth knowing before opening it — already yours, or what it
 * costs.
 */
@Composable
private fun ResultRow(
    book: Book,
    inLibrary: Boolean,
    onClick: () -> Unit,
) {
    OrganicListRow(
        title = book.title,
        modifier = Modifier.padding(horizontal = ORGANIC_GUTTER),
        author = book.authors.firstOrNull()?.name,
        meta = if (inLibrary) stringResource(Res.string.search_in_library) else book.priceLabel(),
        coverUrl = book.coverUrl,
        coverWidth = 52.dp,
        coverHeight = 76.dp,
        onClick = onClick,
        trailing = { OrganicRowChevron() },
    )
}

/** The shape of a result before it arrives: cover, title, author. */
@Composable
private fun ResultRowSkeleton() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ORGANIC_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OrganicSkeleton(
            modifier = Modifier
                .width(52.dp)
                .height(76.dp),
            cornerRadius = 10.dp,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OrganicSkeleton(
                modifier = Modifier
                    .fillMaxWidth(0.7f)
                    .height(17.dp)
            )
            OrganicSkeleton(
                modifier = Modifier
                    .fillMaxWidth(0.4f)
                    .height(12.dp)
            )
        }
    }
}

/** A recent query as a neutral pill; tapping it runs it again. */
@Composable
private fun RecentChip(
    text: String,
    onClick: () -> Unit,
) {
    Text(
        text = text,
        modifier = Modifier
            .clip(RoundedCornerShape(OrganicShape.pill))
            .background(OrganicColors.neutral200)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        fontFamily = organicBodyFontFamily(),
        fontSize = 13.sp,
        color = OrganicColors.text,
        maxLines = 1
    )
}

/**
 * What an empty or failed search says. The handoff draws neither, so this follows Library's empty
 * note — a filled card and a plain sentence that says what to try.
 */
@Composable
private fun SearchNote(text: String) {
    OrganicCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ORGANIC_GUTTER),
        background = OrganicColors.neutral100,
        contentPadding = PaddingValues(18.dp),
    ) {
        Text(
            text = text,
            fontFamily = organicBodyFontFamily(),
            fontSize = 13.sp,
            lineHeight = 19.5.sp,
            color = OrganicColors.neutral700
        )
    }
}

/** Enough grey rows to fill the space the first answers will take, and no more. */
private const val SEARCHING_SKELETON_ROWS = 4
