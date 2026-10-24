package com.salman.herbalencyclopedia.data.ai.local

import com.salman.herbalencyclopedia.data.search.GroundedPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

object LocalRephraser {

    /** للأجهزة الضعيفة: مهلة سخيّة لأول كلمة (معالجة السؤال)، ومهلة قصيرة بين الكلمات، وسقف مطلق. */
    const val FIRST_TOKEN_TIMEOUT_MS = 150_000L
    const val IDLE_TIMEOUT_MS = 60_000L
    const val ABSOLUTE_TIMEOUT_MS = 420_000L

    private const val MAX_POINTS = 8
    private const val MAX_POINT_CHARS = 320

    const val SYSTEM_PROMPT =
        "أنت «سيمو» مساعد موسوعة الأعشاب الطبية. أجب عن السؤال بالاعتماد فقط على المعلومات " +
            "المعطاة لك من الموسوعة.\n" +
            "القواعد:\n" +
            "1) ابدأ بالجواب مباشرة في جملة واحدة واضحة.\n" +
            "2) ثم اذكر كل عشبة في سطر مستقل يبدأ بـ «• » ثم اسم العشبة ثم نقطتان ثم المعلومة مختصرة.\n" +
            "3) لا تضف أي معلومة أو رقم أو نصيحة غير موجودة في المعلومات المعطاة، ولا تحذف أي تحذير أو ضرر مذكور.\n" +
            "4) اكتب بالعربية الفصحى المبسطة فقط وبدون رموز تنسيق مثل ** أو #.\n" +
            "5) إن لم تكفِ المعلومات للجواب فقل ذلك صراحة."

    private fun trimPoint(text: String): String {
        val t = text.trim()
        return if (t.length > MAX_POINT_CHARS) t.take(MAX_POINT_CHARS).trimEnd() + "…" else t
    }

    /** النقاط التي تُرسَل فعلاً للنموذج (نفسها تُستعمل في التحقق). */
    fun select(points: List<GroundedPoint>): List<GroundedPoint> = points.take(MAX_POINTS)

    fun buildUserPrompt(question: String, points: List<GroundedPoint>, noThink: Boolean = false): String = buildString {
        append("السؤال: ").append(question.trim()).append("\n\nالمعلومات من الموسوعة:\n")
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

    /** جواب منسَّق مباشرة من نصوص الموسوعة (بلا نموذج) عند فشل النموذج أو عدم كفاية الجواب المحلي. */
    fun formatFallback(points: List<GroundedPoint>): String {
        val grouped = LinkedHashMap<String, MutableList<GroundedPoint>>()
        for (p in select(points)) grouped.getOrPut(p.herbName) { ArrayList() }.add(p)
        return buildString {
            for ((name, list) in grouped) {
                append("• ").append(name).append(": ")
                append(list.joinToString(" ") { "(${it.field}) ${trimPoint(it.text)}" })
                append('\n')
            }
        }.trim()
    }

    suspend fun rephrase(
        question: String,
        points: List<GroundedPoint>,
        onPartial: ((String) -> Unit)? = null
    ): String? {
        if (points.isEmpty()) return null
        val used = select(points)
        val engine = LocalLlmManager.loadIfNeeded() ?: return null
        val spec = LocalLlmManager.selectedSpec()
        val buffer = StringBuilder()
        val lastActivity = AtomicLong(System.currentTimeMillis())
        val gotToken = AtomicBoolean(false)
        val stalled = AtomicBoolean(false)
        val finished = try {
            withTimeoutOrNull(ABSOLUTE_TIMEOUT_MS) {
                coroutineScope {
                    val gen = launch {
                        engine.generate(SYSTEM_PROMPT, buildUserPrompt(question, used, spec.stripThinking))
                            .collect { chunk ->
                                gotToken.set(true)
                                lastActivity.set(System.currentTimeMillis())
                                buffer.append(chunk)
                                if (onPartial != null) {
                                    val partial = if (spec.stripThinking) RephraseValidator.stripThinking(buffer.toString()) else buffer.toString()
                                    onPartial(partial)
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
            // انتهت المهلة: لا نُفرغ النموذج من الذاكرة (إعادة التحميل أبطأ من التوليد نفسه).
            LocalLlmManager.report("timeout")
            return null
        }
        val text = RephraseValidator.stripThinking(buffer.toString())
        val verdict = RephraseValidator.validateLocal(text, used)
        LocalLlmManager.report(if (verdict.ok) null else "rejected: " + verdict.reason)
        return if (verdict.ok) text else null
    }
}
