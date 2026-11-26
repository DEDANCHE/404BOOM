package com.dedanche.sp404companion.core.storage
import java.io.File
import java.nio.file.Files
fun main(args:Array<String>) {
 val dir=File(args[1]); dir.mkdirs(); val pcm=File(dir,"pad.pcm")
 when(args[0]) {
 "init" -> { PcmStorageIo.writeShortArrayLE(pcm,ShortArray(2)); PcmStorageIo.writeFloatAudio(pcm,floatArrayOf(1e-8f,-1e-8f)) }
 "crash" -> { val tmp=Files.createTempFile(dir.toPath(),".pad.pcm.",".tmp").toFile(); tmp.writeBytes(byteArrayOf(1,0,2,0)); PcmStorageIo.publishPcm(tmp,pcm) { a,b -> if(args[2]=="after") Files.move(a.toPath(),b.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING); Runtime.getRuntime().halt(77) } }
 "verify" -> { val committed=args[2]=="after"; check(PcmStorageIo.readShortArrayLE(pcm)!!.contentEquals(if(committed) shortArrayOf(1,2) else ShortArray(2))); val f=PcmStorageIo.readFloatAudio(pcm); check(if(committed) f==null else f!!.contentEquals(floatArrayOf(1e-8f,-1e-8f))); check(dir.listFiles()!!.none{it.name.endsWith(".rollback")||it.name.endsWith(".tmp")}); println("PASS ${args[2]}") }
 }
}
