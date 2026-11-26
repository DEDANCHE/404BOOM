package com.dedanche.sp404companion.core.storage
import java.nio.file.Files
import java.io.File
fun main() {
 val dir=Files.createTempDirectory("vault16").toFile()
 try {
 for(i in 0 until 16) {
 val p=File(dir,"pad_$i.pcm"); val s=PcmStorageIo.stereoFile(p)
 val mono=floatArrayOf(1e-8f,-1e-8f,i/32f); val stereo=FloatArray(6){mono[it/2]}
 PcmStorageIo.writeShortArrayLE(p,ShortArray(3)); PcmStorageIo.writeFloatAudio(p,mono)
 PcmStorageIo.writeShortArrayLE(s,ShortArray(6)); PcmStorageIo.writeFloatAudio(s,stereo)
 check(PcmStorageIo.readShortArrayLE(p)!!.size==3)
 check(PcmStorageIo.readStereo(p,3)!!.size==6)
 check(PcmStorageIo.readFloatAudio(p)!!.contentEquals(mono))
 check(PcmStorageIo.readFloatAudio(s)!!.contentEquals(stereo))
 }
 println("64 checks passed (16 mono/stereo pad pairs)")
 } finally {dir.deleteRecursively()}
}
