package dev.goutham.chit

import androidx.compose.runtime.Composable
import java.time.LocalDate

@Composable internal fun MonthScreen(ui:UiState,onDay:(LocalDate)->Unit,onEntry:(Entry)->Unit,onCheck:()->Unit){}
