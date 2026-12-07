package com.example

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import com.example.audio.dsp.SondraOutputFormatProcessor
import com.example.data.model.AudioOutputPlugin
import com.example.data.model.OutputBitDepth
import com.example.data.model.ResamplerQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@UnstableApi
class ExampleRobolectricTest {

    @Test
    fun `read Sondra app identity from context and BuildConfig`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Sondra", context.getString(R.string.app_name))
        assertEquals("Amir.Inc", context.getString(R.string.developer_name))
        assertEquals("Amir.Inc", BuildConfig.DEVELOPER_NAME)
        assertEquals("1.0.1", BuildConfig.APP_VERSION_NAME)
        assertEquals("com.audio.sondra", BuildConfig.APPLICATION_ID)
    }

    @Test
    fun `lanczos4 sinc resampler upsamples 44100 to 96000 into 24-bit packed output cleanly`() {
        val processor = SondraOutputFormatProcessor(verifyWithAudioTrackProbe = false)
        processor.updateConfig(
            SondraOutputFormatProcessor.OutputFormatConfig(
                outputPlugin = AudioOutputPlugin.HIRES_AUDIOTRACK,
                targetBitDepth = OutputBitDepth.PCM_24,
                targetSampleRateHz = 96_000,
                resamplerQuality = ResamplerQuality.SINC_AUDIOPHILE,
                float32Preferred = true,
                ditherEnabled = false,
            )
        )

        val configured = processor.configure(
            AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_FLOAT)
        )
        assertEquals(96_000, configured.sampleRate)
        assertEquals(2, configured.channelCount)
        assertEquals(C.ENCODING_PCM_24BIT, configured.encoding)

        processor.flush()

        // Feed 1000 stereo Float32 frames of a clean 1 kHz sine wave
        val inFrames = 1000
        val input = ByteBuffer.allocateDirect(inFrames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until inFrames) {
            val s = (0.5 * sin(2.0 * PI * 1000.0 * i / 44_100.0)).toFloat()
            input.putFloat(s)
            input.putFloat(s)
        }
        input.flip()

        processor.queueInput(input)
        val out = processor.output

        // 24-bit packed stereo = 6 bytes per frame; ~2176 frames expected (within lookahead window)
        val outFrames = out.remaining() / 6
        assertEquals(0, out.remaining() % 6)
        assertTrue("Expected ~2168 output frames, got $outFrames", outFrames in 2140..2190)

        // Decode 24-bit signed LE samples and verify L == R and bounded sine amplitude
        out.order(ByteOrder.LITTLE_ENDIAN)
        var maxSample = 0
        while (out.remaining() >= 6) {
            val l = readInt24(out)
            val r = readInt24(out)
            assertEquals(l, r)
            maxSample = maxOf(maxSample, abs(l))
        }
        // Expect near 0.5 * 8388607 ~= 4,194,303
        assertTrue("Peak 24-bit amplitude out of expected range: $maxSample", maxSample in 4_000_000..4_300_000)
    }

    private fun readInt24(buf: ByteBuffer): Int {
        val b0 = buf.get().toInt() and 0xFF
        val b1 = buf.get().toInt() and 0xFF
        val b2 = buf.get().toInt() // signed MSB
        return b0 or (b1 shl 8) or (b2 shl 16)
    }
}
