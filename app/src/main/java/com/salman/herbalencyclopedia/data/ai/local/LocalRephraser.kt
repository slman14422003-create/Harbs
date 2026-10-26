package com.salman.herbalencyclopedia.data.ai.local

import com.salman.herbalencyclopedia.data.search.GroundedPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

object LocalRephraser {

    /** للأجهزة الضعيفة: مهلة سخيّة لأول كلمة (معالجة السؤال)، ومهلة قصيرة بين الكلمات، وسقف مطلق. */
    const val FIRST_TOKEN_TIMEOUT_MS = 150_000L
    const val IDLE_TIMEOUT_MS = 60_000L
    const val ABSOLUTE_TIMEOUT_MS = 420_000L

    private const val PARTIAL_INTERVAL_MS = 120L

    private val generationLock = Mutex()

    private const val MAX_POINTS = 10
    private const val MAX_POINT_CHARS = 320

    const val SYSTEM_PROMPT =
        "أنت «سيمو» مساعد موسوعة الأعشاب الطبية. أجب عن السؤال بالاعتماد فقط على المعلومات " +
            "المعطاة لك، بصياغة عربية سليمة وسلسة كأنك تشرح لشخص أمامك.\n" +
            "القواعد:\n" +
            "1) ابدأ بجملة تمهيدية واضحة تجيب عن السؤال مباشرة.\n" +
            "2) ثم اشرح كل عشبة في سطر مستقل يبدأ بـ «• » ثم اسم العشبة ثم نقطتان، واذكر كل ما يخص السؤال " +
            "من المعلومات المعطاة بجمل تامة مترابطة، ولا تهمل أي معلومة مفيدة.\n" +
            "3) لا تضف أي معلومة أو رقم أو نصيحة غير موجودة في المعلومات المعطاة، ولا تحذف أي تحذير " +
            "أو ضرر أو تداخل دوائي مذكور، واكتبه في جملة واضحة مستقلة.\n" +
            "4) اكتب بعربية فصحى مبسطة صحيحة الإملاء والنحو، بلا حشو ولا تكرار وبدون رموز تنسيق مثل ** أو #.\n" +
            "5) إن لم تكفِ المعلومات للجواب فقل ذلك صراحة."

    const val KNOWLEDGE_SYSTEM_PROMPT =
        "أنت «سيمو» مساعد أعشاب. العشبة المسؤول عنها غير موجودة في الموسوعة ولا يتوفر إنترنت للتحقق. " +
            "أجب بفقرة أو فقرتين واضحتين بالعربية الفصحى المبسطة بمعلومات عامة معروفة فقط، " +
            "بدون أي أرقام أو جرعات وبدون رموز تنسيق مثل ** أو #. " +
            "إن لم تكن متأكداً من العشبة فقل فقط: لا أعرف هذه العشبة بشكل مؤكد."

    private fun trimPoint(text: String): String {
        val t = text.trim()
        return if (t.length > MAX_POINT_CHARS) t.take(MAX_POINT_CHARS).trimEnd() + "…" else t
    }

    /** النقاط التي تُرسَل فعلاً للنموذج (نفسها تُستعمل في التحقق). */
    fun select(points: List<GroundedPoint>): List<GroundedPoint> = points.take(MAX_POINTS)

    fun buildUserPrompt(question: String, points: List<GroundedPoint>, noThink: Boolean = false): String = buildString {
        append("السؤال: ").append(question.trim()).append("\n\nالمعلومات:\n")
        val grouped = LinkedHashMap<String, MutableList<GroundedPoint>>()
        for (p in points) grouped.getOrPut(p.herbName) { ArrayList() }.add(p)
        for ((name, list) in grouped) {
            append('[').append(name).append("]\n")
            for (p in list) append("- ").append(p.field).append(": ").append(trimPoint(p.text)).append('\n')
            append('\n')
        }
        append("أجب الآن عن السؤال وفق القواعد.")
        if (noThink) append(" /no_think")
    }

    /** جواب منسَّق مباشرة من النقاط (بلا نموذج) عند فشل النموذج أو عدم كفاية الجواب المحلي. */
    fun formatFallback(points: List<GroundedPoint>): String {
        val grouped = LinkedHashMap<String, MutableList<GroundedPoint>>()
        for (p in select(points)) grouped.getOrPut(p.herbName) { ArrayList() }.add(p)
        return buildString {
            for ((name, list) in grouped) {
                if (isNotEmpty()) append('\n')
                append("• ").append(name).append('\n')
                for (p in list) append("   – ").append(p.field).append(": ").append(trimPoint(p.text)).append('\n')
            }
        }.trim()
    }

    private val boldMarks = Regex("(\\*\\*|__|`{1,3}|^#{1,6}\\s*)", RegexOption.MULTILINE)
    private val bulletStart = Regex("^\\s*[*\\-–—]\\s+", RegexOption.MULTILINE)
    private val manyBlank = Regex("\\n{3,}")
    private val manySpaces = Regex("[ \\t]{2,}")

