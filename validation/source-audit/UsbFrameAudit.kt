import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol as P
fun main() {
 val keep = P.STATUS_KEEPALIVE.copyOf(); P.STATUS_KEEPALIVE.fill(0); check(P.STATUS_KEEPALIVE.contentEquals(keep))
 val init = P.INIT_PACKET.copyOf(); P.INIT_PACKET.fill(0); check(P.INIT_PACKET.contentEquals(init))
 for (n in listOf(0,P.CHUNK_SIZE+1)) check(runCatching { P.fileWrite(1,ByteArray(n),true) }.isFailure)
 for (n in listOf(1,P.CHUNK_SIZE)) for (last in listOf(false,true)) {
  val frame=P.fileWrite(1,ByteArray(n){42},last)
  check(frame.size==32+n); check(P.decodeSeptetFullOrNull(frame,26)!!.value==n); check(P.decodeSeptetFullOrNull(frame,26)!!.isLast==last)
 }
 println("8 USB frame cases passed")
}
