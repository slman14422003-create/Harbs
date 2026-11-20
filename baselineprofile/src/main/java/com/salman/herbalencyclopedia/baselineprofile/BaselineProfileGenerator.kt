package com.salman.herbalencyclopedia.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        val base = "com.salman.herbalencyclopedia"
        val pm = InstrumentationRegistry.getInstrumentation().context.packageManager
        fun installed(pkg: String) = try { pm.getPackageInfo(pkg, 0); true } catch (e: Exception) { false }
        // نكهة public لها applicationIdSuffix = ".user" — نختار الحزمة المنصَّبة فعلاً
        val packageName = InstrumentationRegistry.getArguments().getString("targetAppId")
            ?.takeIf { it.isNotBlank() }
            ?: listOf("$base.user", base).firstOrNull { installed(it) }
            ?: base
        rule.collect(packageName = packageName, includeInStartupProfile = true) {
            pressHome()
            startActivityAndWait()
            device.waitForIdle()
            device.wait(Until.findObject(By.text("\u0623\u0648\u0627\u0641\u0642\u0020\u0648\u0623\u062A\u0627\u0628\u0639")), 45_000)?.click()
            device.waitForIdle()
            Thread.sleep(8_000)
            val w = device.displayWidth
            val h = device.displayHeight
            fun scrollDown() = device.swipe(w / 2, (h * 0.75).toInt(), w / 2, (h * 0.25).toInt(), 24)
            fun scrollUp() = device.swipe(w / 2, (h * 0.25).toInt(), w / 2, (h * 0.75).toInt(), 24)
            repeat(3) { scrollDown(); device.waitForIdle() }
            repeat(3) { scrollUp(); device.waitForIdle() }
            listOf(0.2f, 0.4f, 0.6f, 0.8f).forEach { x ->
                device.click((w * x).toInt(), (h * 0.94).toInt())
                device.waitForIdle()
                Thread.sleep(1_500)
                repeat(2) { scrollDown(); device.waitForIdle() }
                repeat(2) { scrollUp(); device.waitForIdle() }
            }
        }
    }
}