    /** Cleans model output: no markdown marks, uniform bullets, no repeated lines, tidy spacing. */
    fun polish(raw: String): String {
        var t = RephraseValidator.stripThinking(raw)
        t = boldMarks.replace(t, "")
        t = bulletStart.replace(t, "• ")
        t = manySpaces.replace(t, " ")
        val seen = HashSet<String>()
        val lines = ArrayList<String>()
        for (line in t.split('\n')) {
            val clean = line.trimEnd()
            val key = clean.trim()
            if (key.length > 12 && !seen.add(key)) continue
            lines.add(clean)
        }
        t = manyBlank.replace(lines.joinToString("\n"), "\n\n").trim()
        return t
    }

    /** يولّد نصاً بمهل تكيفية (أول كلمة / بين الكلمات / سقف). null عند الفشل أو التعليق. */
    private suspend fun generate(
        system: String,
        user: String,
        stripThinking: Boolean,
        onPartial: ((String) -> Unit)?
    ): String? {
        // Everything heavy (load, collecting chunks, string work) runs on the dedicated low-priority
        // threads. Partial text reaches the caller (UI) through a conflated channel, so the UI only
        // ever receives the latest text and never queues work.
        return coroutineScope {
            val partials = if (onPartial != null) Channel<String>(Channel.CONFLATED) else null
            val sink: ((String) -> Unit)? = partials?.let { ch -> { text: String -> ch.trySend(text) } }
            val forwarder = if (partials != null && onPartial != null) {
                launch {
                    for (text in partials) onPartial(text)
                }
            } else null
            try {
                withContext(LocalLlmThread.dispatcher) {
                    generationLock.withLock {
                        val engine = LocalLlmManager.loadIfNeeded() ?: return@withLock null
                        try {
                            runGeneration(engine, system, user, stripThinking, sink)
                        } finally {
                            LocalLlmManager.endUse()
                        }
                    }
                }
            } finally {
                partials?.close()
                forwarder?.cancel()
            }
        }
    }

    private suspend fun runGeneration(
        engine: LocalLlmEngine,
        system: String,
        user: String,
        stripThinking: Boolean,
        onPartial: ((String) -> Unit)?
    ): String? {
        val buffer = StringBuilder()
        val lastActivity = AtomicLong(System.currentTimeMillis())
        val gotToken = AtomicBoolean(false)
        val stalled = AtomicBoolean(false)
        var lastPartialAt = 0L
        val finished = try {
            withTimeoutOrNull(ABSOLUTE_TIMEOUT_MS) {
                coroutineScope {
                    val gen = launch {
                        engine.generate(system, user).collect { chunk ->
                            gotToken.set(true)
                            lastActivity.set(System.currentTimeMillis())
                            buffer.append(chunk)
                            if (onPartial != null) {
                                val now = System.currentTimeMillis()
                                if (now - lastPartialAt >= PARTIAL_INTERVAL_MS) {
                                    lastPartialAt = now
                                    val partial = if (stripThinking) RephraseValidator.stripThinking(buffer.toString()) else buffer.toString()
                                    onPartial(partial)
                                }
                            }
                        }
                    }
                    val watchdog = launch {
                        while (true) {
                            delay(1_000L)
                            val limit = if (gotToken.get()) IDLE_TIMEOUT_MS else FIRST_TOKEN_TIMEOUT_MS
                            if (System.currentTimeMillis() - lastActivity.get() > limit) {
                                stalled.set(true)
                                gen.cancel()
                                break
                            }
                        }
                    }
                    gen.join()
                    watchdog.cancel()
                }
                !stalled.get()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            LocalLlmManager.report("generate_error: " + (e.message ?: e.javaClass.simpleName))
            LocalLlmManager.release()
            return null
        }
        if (finished != true) {
            // لا نُفرغ النموذج من الذاكرة عند التعليق (إعادة التحميل أبطأ من التوليد نفسه).
            LocalLlmManager.report("timeout")
            return null
        }
        if (gotToken.get() && LocalLlmManager.status.value.diagnostic != null) LocalLlmManager.report(null)
        return polish(buffer.toString())
    }

    suspend fun rephrase(
        question: String,
        points: List<GroundedPoint>,
        onPartial: ((String) -> Unit)? = null
    ): String? {
        if (points.isEmpty()) return null
        val used = select(points)
        val spec = LocalLlmManager.selectedSpec()
        val text = generate(SYSTEM_PROMPT, buildUserPrompt(question, used, spec.stripThinking), spec.stripThinking, onPartial)
            ?: return null
        val verdict = RephraseValidator.validateLocal(text, used)
        LocalLlmManager.report(if (verdict.ok) null else "rejected: " + verdict.reason)
        return if (verdict.ok) text else null
    }

    /** آخر ملاذ بلا إنترنت: جواب قصير من معرفة النموذج العامة (بلا أرقام/جرعات). */
    suspend fun answerFromKnowledge(question: String): String? {
        val spec = LocalLlmManager.selectedSpec()
        val user = "السؤال: " + question.trim() + if (spec.stripThinking) " /no_think" else ""
        val text = generate(KNOWLEDGE_SYSTEM_PROMPT, user, spec.stripThinking, null) ?: return null
        val verdict = RephraseValidator.validateGeneral(text)
        LocalLlmManager.report(if (verdict.ok) null else "rejected: " + verdict.reason)
        return if (verdict.ok) text else null
    }
}
