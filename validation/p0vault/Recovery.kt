package com.dedanche.sp404companion.core.storage
import java.io.File
import java.nio.file.Files
fun main() {
 val dir=Files.createTempDirectory("recovery").toFile()
 try {
 for (committed in listOf(false,true)) {
 val pcm=File(dir,"pad.pcm")
 val samples=floatArrayOf(1e-8f,-1e-8f)
 PcmStorageIo.writeShortArrayLE(pcm,ShortArray(2)); PcmStorageIo.writeFloatAudio(pcm,samples)
 val tmp=Files.createTempFile(dir.toPath(),".pad.pcm.",".tmp").toFile(); tmp.writeBytes(byteArrayOf(1,0,2,0))
 val side=PcmStorageIo.floatFile(pcm)
 val backup=File(dir,".${side.name}.${tmp.name}.rollback")
 check(side.renameTo(backup))
 if(committed) Files.move(tmp.toPath(),pcm.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING)
 val actual=PcmStorageIo.readFloatAudio(pcm)
 check(if(committed) actual==null else actual!!.contentEquals(samples))
 check(!backup.exists()); check(!tmp.exists())
 }
 println("8 recovery checks passed")
 } finally {dir.deleteRecursively()}
}
