package com.salman.herbalencyclopedia.data.ai.local

import android.os.Process
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Dedicated threads for everything the local model does (loading, inference callbacks,
 * text post-processing). Priority is slightly below default so the UI thread always wins;
 * native worker threads created during engine load inherit it. Not THREAD_PRIORITY_BACKGROUND
 * (10) on purpose: from 10 up Android moves the thread to the background cgroup, which
 * throttles inference too hard.
 */
object LocalLlmThread {

    private const val NICE = 9

    private val counter = AtomicInteger(0)

    val dispatcher = Executors.newFixedThreadPool(2) { runnable ->
        Thread({
            try {
                Process.setThreadPriority(NICE)
            } catch (e: Exception) {
            }
            runnable.run()
        }, "semo-llm-" + counter.incrementAndGet()).apply { isDaemon = true }
    }.asCoroutineDispatcher()
}
