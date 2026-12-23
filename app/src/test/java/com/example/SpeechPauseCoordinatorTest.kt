package com.example

import android.speech.RecognizerIntent
import com.example.ai.PersianSpeechRecognizerManager
import com.example.ai.SpeechPauseCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SpeechPauseCoordinatorTest {

    @Test
    fun `createGoogleSpeechPopupIntent sets 3 second silence timeout extras`() {
        val intent = PersianSpeechRecognizerManager.createGoogleSpeechPopupIntent(preferOffline = false)
        assertEquals(
            PersianSpeechRecognizerManager.SPEECH_COMPLETE_SILENCE_TIMEOUT_MS,
            intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 0L)
        )
        assertEquals(
            PersianSpeechRecognizerManager.SPEECH_POSSIBLY_COMPLETE_SILENCE_TIMEOUT_MS,
            intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 0L)
        )
        assertEquals(
            PersianSpeechRecognizerManager.SPEECH_MINIMUM_INPUT_LENGTH_MS,
            intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 0L)
        )
        assertTrue(
            intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 0L) >= 4500L
        )
        assertTrue(
            intent.getLongExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 0L) >= 3800L
        )
        assertEquals("fa-IR", intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE))
    }

    @Test
    fun `SpeechPauseCoordinator allows pauses under 3 seconds and stops after 3 seconds of silence`() {
        var nowMs = 1_000L
        val coordinator = SpeechPauseCoordinator(
            pauseGraceMs = PersianSpeechRecognizerManager.DEFAULT_PAUSE_GRACE_MS,
            clockMs = { nowMs }
        )

        // کاربر شروع به صحبت می‌کند
        nowMs = 1_500L
        assertEquals("خانم کریمی", coordinator.onPartial("خانم کریمی"))

        // مکث ۲.۴ ثانیه‌ای: موتور اندروید سگمنت اول را می‌بندد، اما هنوز کمتر از ۳ ثانیه از صحبت گذشته
        nowMs = 3_900L
        val afterFirst = coordinator.onSegmentCommitted("خانم کریمی")
        assertEquals("خانم کریمی", afterFirst)
        assertFalse(coordinator.hasTimedOut())
        assertEquals(600L, coordinator.remainingGraceMs())

        // کاربر بعد از ۲.۶ ثانیه ادامه جمله را می‌گوید
        nowMs = 4_100L
        val liveSecond = coordinator.onPartial("ستارخان کوچه سوم")
        assertEquals("خانم کریمی ستارخان کوچه سوم", liveSecond)

        // کاربر صحبت را تمام می‌کند و موتور نتیجه نهایی را برمی‌گرداند
        nowMs = 5_000L
        val afterSecond = coordinator.onSegmentCommitted("ستارخان کوچه سوم")
        assertEquals("خانم کریمی ستارخان کوچه سوم", afterSecond)

        // ۲.۹ ثانیه بعد از آخرین صحبت (۴۱۰۰ + ۲۹۰۰ = ۷۰۰۰): هنوز تمام نشده
        nowMs = 7_000L
        assertFalse(coordinator.hasTimedOut())
        assertEquals(100L, coordinator.remainingGraceMs())

        // پس از ۳ ثانیه کامل سکوت (۴۱۰۰ + ۳۰۰۰ = ۷۱۰۰): تایپ صوتی با حفظ متن متوقف می‌شود
        nowMs = 7_100L
        assertTrue(coordinator.hasTimedOut())
        assertEquals(0L, coordinator.remainingGraceMs())
        assertEquals("خانم کریمی ستارخان کوچه سوم", coordinator.commitPendingPartial())
    }
}
