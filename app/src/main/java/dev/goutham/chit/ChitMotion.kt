package dev.goutham.chit

import androidx.compose.animation.*
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp

internal val LocalMotionPageActive=staticCompositionLocalOf{true}

/** Compose owns interruption and Android's animator duration scale, including zero. */
@Composable internal fun ChitPageTransition(route:String,content:@Composable (String)->Unit){
 val distance=with(LocalDensity.current){32.dp.roundToPx()}
 AnimatedContent(targetState=route,modifier=Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).clipToBounds(),
  transitionSpec={
   val from=initialState.substringBefore(':');val to=targetState.substringBefore(':')
   val tabs=setOf("home","insights")
   val forms=setOf("add","import")
   val enter=fadeIn(tween(220,easing=LinearOutSlowInEasing))
   val exit=fadeOut(tween(140))
   val motion=when{
    from in tabs&&to in tabs->fadeIn(tween(180)) togetherWith fadeOut(tween(180))
    to in forms&&from !in forms->(enter+slideInVertically(tween(260,easing=LinearOutSlowInEasing)){distance}) togetherWith exit
    from in forms&&to !in forms->enter togetherWith (exit+slideOutVertically(tween(200,easing=FastOutSlowInEasing)){distance})
    else->{
     fun depth(page:String)=when(page){"home","insights"->0;"settings","add"->1;"excluded"->3;else->2}
     val direction=if(depth(to)>=depth(from))1 else -1
     (enter+slideInHorizontally(tween(240,easing=LinearOutSlowInEasing)){direction*distance}) togetherWith
      (exit+slideOutHorizontally(tween(180,easing=FastOutSlowInEasing)){-direction*distance/2})
    }
   }
   motion.using(null) // Screen constraints stay fixed; never animate the form's measured size.
  },label="Chit navigation"){visibleRoute->
   val active=visibleRoute==route
   CompositionLocalProvider(LocalMotionPageActive provides active){
    Box(if(active)Modifier.fillMaxSize()else Modifier.fillMaxSize().clearAndSetSemantics{}){
     content(visibleRoute)
     // An exiting screen remains drawn, but must not accept a second click or Back handler.
     if(!active)Box(Modifier.fillMaxSize().pointerInput(Unit){awaitPointerEventScope{
      while(true)awaitPointerEvent(PointerEventPass.Initial).changes.forEach{it.consume()}
     }})
    }
   }
  }
}
