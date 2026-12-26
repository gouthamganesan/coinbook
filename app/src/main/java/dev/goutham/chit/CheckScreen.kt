package dev.goutham.chit

import androidx.compose.runtime.Composable

/** [focus] is a source ID to show first, e.g. from a notification. */
@Composable internal fun CheckScreen(ui:UiState,vm:ChitViewModel,focus:String?,onToday:()->Unit,onSplit:(Entry,String)->Unit){}
