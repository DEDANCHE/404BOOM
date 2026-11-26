import com.dedanche.sp404companion.core.audio.OfflineFloatAdmission
import com.dedanche.sp404companion.core.usb.*
fun main() {
 val a=OfflineFloatAdmission
 for (f in WavBitFormat.exportFormats) {
  a.run {
   a.charge(256*1024*1024-43,1)
   check(runCatching { Sp404UsbProtocol.pcmToWav(shortArrayOf(1),f) }.isFailure)
  }
  a.run {
   a.charge(256*1024*1024-48,1)
   check(runCatching { Sp404UsbProtocol.floatPcmToWav(floatArrayOf(.1f),f) }.isFailure)
  }
  check(Sp404UsbProtocol.pcmToWav(shortArrayOf(1),f).size==(if(f==WavBitFormat.PCM_16BIT) 46 else 48))
 }
 println("A5: six budget/recovery checks passed")
}
