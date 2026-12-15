package com.yeferess.notasvoz.capture

import com.yeferess.notasvoz.capture.model.CaptureStatus
import com.yeferess.notasvoz.ui.VmEnv
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days

class MaintenanceCleanupTest {

    private suspend fun VmEnv.voiceNote(text: String = "gasté 5 mil"): Long {
        val id = assertIs<StartResult.Started>(service.startVoice()).id
        recorder.record(1_000)
        recorder.emitTranscript(text)
        service.finishVoice()
        return id
    }

    @Test
    fun borra_el_audio_vencido_y_conserva_el_texto() = runTest {
        val env = VmEnv(this)
        val old = env.voiceNote("viejo")
        val recent = env.voiceNote("reciente")
        val pending = env.voiceNote("pendiente")
        val oldFile = env.repo.get(old)!!.audioFile!!
        env.repo.markProcessed(old, env.clock.now())
        env.clock.advance(20.days)
        env.repo.markProcessed(recent, env.clock.now())
        env.clock.advance(10.days) // old: 30 días; recent: 10 días

        env.maintenance.run()

        val o = env.repo.get(old)!!
        assertNull(o.audioFile)
        assertEquals("viejo", o.text)
        assertEquals(CaptureStatus.PROCESSED, o.status)
        assertFalse(env.files.exists(oldFile))
        assertTrue(env.files.exists(env.repo.get(recent)!!.audioFile!!))
        assertTrue(env.files.exists(env.repo.get(pending)!!.audioFile!!))
    }

    @Test
    fun borra_los_archivos_que_no_pertenecen_a_ninguna_nota_salvo_la_grabacion_en_curso() = runTest {
        val env = VmEnv(this)
        val kept = env.voiceNote()
        env.files.putWav("capture_999.wav", 1_000)
        env.files.putWav("basura.tmp", 10)
        val active = assertIs<StartResult.Started>(env.service.startVoice()).id
        env.recorder.record(1_000)

        env.maintenance.run()

        assertEquals(
            setOf(env.repo.get(kept)!!.audioFile!!, "capture_$active.wav"),
            env.files.files.keys,
        )
    }

    @Test
    fun ejecutar_dos_veces_da_el_mismo_resultado() = runTest {
        val env = VmEnv(this)
        val id = env.voiceNote()
        env.repo.markProcessed(id, env.clock.now())
        env.files.putWav("huerfano.wav", 500)
        env.clock.advance(31.days)

        env.maintenance.run()
        val once = env.repo.get(id) to env.files.files.keys.toSet()
        env.maintenance.run()
        assertEquals(once, env.repo.get(id) to env.files.files.keys.toSet())
    }
}
