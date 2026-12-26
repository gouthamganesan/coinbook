package dev.goutham.chit

import androidx.compose.runtime.Composable

/** id 0 is a new entry filled in by hand. */
@Composable internal fun EntrySheet(entry:Entry,ui:UiState,vm:ChitViewModel,onDismiss:()->Unit,onSplit:(Entry)->Unit){}
