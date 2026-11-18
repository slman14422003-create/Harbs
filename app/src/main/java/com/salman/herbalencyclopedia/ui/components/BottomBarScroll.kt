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

fun BottomBarVisibility.nestedScrollConnection(threshold: Float = 6f): NestedScrollConnection =
    object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (available.y < -threshold) {
                if (visible) visible = false
            } else if (available.y > threshold) {
                if (!visible) visible = true
            }
            return Offset.Zero
        }
    }
