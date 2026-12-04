package com.miofeather.neoplay.writer.rolling

import java.io.DataOutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** MCPR packet stream: timestamp + length + encoded protocol packet. Atomic final publication. */
object ReplayClipFile {
    fun write(path: Path, clip: RollingPacketBuffer.Clip, metadata: String, serverMetadata: String, minFreeBytes: Long = 0) {
        Files.createDirectories(path.parent)
        require(minFreeBytes >= 0)
        check(Files.getFileStore(path.parent).usableSpace - clip.bytes >= minFreeBytes) { "Not enough free disk space to save replay safely" }
        val temp = Files.createTempFile(path.parent, ".rolling-", ".tmp")
        try {
            ZipOutputStream(Files.newOutputStream(temp)).use { zip ->
                zip.setLevel(1) // Saving highlights should not monopolize a small server's CPU.
                fun entry(name: String, text: String) {
                    zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray(Charsets.UTF_8)); zip.closeEntry()
                }
                entry("metaData.json", metadata)
                entry("server_replay_meta.json", serverMetadata)
                zip.putNextEntry(ZipEntry("recording.tmcpr"))
                val data = DataOutputStream(zip)
                fun packet(time: Long, frame: RollingPacketBuffer.Frame) {
                    data.writeInt(time.coerceIn(0, Int.MAX_VALUE.toLong()).toInt())
                    data.writeInt(frame.bytes.size); data.write(frame.bytes)
                }
                clip.bootstrap.forEach { packet(0, it) }
                clip.frames.forEach { packet(maxOf(0, it.time - clip.start), it) }
                data.flush(); zip.closeEntry()
            }
            Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE)
        } finally { Files.deleteIfExists(temp) }
    }
}
