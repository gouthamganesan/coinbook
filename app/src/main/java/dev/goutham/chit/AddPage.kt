package dev.goutham.chit

import androidx.compose.runtime.Composable

@Composable internal fun AddPage(ui:UiState,vm:ChitViewModel,onClose:()->Unit,onByHand:()->Unit,onSaved:(List<Entry>)->Unit,onEntry:(Entry)->Unit){}
