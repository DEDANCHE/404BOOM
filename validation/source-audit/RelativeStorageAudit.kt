package com.dedanche.sp404companion.core.storage
import java.io.File
fun main() {
 val f=File("audit-relative-${System.nanoTime()}.pcm")
 try {
  PcmStorageIo.writeShortArrayLE(f,shortArrayOf(1,2))
  check(PcmStorageIo.readShortArrayLE(f)!!.contentEquals(shortArrayOf(1,2)))
  PcmStorageIo.writeFloatAudio(f,floatArrayOf(.1f,.2f))
  check(PcmStorageIo.readFloatAudio(f)!!.size==2)
  PcmStorageIo.writeShortArrayLE(f,shortArrayOf(3,4))
  check(PcmStorageIo.readFloatAudio(f)==null)
  check(PcmStorageIo.readShortArrayLE(f)!!.contentEquals(shortArrayOf(3,4)))
  println("PASS: 4 relative-path storage checks")
 } finally { f.delete(); PcmStorageIo.floatFile(f).delete() }
}
