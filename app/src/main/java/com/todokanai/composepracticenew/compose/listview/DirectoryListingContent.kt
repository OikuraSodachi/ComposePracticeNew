package com.todokanai.composepracticenew.compose.listview

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.dialog.UnreadableEntriesDialog
import com.todokanai.composepracticenew.model.ListingFailureReason
import com.todokanai.composepracticenew.ui.model.ListingUiState
import com.todokanai.composepracticenew.ui.model.asString
import com.todokanai.composepracticenew.viewmodel.ListingDialogState

@Composable
fun DirectoryListingContent(
    modifier: Modifier,
    listing: ListingUiState,
    onRetry: () -> Unit,
    dialogState: ListingDialogState,
    content: @Composable (ListingUiState.Loaded) -> Unit
) {
    when (listing) {
        ListingUiState.NoPath -> Box(modifier = modifier)
        ListingUiState.Loading -> Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is ListingUiState.Failed -> ListingFailureNotice(modifier = modifier, failure = listing, onRetry = onRetry)
        is ListingUiState.Loaded -> Box(modifier = modifier) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (listing.unreadable.isNotEmpty()) {
                    PartiallyUnreadableNotice(
                        count = listing.unreadable.size,
                        onClick = { dialogState.openUnreadableEntries(listing.unreadable) }
                    )
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        listing.items.isNotEmpty() -> content(listing)
                        listing.unreadable.isEmpty() -> Text(
                            modifier = Modifier
                                .fillMaxSize()
                                .wrapContentSize(),
                            text = stringResource(R.string.empty_directory)
                        )
                    }
                }
            }
            if (listing.isRefreshing) RefreshingIndicator(modifier = Modifier.align(Alignment.TopCenter))
        }
    }

    dialogState.unreadableEntries?.let { reasons ->
        key(dialogState.openId) {
            UnreadableEntriesDialog(reasons = reasons, onDismiss = dialogState::dismissUnreadableEntries)
        }
    }
}

@Composable
private fun RefreshingIndicator(modifier: Modifier) {
    LinearProgressIndicator(modifier = modifier.fillMaxWidth())
}

@Composable
private fun PartiallyUnreadableNotice(count: Int, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(
            text = stringResource(R.string.listing_partially_unreadable, count),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f, fill = false)
        )
        Icon(
            imageVector = Icons.Default.Info,
            contentDescription = null,
            modifier = Modifier.padding(start = 4.dp).size(16.dp)
        )
    }
}

@Composable
private fun ListingFailureNotice(modifier: Modifier, failure: ListingUiState.Failed, onRetry: () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .wrapContentSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = stringResource(failureMessageRes(failure.reason)), textAlign = TextAlign.Center)
        failure.detail?.let {
            Text(text = it.asString(), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
        Button(onClick = onRetry) {
            Text(text = stringResource(R.string.btn_retry))
        }
    }
}

@StringRes
private fun failureMessageRes(reason: ListingFailureReason): Int = when (reason) {
    ListingFailureReason.UNREADABLE -> R.string.listing_failed_unreadable
    ListingFailureReason.CONNECTION_LOST -> R.string.listing_failed_connection
    ListingFailureReason.UNEXPECTED -> R.string.listing_failed_unexpected
}
