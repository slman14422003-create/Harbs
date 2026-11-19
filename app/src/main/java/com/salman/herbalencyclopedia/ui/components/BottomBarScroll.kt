package com.salman.herbalencyclopedia.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource

@Stable
class BottomBarVisibility {
    var visible by mutableStateOf(true)

    fun show() {
        visible = true
    }
}

val LocalBottomBarVisibility = compositionLocalOf { BottomBarVisibility() }

@Composable
fun rememberBottomBarVisibility(): BottomBarVisibility = remember { BottomBarVisibility() }

fun BottomBarVisibility.nestedScrollConnection(threshold: Float = 72f): NestedScrollConnection =
    object : NestedScrollConnection {
        private var accumulated = 0f

        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            val dy = available.y
            if (dy == 0f) return Offset.Zero
            if (accumulated != 0f && (dy > 0f) != (accumulated > 0f)) accumulated = 0f
            accumulated += dy
            if (accumulated < -threshold) {
                if (visible) visible = false
                accumulated = 0f
            } else if (accumulated > threshold) {
                if (!visible) visible = true
                accumulated = 0f
            }
            return Offset.Zero
        }
    }
