package com.dedanche.sp404companion.core.storage
import java.io.File
fun main() {
 val dir=java.nio.file.Files.createTempDirectory("pcm-write").toFile()
 try {
 val f=File(dir,"pad.pcm")
 PcmStorageIo.writeShortArrayLE(f,shortArrayOf(1,2))
 check(runCatching { PcmStorageIo.writeShortArrayLE(f,ShortArray(4*1024*1024+1)) }.isFailure)
 check(PcmStorageIo.readShortArrayLE(f)!!.contentEquals(shortArrayOf(1,2)))
 PcmStorageIo.writeFloatAudio(f,floatArrayOf(.1f,.2f))
 check(PcmStorageIo.readFloatAudio(f)!!.contentEquals(floatArrayOf(.1f,.2f)))
 PcmStorageIo.floatFile(f).appendBytes(byteArrayOf(0))
 check(runCatching { PcmStorageIo.readFloatAudio(f) }.isFailure)
 PcmStorageIo.writeShortArrayLE(PcmStorageIo.stereoFile(f),shortArrayOf(1,2,3,4))
 check(PcmStorageIo.readStereo(f,2)!!.size==4)
 check(runCatching { PcmStorageIo.readStereo(f,1) }.isFailure)
 println("PASS: 6 storage write/read checks")
 } finally {dir.deleteRecursively()}
}
