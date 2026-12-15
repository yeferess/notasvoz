package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.capture.model.CaptureSource
import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.createTestDatabase
import com.yeferess.notasvoz.createTestDriver
import com.yeferess.notasvoz.fakes.FailingDriver
import com.yeferess.notasvoz.fakes.FakeAudioFileStore
import com.yeferess.notasvoz.fakes.FakeClock
import com.yeferess.notasvoz.fakes.FakeVoiceRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CaptureServiceKeyboardTest {

    private class Env(test: TestScope) {
        val dispatcher = UnconfinedTestDispatcher(test.testScheduler)
        val driver = FailingDriver(createTestDriver())
        val db = createTestDatabase(driver)
        val clock = FakeClock(scheduler = test.testScheduler)
        val files = FakeAudioFileStore()
        val repo = CaptureRepository(db)
        val drafts = DraftRepository(db)
        val service = CaptureService(
            repo, FakeVoiceRecorder(files), files, clock,
            scope = CoroutineScope(test.backgroundScope.coroutineContext + dispatcher),
            io = dispatcher,
            drafts = drafts,
        )
    }

    @Test
    fun guardar_crea_una_nota_pendiente_de_teclado_sin_audio_y_vacia_el_borrador() = runTest {
        val env = Env(this)
        env.drafts.save("  café 5 mil ", env.clock.now())

        val saved = assertIs<SaveResult.Saved>(env.service.saveKeyboard("  café 5 mil "))

        val c = env.repo.get(saved.id)!!
        assertEquals(CaptureSource.KEYBOARD, c.source)
        assertEquals(CaptureStatus.PENDING, c.status)
        assertEquals("café 5 mil", c.text)
        assertNull(c.audioFile)
        assertNull(c.audioDurationMs)
        assertEquals(env.clock.now(), c.createdAt)
        assertEquals("", env.drafts.load())
    }

    @Test
    fun un_texto_invalido_no_crea_nota_ni_toca_el_borrador() = runTest {
        val env = Env(this)
        env.drafts.save("   ", env.clock.now())
        assertEquals(SaveResult.Invalid, env.service.saveKeyboard("   "))
        assertEquals(SaveResult.Invalid, env.service.saveKeyboard("a".repeat(1001)))
        assertTrue(env.repo.inbox().isEmpty())
        assertEquals("   ", env.drafts.load())
    }

    @Test
    fun sin_espacio_no_crea_la_nota_y_el_borrador_queda_intacto() = runTest {
        val env = Env(this)
        env.drafts.save("arriendo 1 millón", env.clock.now())
        env.driver.failWrites = true

        assertEquals(SaveResult.StorageFull, env.service.saveKeyboard("arriendo 1 millón"))

        env.driver.failWrites = false
        assertTrue(env.repo.inbox().isEmpty())
        assertEquals("arriendo 1 millón", env.drafts.load())
    }
}
