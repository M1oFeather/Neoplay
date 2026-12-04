package com.miofeather.neoplay.writer.rolling

import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.io.DataInputStream
import java.util.zip.ZipFile

class RollingPacketBufferTest {
    @TempDir lateinit var temp: Path
    private fun add(b: RollingPacketBuffer,t:Long,value:Int, transient:Boolean=false) = b.append(t,byteArrayOf(value.toByte()),transient)
    private fun checkpoint(b: RollingPacketBuffer,t:Long,value:Int) { b.beginCheckpoint(t);add(b,t,value);b.commitCheckpoint() }
    @Test fun `clip reconstructs state and omits old transient events`() {
        val b=RollingPacketBuffer(600_000,100_000,RollingPacketBuffer.Pool(100_000))
        checkpoint(b,0,1);add(b,10_000,2);add(b,20_000,3,true);add(b,80_000,4)
        val c=b.clip(100_000,60_000)
        assertEquals(40_000,c.start);assertEquals(60_000,c.duration)
        assertEquals(listOf(2,4),c.frames.map{it.bytes[0].toInt()})
        assertEquals(listOf(1),c.bootstrap.map{it.bytes[0].toInt()})
    }
    @Test fun `later checkpoints are not replayed inside a clip`() {
        val b=RollingPacketBuffer(100,100_000,RollingPacketBuffer.Pool(100_000))
        checkpoint(b,0,1);add(b,10,2);checkpoint(b,20,3);add(b,30,4);checkpoint(b,40,5);add(b,50,6)
        val c=b.clip(50,40)
        assertEquals(listOf(1),c.bootstrap.map{it.bytes[0].toInt()})
        assertEquals(listOf(2,4,6),c.frames.map{it.bytes[0].toInt()})
    }
    @Test fun `expiration preserves a valid preceding checkpoint`() {
        val b=RollingPacketBuffer(100,100_000,RollingPacketBuffer.Pool(100_000))
        checkpoint(b,0,1);checkpoint(b,80,2);checkpoint(b,160,3);add(b,200,4)
        val c=b.clip(200,100);assertEquals(100,c.start);assertEquals(2,c.bootstrap.first().bytes[0].toInt())
    }
    @Test fun `one shared budget evicts across recorders`() {
        val pool=RollingPacketBuffer.Pool(200);val a=RollingPacketBuffer(100,200,pool);val b=RollingPacketBuffer(100,200,pool)
        checkpoint(a,0,1);checkpoint(a,10,2);checkpoint(b,0,3);add(b,20,4)
        assertTrue(pool.bytes()<=200);assertEquals(10,a.clip(20,100).start)
        a.close();b.close();assertEquals(0,pool.bytes())
    }
    @Test fun `oversized checkpoint fails rather than pretending to retain history`() {
        val pool=RollingPacketBuffer.Pool(100);val b=RollingPacketBuffer(100,100,pool)
        b.beginCheckpoint(0);assertThrows(IllegalStateException::class.java){b.append(0,ByteArray(101))};b.close();assertEquals(0,pool.bytes())
    }
    @Test fun `packet bytes are immutable and timestamp order is stable`() {
        val b=RollingPacketBuffer(100,100_000,RollingPacketBuffer.Pool(100_000));val data=byteArrayOf(7)
        b.beginCheckpoint(0);b.append(0,data);b.commitCheckpoint();data[0]=9;add(b,50,1);add(b,20,2)
        val c=b.clip(60,60);assertEquals(7,c.bootstrap[0].bytes[0].toInt());assertEquals(listOf(50L,50L),c.frames.map{it.time})
    }
    @Test fun `export writes a self contained mcpr with rebased timestamps`() {
        val b=RollingPacketBuffer(100,100_000,RollingPacketBuffer.Pool(100_000));checkpoint(b,0,1);add(b,10,2);add(b,80,3)
        val path=temp.resolve("clip.mcpr");ReplayClipFile.write(path,b.clip(100,60),"{\"duration\":60}","{}")
        ZipFile(path.toFile()).use { z ->
            assertNotNull(z.getEntry("metaData.json"));assertNotNull(z.getEntry("server_replay_meta.json"))
            DataInputStream(z.getInputStream(z.getEntry("recording.tmcpr"))).use { d ->
                val values=mutableListOf<Pair<Int,Int>>()
                while(d.available()>0){val t=d.readInt();assertEquals(1,d.readInt());values.add(t to d.readUnsignedByte())}
                assertEquals(listOf(0 to 1,0 to 2,40 to 3),values)
            }
        }
    }
    @Test fun `disk space guard refuses export before creating a partial file`() {
        val b=RollingPacketBuffer(100,1000,RollingPacketBuffer.Pool(1000));checkpoint(b,0,1);add(b,10,2)
        val path=temp.resolve("unsafe.mcpr")
        assertThrows(IllegalStateException::class.java){ReplayClipFile.write(path,b.clip(10,10),"{}","{}",Long.MAX_VALUE)}
        assertFalse(java.nio.file.Files.exists(path));assertEquals(0,java.nio.file.Files.list(temp).use { it.count() })
    }
    @Test fun `in flight packet after close is ignored instead of resurrecting a recorder`() {
        val pool=RollingPacketBuffer.Pool(1000);val b=RollingPacketBuffer(100,1000,pool);checkpoint(b,0,1);b.close();add(b,10,2)
        assertEquals(0,b.bytes());assertEquals(0,pool.bytes());assertThrows(IllegalStateException::class.java){b.clip(10,10)}
    }
    @Test fun `clip remains valid after original buffer is evicted or closed`() {
        val pool=RollingPacketBuffer.Pool(1000);val b=RollingPacketBuffer(100,1000,pool);checkpoint(b,0,1);add(b,10,2)
        val clip=b.clip(10,10);b.close();assertEquals(2,clip.frames.first().bytes[0].toInt());assertEquals(0,pool.bytes())
    }
}
