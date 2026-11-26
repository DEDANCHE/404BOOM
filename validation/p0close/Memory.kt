package com.dedanche.sp404companion.core.storage
import java.io.File
import java.nio.file.Files
fun main() {
 val dir=Files.createTempDirectory("vault-memory").toFile()
 try { repeat(16) { i -> val pcm=File(dir,"pad$i.pcm"); val n=768000; val f=FloatArray(n){if(it%2==0) 1e-8f else -1e-8f}; PcmStorageIo.writeShortArrayLE(pcm,ShortArray(n)); PcmStorageIo.writeFloatAudio(pcm,f); check(PcmStorageIo.readFloatAudio(pcm)!!.contentEquals(f)) }; println("16 stereo storage roundtrips passed under 64 MiB JVM heap") } finally {dir.deleteRecursively()}
}
