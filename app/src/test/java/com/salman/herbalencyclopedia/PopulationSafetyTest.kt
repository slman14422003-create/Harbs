package com.salman.herbalencyclopedia

import com.salman.herbalencyclopedia.data.ai.PopulationSafety
import com.salman.herbalencyclopedia.data.ai.SemoPipeline
import com.salman.herbalencyclopedia.data.ai.WebGather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PopulationSafetyTest {

    @Test
    fun detectsPregnancyListQuestions() {
        assertEquals(PopulationSafety.Group.PREGNANCY, PopulationSafety.detect("ما هي الأعشاب الآمنة أثناء الحمل؟"))
        assertEquals(PopulationSafety.Group.PREGNANCY, PopulationSafety.detect("أعشاب ممنوعة للحامل"))
        assertEquals(PopulationSafety.Group.CHILDREN, PopulationSafety.detect("ما الأعشاب الآمنة للأطفال؟"))
    }

    @Test
    fun ignoresSingleHerbAndUnrelatedQuestions() {
        assertNull(PopulationSafety.detect("ما فوائد الزنجبيل؟"))
        assertNull(PopulationSafety.detect("هل الزنجبيل آمن؟"))
        assertNull(PopulationSafety.detect("اقترح عشبة للنوم"))
    }

    @Test
    fun answerSeparatesWarningsAndNeverCallsMissingSafe() {
        val text = PopulationSafety.answer(PopulationSafety.Group.PREGNANCY, SemoTestData.herbs)
        assertTrue(text.contains("الميرمية"))
        assertTrue(text.contains("الحلبة"))
        // النعناع لا يذكر الحمل: لا يظهر كعشبة آمنة.
        assertFalse(text.contains("النعناع"))
        assertTrue(text.contains("لا يعني أنها آمنة"))
    }

    @Test
    fun webLookupNeverFiresForGeneralQuestions() {
        assertNull(WebGather.candidateName("ما هي الأعشاب الآمنة أثناء الحمل؟"))
        assertNotNull(WebGather.candidateName("ما فوائد الشمندر؟"))
    }

    @Test
    fun insufficientRepliesEscalateOnline() {
        assertTrue(SemoPipeline.isInsufficientReply("لم أجد في الموسوعة معلومات كافية للإجابة"))
        assertTrue(SemoPipeline.isInsufficientReply("🔸 النعناع:\nلا توجد تحذيرات أو أضرار مسجّلة في الموسوعة لهذه العشبة."))
        assertFalse(SemoPipeline.isInsufficientReply("🔸 الميرمية: لا تناسب الحامل والمرضع"))
        assertTrue(SemoPipeline.isRefusalReply("لست متأكداً من هذه المعلومة"))
    }
}
