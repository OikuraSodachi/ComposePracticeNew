package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.viewmodel.ListingDialogState
import com.todokanai.composepracticenew.viewmodel.ListingDialogViewModel

@Composable
fun rememberListingDialogState(): ListingDialogState = rememberScreenDialogState(hiltViewModel<ListingDialogViewModel>().state)
