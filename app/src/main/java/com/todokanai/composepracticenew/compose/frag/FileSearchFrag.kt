package com.todokanai.composepracticenew.compose.frag

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.holder.SearchResultHolder
import com.todokanai.composepracticenew.compose.listview.rememberTypeIcons
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import com.todokanai.composepracticenew.ui.model.LocalSelectMode
import com.todokanai.composepracticenew.ui.model.SearchResult
import com.todokanai.composepracticenew.ui.model.SearchStatus
import com.todokanai.composepracticenew.ui.model.SearchUiState
import com.todokanai.composepracticenew.viewmodel.FileSearchViewModel
import com.todokanai.inputpolicy.ExhaustLauncher

@Composable
fun FileSearchFrag(
    modifier: Modifier,
    selectMode: LocalSelectMode,
    viewModel: FileSearchViewModel,
    navigating: ExhaustLauncher
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return

    BackHandler(onBack = viewModel::close)

    Column(modifier = modifier.fillMaxSize()) {
        SearchField(query = viewModel.query, onQueryChange = viewModel::onQueryChange, onClose = viewModel::close)
        if (state.status == SearchStatus.Searching) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (state.status == SearchStatus.LimitReached) {
            Text(
                text = stringResource(R.string.search_limit_reached, state.results.size),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        if (state.unreadableCount > 0) {
            Text(
                text = stringResource(R.string.search_unreadable, state.unreadableCount),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
        Box(modifier = Modifier.weight(1f)) {
            SearchResultContent(
                state = state,
                onResultClick = { viewModel.onResultClick(it, selectMode, navigating) },
                onOpenLocation = { viewModel.onOpenLocation(it, navigating) }
            )
        }
    }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, onClose: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    val focusManager = LocalFocusManager.current

    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        placeholder = { Text(stringResource(R.string.search_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        leadingIcon = {
            IconButton(onClick = onClose) {
                Icon(imageVector = Icons.Default.ArrowBack, contentDescription = stringResource(R.string.search_close))
            }
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(imageVector = Icons.Default.Clear, contentDescription = stringResource(R.string.search_clear))
                }
            }
        }
    )
}

@Composable
private fun SearchResultContent(
    state: SearchUiState,
    onResultClick: (FileHolderItem) -> Unit,
    onOpenLocation: (location: String) -> Unit
) {
    if (state.results.isNotEmpty()) {
        SearchResultList(results = state.results, onResultClick = onResultClick, onOpenLocation = onOpenLocation)
        return
    }
    when (state.status) {
        SearchStatus.Finished -> CenteredNotice(text = stringResource(R.string.search_no_results))
        SearchStatus.NoStorage -> CenteredNotice(text = stringResource(R.string.search_no_storage))
        SearchStatus.Idle, SearchStatus.Searching, SearchStatus.LimitReached -> Unit
    }
}

@Composable
private fun SearchResultList(
    results: List<SearchResult>,
    onResultClick: (FileHolderItem) -> Unit,
    onOpenLocation: (location: String) -> Unit
) {
    val typeIcons = rememberTypeIcons()
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(results) { result ->
            SearchResultHolder(
                modifier = Modifier,
                result = result,
                typeIcons = typeIcons,
                onClick = { onResultClick(result.item) },
                onOpenLocation = onOpenLocation
            )
        }
    }
}

@Composable
private fun CenteredNotice(text: String) {
    Text(
        text = text,
        modifier = Modifier
            .fillMaxSize()
            .wrapContentSize(Alignment.Center)
    )
}
