package com.miofeather.neoplay.writer

import kotlinx.serialization.SerialName
import com.miofeather.neoplay.recorder.ReplayRecorder
import com.miofeather.neoplay.writer.flashback.FlashbackWriter
import com.miofeather.neoplay.writer.replay_mod.ReplayModWriter
import java.nio.file.Path

enum class ReplayWriterType(val serverViewable: Boolean) {
    @SerialName("replay_mod")
    ReplayMod(true),

    @SerialName("flashback")
    Flashback(false),

    @SerialName("both")
    Both(true);

    fun create(recordings: Path, fileNamePrefix: String = ""): (ReplayRecorder) -> ReplayWriter {
        return when (this) {
            ReplayMod -> ReplayModWriter.dated(recordings, fileNamePrefix)
            Flashback -> FlashbackWriter.dated(recordings, fileNamePrefix)
            Both -> CompositeReplayWriter.dated(recordings, fileNamePrefix)
        }
    }
}
