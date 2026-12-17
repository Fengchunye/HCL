package top.haicube.hcl.desktop.ui

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith

/** Shared fade/slide transition for top-level pages and grouped tab switches. */
fun pageSwitchTransition(animationsEnabled: Boolean): ContentTransform =
    if (!animationsEnabled) {
        EnterTransition.None togetherWith ExitTransition.None
    } else {
        (
            fadeIn(animationSpec = tween(180)) +
                slideInHorizontally(animationSpec = tween(240)) { width -> width / 14 }
            ) togetherWith (
            fadeOut(animationSpec = tween(140)) +
                slideOutHorizontally(animationSpec = tween(200)) { width -> -width / 18 }
            )
    }
