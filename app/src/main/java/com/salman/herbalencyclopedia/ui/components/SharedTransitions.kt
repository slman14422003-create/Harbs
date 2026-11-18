package com.salman.herbalencyclopedia.ui.components

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnimatedScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** يوفّر نطاق الشاشة الحالية في NavHost كي تعمل انتقالات العنصر المشترك. */
@Composable
fun AnimatedContentScope.ProvideNavScope(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNavAnimatedScope provides this, content = content)
}

/** صورة العشبة المشتركة بين البطاقة وشاشة التفاصيل. تُعطَّل في الوضع الاقتصادي. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.herbSharedImage(herbId: String): Modifier {
    val transition = LocalSharedTransitionScope.current ?: return this
    val visibility = LocalNavAnimatedScope.current ?: return this
    if (!rememberSmoothMotionAllowed()) return this
    return with(transition) {
        this@herbSharedImage.sharedElement(
            sharedContentState = rememberSharedContentState(key = "herb-img-$herbId"),
            animatedVisibilityScope = visibility
        )
    }
}
