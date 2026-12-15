package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.ui.VmEnv
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class DiscardTest {

    private suspend fun VmEnv.voiceNote(): Long {
        val id = assertIs<StartResult.Started>(service.startVoice()).id
        recorder.record(1_000)
        service.finishVoice()
        return id
    }

    @Test
    fun descartar_la_saca_de_la_bandeja_y_marca_la_hora() = runTest {
        val env = VmEnv(this)
        val id = env.voiceNote()
        val at = env.clock.now()

        env.service.discard(id)

        val c = env.repo.get(id)!!
        assertEquals(CaptureStatus.DISCARDED, c.status)
        assertEquals(at, c.statusChangedAt)
        assertTrue(env.repo.inbox().isEmpty())
    }

    @Test
    fun deshacer_la_devuelve_a_la_bandeja() = runTest {
        val env = VmEnv(this)
        val id = env.voiceNote()
        env.service.discard(id)
        env.clock.advance(4.seconds)

        env.service.undoDiscard(id)

        val c = env.repo.get(id)!!
        assertEquals(CaptureStatus.PENDING, c.status)
        assertNull(c.statusChangedAt)
        assertEquals(listOf(id), env.repo.inbox().map { it.id })
    }

    @Test
    fun la_purga_borra_fila_y_audio_a_los_5_segundos_y_no_antes() = runTest {
        val env = VmEnv(this)
        val id = env.voiceNote()
        val file = env.repo.get(id)!!.audioFile!!
        env.service.discard(id)

        env.clock.advance(4_999.milliseconds)
        env.maintenance.purgeDiscarded()
        assertEquals(CaptureStatus.DISCARDED, env.repo.get(id)!!.status)
        assertTrue(env.files.exists(file))

        env.clock.advance(1.milliseconds)
        env.maintenance.purgeDiscarded()
        assertNull(env.repo.get(id))
        assertTrue(!env.files.exists(file))
    }

    @Test
    fun un_descarte_que_vencio_con_la_app_cerrada_se_purga_al_reabrir() = runTest {
        val env = VmEnv(this)
        val id = env.voiceNote()
        env.service.discard(id)
        env.clock.advance(1.seconds) // la app se cierra aquí, antes de los 5 s
        env.clock.advance(1.seconds * 60 * 60) // y se reabre una hora después

        env.maintenance.run()

        assertNull(env.repo.get(id))
        assertTrue(env.files.files.isEmpty())
    }
}
