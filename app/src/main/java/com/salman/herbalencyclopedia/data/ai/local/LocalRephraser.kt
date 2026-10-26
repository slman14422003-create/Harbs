package com.salman.herbalencyclopedia.data.ai.local

import com.salman.herbalencyclopedia.data.search.GroundedPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

object LocalRephraser {

    /** للأجهزة الضعيفة: مهلة سخيّة لأول كلمة (معالجة السؤال)، ومهلة قصيرة بين الكلمات، وسقف مطلق. */
    const val FIRST_TOKEN_TIMEOUT_MS = 150_000L
    const val IDLE_TIMEOUT_MS = 60_000L
    const val ABSOLUTE_TIMEOUT_MS = 420_000L

    private const val FALLBACK_MAX_POINTS = 10
    private const val FALLBACK_POINT_CHARS = 320
    private const val PARTIAL_INTERVAL_MS = 150L

    private val generationLock = kotlinx.coroutines.sync.Mutex()

    const val SYSTEM_PROMPT =
        "أنت «سيمو» مساعد موسوعة الأعشاب الطبية. أجب عن السؤال بالاعتماد فقط على المعلومات " +
            "المعطاة لك.\n" +
            "القواعد:\n" +
            "1) ابدأ بالجواب مباشرة في جملة واحدة واضحة.\n" +
            "2) ثم اذكر كل عشبة في سطر مستقل يبدأ بـ «• » ثم اسم العشبة ثم نقطتان ثم المعلومة مختصرة.\n" +
            "3) لا تضف أي معلومة أو رقم أو نصيحة غير موجودة في المعلومات المعطاة، ولا تحذف أي تحذير أو ضرر مذكور.\n" +
            "4) اكتب بالعربية الفصحى المبسطة فقط وبدون رموز تنسيق مثل ** أو #.\n" +
            "5) إن لم تكفِ المعلومات للجواب فقل ذلك صراحة."

    const val KNOWLEDGE_SYSTEM_PROMPT =
        "أنت «سيمو» مساعد أعشاب. العشبة المسؤول عنها غير موجودة في الموسوعة ولا يتوفر إنترنت للتحقق. " +
            "أجب باختصار شديد (ثلاثة أسطر كحد أقصى) بالعربية الفصحى المبسطة بمعلومات عامة معروفة فقط، " +
            "بدون أي أرقام أو جرعات وبدون رموز تنسيق مثل ** أو #. " +
            "إن لم تكن متأكداً من العشبة فقل فقط: لا أعرف هذه العشبة بشكل مؤكد."

    private fun trimPoint(text: String, limit: Int): String {
        val t = text.trim()
        return if (t.length > limit) t.take(limit).trimEnd() + "…" else t
    }

    /** Cuts an over-long answer at the last line or sentence end so it never stops mid-word. */
    private fun cutAtBoundary(text: String, limit: Int): String {
        if (text.length <= limit) return text
        val head = text.take(limit)
        val cut = maxOf(head.lastIndexOf('\n'), head.lastIndexOf('.'), head.lastIndexOf('\u061F'))
        return (if (cut > limit / 2) head.take(cut + 1) else head).trimEnd()
    }

    /** النقاط التي تُرسَل فعلاً للنموذج (نفسها تُستعمل في التحقق). */
    fun select(points: List<GroundedPoint>): List<GroundedPoint> = points.take(LocalLlmManager.budget().maxPoints)

    fun buildUserPrompt(question: String, points: List<GroundedPoint>, noThink: Boolean = false): String = buildString {
        append("السؤال: ").append(question.trim()).append("\n\nالمعلومات:\n")
        val grouped = LinkedHashMap<String, MutableList<GroundedPoint>>()
        for (p in points) grouped.getOrPut(p.herbName) { ArrayList() }.add(p)
        val pointChars = LocalLlmManager.budget().pointChars
        for ((name, list) in grouped) {
            append('[').append(name).append("]\n")
            for (p in list) append("- ").append(p.field).append(": ").append(trimPoint(p.text, pointChars)).append('\n')
            append('\n')
        }
        append("أجب الآن عن السؤال وفق القواعد.")
        if (noThink) append(" /no_think")
    }

    /** جواب منسَّق مباشرة من النقاط (بلا نموذج) عند فشل النموذج أو عدم كفاية الجواب المحلي. */
    fun formatFallback(points: List<GroundedPoint>): String {
        val grouped = LinkedHashMap<String, MutableList<GroundedPoint>>()
        for (p in points.take(FALLBACK_MAX_POINTS)) grouped.getOrPut(p.herbName) { ArrayList() }.add(p)
        return buildString {
            for ((name, list) in grouped) {
                append("• ").append(name).append(": ")
                append(list.joinToString(" ") { "(${it.field}) ${trimPoint(it.text, FALLBACK_POINT_CHARS)}" })
                append('\n')
            }
        }.trim()
    }

    /** يولّد نصاً بمهل تكيفية (أول كلمة / بين الكلمات / سقف). null عند الفشل أو التعليق. */
    private suspend fun generate(
        system: String,
        user: String,
        stripThinking: Boolean,
        onPartial: ((String) -> Unit)?
    ): String? {
        return generationLock.withLock {
            val engine = LocalLlmManager.loadIfNeeded() ?: return@withLock null
            try {
                runGeneration(engine, system, user, stripThinking, onPartial)
            } finally {
                LocalLlmManager.endUse()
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
        val answerCap = LocalLlmManager.budget().maxAnswerChars
        var lastPartialAt = 0L
        val finished = try {
            withTimeoutOrNull(ABSOLUTE_TIMEOUT_MS) {
                coroutineScope {
                    val gen = launch {
                        engine.generate(system, user).collect { chunk ->
                            gotToken.set(true)
                            lastActivity.set(System.currentTimeMillis())
                            buffer.append(chunk)
                            val visibleLength = buffer.length
                            if (onPartial != null) {
                                val now = System.currentTimeMillis()
                                if (now - lastPartialAt >= PARTIAL_INTERVAL_MS) {
                                    lastPartialAt = now
                                    val partial = if (stripThinking) RephraseValidator.stripThinking(buffer.toString()) else buffer.toString()
                                    onPartial(cutAtBoundary(partial, answerCap))
                                }
                            }
                            if (!stripThinking && visibleLength > answerCap + 200) {
                                throw CancellationException("answer cap reached")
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
        return cutAtBoundary(RephraseValidator.stripThinking(buffer.toString()), answerCap)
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
