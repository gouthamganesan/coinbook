package dev.goutham.chit

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

/** A green board that every white day sheet hangs from. Red only ever means "over" or "delete". */
@Immutable data class Paper(
 val board:Color,val onBoard:Color,val onBoardQuiet:Color,
 val sheet:Color,val ink:Color,val quiet:Color,val line:Color,val tint:Color,
 val green:Color,val onGreen:Color,val red:Color,val onRed:Color,
 val snack:Color,val onSnack:Color,val snackAction:Color,
 /** Calendar strength, lightest to strongest, with the ink that stays readable on each. */
 val heat:List<Pair<Color,Color>>,val dark:Boolean,
)
private val LightPaper=Paper(
 board=Color(0xff0b5a3e),onBoard=Color.White,onBoardQuiet=Color(0xffc4e2d4),
 sheet=Color.White,ink=Color(0xff10251c),quiet=Color(0xff4b6157),line=Color(0xffd5e0da),tint=Color(0xffe6f2ec),
 green=Color(0xff0b6b48),onGreen=Color.White,red=Color(0xffc4192b),onRed=Color.White,
 snack=Color(0xff10251c),onSnack=Color.White,snackAction=Color(0xff8fe5bd),
 heat=listOf(Color(0xffb9dccb) to Color(0xff10251c),Color(0xff74b797) to Color(0xff08271b),Color(0xff0b6b48) to Color.White),dark=false)
private val DarkPaper=Paper(
 board=Color(0xff0b3426),onBoard=Color(0xffe2f3ea),onBoardQuiet=Color(0xff9cc4b1),
 sheet=Color(0xff0f1613),ink=Color(0xffe6f0ea),quiet=Color(0xffa5b9ae),line=Color(0xff2b3a33),tint=Color(0xff1a2a23),
 green=Color(0xff74d6aa),onGreen=Color(0xff06281b),red=Color(0xffff9a98),onRed=Color(0xff3a0508),
 snack=Color(0xffdfeee6),onSnack=Color(0xff10251c),snackAction=Color(0xff0b6b48),
 heat=listOf(Color(0xff1f4b39) to Color(0xffe6f0ea),Color(0xff2f7a5b) to Color.White,Color(0xff8fe5bd) to Color(0xff06281b)),dark=true)

val LocalPaper=staticCompositionLocalOf{LightPaper}
internal val LocalCategoryLabels=staticCompositionLocalOf<Map<String,String>>{categories}

@OptIn(ExperimentalTextApi::class)
private fun anek(weight:Int,width:Float=100f)=Font(R.font.anek_latin,FontWeight(weight),variationSettings=FontVariation.Settings(FontVariation.weight(weight),FontVariation.width(width)))
internal val AnekText=FontFamily(anek(400),anek(500),anek(600),anek(700))
/** Condensed, heavy numerals, like the date on a tear-off calendar. */
internal val AnekNumeral=FontFamily(anek(600,85f),anek(800,78f))
internal val NumeralStyle=TextStyle(fontFamily=AnekNumeral,fontWeight=FontWeight(800),letterSpacing=(-.02).em,fontFeatureSettings="tnum, lnum")

private val PaperType=Typography().let{t->
 fun TextStyle.set(size:Int,line:Int,weight:Int)=copy(fontFamily=AnekText,fontSize=size.sp,lineHeight=line.sp,fontWeight=FontWeight(weight),letterSpacing=0.sp)
 t.copy(
  headlineMedium=t.headlineMedium.set(28,34,600),headlineSmall=t.headlineSmall.set(22,27,600),
  titleLarge=t.titleLarge.set(22,27,600),titleMedium=t.titleMedium.set(20,25,600),titleSmall=t.titleSmall.set(18,24,600),
  bodyLarge=t.bodyLarge.set(17,24,500),bodyMedium=t.bodyMedium.set(16,22,400),bodySmall=t.bodySmall.set(14,19,400),
  labelLarge=t.labelLarge.set(17,22,600),labelMedium=t.labelMedium.set(14,18,500),labelSmall=t.labelSmall.set(13,16,600),
 )
}

@Composable internal fun PaperTheme(theme:String,labels:Map<String,String>,content:@Composable ()->Unit){
 val dark=theme=="dark"||(theme=="system"&&isSystemInDarkTheme())
 val p=if(dark)DarkPaper else LightPaper
 val view=LocalView.current
 // The status bar always sits on the dark green board, so its icons stay light in both themes.
 SideEffect{(view.context as? Activity)?.let{WindowCompat.getInsetsController(it.window,view).apply{isAppearanceLightStatusBars=false;isAppearanceLightNavigationBars=!dark}}}
 val base=if(dark)darkColorScheme()else lightColorScheme()
 MaterialTheme(
  colorScheme=base.copy(primary=p.green,onPrimary=p.onGreen,primaryContainer=p.tint,onPrimaryContainer=p.ink,secondary=p.green,onSecondary=p.onGreen,secondaryContainer=p.tint,onSecondaryContainer=p.ink,
   tertiary=p.green,onTertiary=p.onGreen,tertiaryContainer=p.tint,onTertiaryContainer=p.ink,background=p.sheet,onBackground=p.ink,surface=p.sheet,onSurface=p.ink,surfaceVariant=p.tint,onSurfaceVariant=p.quiet,
   surfaceContainerLowest=p.sheet,surfaceContainerLow=p.sheet,surfaceContainer=p.sheet,surfaceContainerHigh=p.sheet,surfaceContainerHighest=p.tint,outline=if(dark)Color(0xff6f857a)else Color(0xff7d9187),outlineVariant=p.line,error=p.red,onError=p.onRed,surfaceTint=p.sheet),
  typography=PaperType,
  shapes=Shapes(extraSmall=RoundedCornerShape(12.dp),small=RoundedCornerShape(12.dp),medium=RoundedCornerShape(14.dp),large=RoundedCornerShape(24.dp),extraLarge=RoundedCornerShape(24.dp)),
 ){CompositionLocalProvider(LocalPaper provides p,LocalCategoryLabels provides labels,LocalContentColor provides p.ink,content=content)}
}
