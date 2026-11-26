package com.dedanche.sp404companion.core.storage
import java.io.*
fun main() {
 val dir = java.nio.file.Files.createTempDirectory("pcm-audit").toFile()
 try {
  val f = File(dir,"pad.pcm")
  RandomAccessFile(f,"rw").use { it.setLength(8L*1024*1024+2) }
  check(PcmStorageIo.readShortArrayLE(f)==null)
  f.writeBytes(byteArrayOf(1,0,2,0)); check(PcmStorageIo.readShortArrayLE(f)!!.contentEquals(shortArrayOf(1,2)))
  f.writeBytes(byteArrayOf(1)); check(PcmStorageIo.readShortArrayLE(f)==null)
  check(PcmStorageIo.readBoundedBytes(ByteArrayInputStream(byteArrayOf(1)),0)==null)
  check(PcmStorageIo.readBoundedBytes(ByteArrayInputStream(byteArrayOf(1)),1)!!.size==1)
  check(runCatching { PcmStorageIo.readBoundedBytes(ByteArrayInputStream(byteArrayOf()),-1) }.isFailure)
  val zero = object: InputStream() { var n=0; override fun read(b:ByteArray,off:Int,len:Int)=0; override fun read()=if(n++==0) 42 else -1 }
  check(PcmStorageIo.readBoundedBytes(zero,1)!!.contentEquals(byteArrayOf(42)))
  println("PASS: 7 storage bounds checks")
 } finally { dir.deleteRecursively() }
}
