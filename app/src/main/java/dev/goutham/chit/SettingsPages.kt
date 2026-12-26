package dev.goutham.chit

import androidx.compose.runtime.Composable

/** [page] is settings, budget, categories, messages or excluded. */
@Composable internal fun SettingsPages(page:String,ui:UiState,vm:ChitViewModel,phone:PhoneActions,onOpen:(String)->Unit,onClose:()->Unit,onEntry:(Entry)->Unit){}
