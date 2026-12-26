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

/** A black board that every white day sheet hangs from. Red only ever means "over" or "delete". */
@Immutable data class Paper(
 val board:Color,val onBoard:Color,val onBoardQuiet:Color,
 val sheet:Color,val ink:Color,val quiet:Color,val line:Color,val tint:Color,
 val accent:Color,val onAccent:Color,val red:Color,val onRed:Color,
 val snack:Color,val onSnack:Color,val snackAction:Color,
 /** Calendar strength, lightest to strongest, with the ink that stays readable on each. */
 val heat:List<Pair<Color,Color>>,val dark:Boolean,
)
private val LightPaper=Paper(
 board=Color(0xff111111),onBoard=Color.White,onBoardQuiet=Color(0xffbdbdbd),
 sheet=Color.White,ink=Color(0xff141414),quiet=Color(0xff595959),line=Color(0xffdedede),tint=Color(0xfff1f1f1),
 accent=Color(0xff141414),onAccent=Color.White,red=Color(0xffc4192b),onRed=Color.White,
 snack=Color(0xff383838),onSnack=Color(0xffededed),snackAction=Color.White,
 heat=listOf(Color(0xffd6d6d6) to Color(0xff141414),Color(0xff969696) to Color.Black,Color(0xff141414) to Color.White),dark=false)
private val DarkPaper=Paper(
 board=Color(0xff1c1c1c),onBoard=Color(0xfff2f2f2),onBoardQuiet=Color(0xffababab),
 sheet=Color.Black,ink=Color(0xfff2f2f2),quiet=Color(0xffababab),line=Color(0xff2e2e2e),tint=Color(0xff1c1c1c),
 accent=Color(0xfff2f2f2),onAccent=Color(0xff111111),red=Color(0xffff9a98),onRed=Color(0xff3a0508),
 snack=Color(0xffededed),onSnack=Color(0xff333333),snackAction=Color.Black,
 heat=listOf(Color(0xff363636) to Color(0xfff2f2f2),Color(0xff6b6b6b) to Color.White,Color(0xfff2f2f2) to Color(0xff111111)),dark=true)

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
 // The status bar always sits on the dark board, so its icons stay light in both themes.
 SideEffect{(view.context as? Activity)?.let{WindowCompat.getInsetsController(it.window,view).apply{isAppearanceLightStatusBars=false;isAppearanceLightNavigationBars=!dark}}}
 val base=if(dark)darkColorScheme()else lightColorScheme()
 MaterialTheme(
  colorScheme=base.copy(primary=p.accent,onPrimary=p.onAccent,primaryContainer=p.tint,onPrimaryContainer=p.ink,secondary=p.accent,onSecondary=p.onAccent,secondaryContainer=p.tint,onSecondaryContainer=p.ink,
   tertiary=p.accent,onTertiary=p.onAccent,tertiaryContainer=p.tint,onTertiaryContainer=p.ink,background=p.sheet,onBackground=p.ink,surface=p.sheet,onSurface=p.ink,surfaceVariant=p.tint,onSurfaceVariant=p.quiet,
   surfaceContainerLowest=p.sheet,surfaceContainerLow=p.sheet,surfaceContainer=p.sheet,surfaceContainerHigh=p.sheet,surfaceContainerHighest=p.tint,outline=if(dark)Color(0xff757575)else Color(0xff767676),outlineVariant=p.line,error=p.red,onError=p.onRed,surfaceTint=p.sheet),
  typography=PaperType,
  shapes=Shapes(extraSmall=RoundedCornerShape(12.dp),small=RoundedCornerShape(12.dp),medium=RoundedCornerShape(14.dp),large=RoundedCornerShape(24.dp),extraLarge=RoundedCornerShape(24.dp)),
 ){CompositionLocalProvider(LocalPaper provides p,LocalCategoryLabels provides labels,LocalContentColor provides p.ink,content=content)}
}
