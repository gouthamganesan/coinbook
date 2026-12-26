package dev.goutham.chit

import androidx.compose.runtime.Composable
import java.time.LocalDate

@Composable internal fun TodayScreen(ui:UiState,day:LocalDate,reading:String?,onDay:(LocalDate)->Unit,onEntry:(Entry)->Unit,onCheck:()->Unit,onSettings:()->Unit,onMessages:()->Unit){}
