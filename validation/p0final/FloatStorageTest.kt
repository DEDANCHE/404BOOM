package com.dedanche.sp404companion.core.storage
import java.nio.file.Files
import java.io.File
fun main() {
 val dir = Files.createTempDirectory("float-vault").toFile()
 try {
 val pcm = File(dir,"pad_00.pcm")
 PcmStorageIo.writeShortArrayLE(pcm, shortArrayOf(0,0,32767))
 check(PcmStorageIo.readFloatAudio(pcm)==null)
 val samples = floatArrayOf(1e-8f,-1e-8f,0.99999f)
 PcmStorageIo.writeFloatAudio(pcm,samples)
 check(PcmStorageIo.readFloatAudio(pcm)!!.contentEquals(samples))
 check(runCatching { PcmStorageIo.writeFloatAudio(pcm,floatArrayOf(Float.NaN,0f,0f)) }.isFailure)
 PcmStorageIo.floatFile(pcm).writeBytes(byteArrayOf(0))
 check(runCatching { PcmStorageIo.readFloatAudio(pcm) }.isFailure)
 PcmStorageIo.writeFloatAudio(pcm,samples)
 PcmStorageIo.writeShortArrayLE(pcm,shortArrayOf(0,0,32767))
 check(PcmStorageIo.readFloatAudio(pcm)==null)
 check(dir.listFiles()!!.none { it.name.endsWith(".tmp") })
 PcmStorageIo.writeShortArrayLE(pcm,shortArrayOf(1,2,3))
 check(PcmStorageIo.readFloatAudio(pcm)==null)
 PcmStorageIo.writeFloatAudio(pcm,samples)
 val old = pcm.readBytes()
 val tmp = File(dir,"replacement.tmp").apply { writeBytes(byteArrayOf(0,0,0,0,0,0)) }
 check(runCatching { PcmStorageIo.publishPcm(tmp,pcm) { _, _ -> throw java.io.IOException("injected") } }.isFailure)
 check(pcm.readBytes().contentEquals(old))
 check(PcmStorageIo.readFloatAudio(pcm)!!.contentEquals(samples))
 check(dir.listFiles()!!.none { it.name.endsWith(".rollback") })
 tmp.delete()
 println("11 checks passed")
 } finally { dir.deleteRecursively() }
}
