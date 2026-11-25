import com.dedanche.sp404companion.core.usb.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*
fun main() {
 for(ch in 1..2) for(n in listOf(0,1,3,480,481,9600)) {
  val x=FloatArray(n*ch){ if(it%ch==0) .25f else -.5f }
  val up=ExportRateConverter.doubleRate(x,ch)
  val down=ExportRateConverter.halfRate(up,ch)
  check(down.size==x.size && down.indices.all{abs(down[it]-x[it])<1e-6})
  for(f in WavBitFormat.exportFormats){
   val a=if(f==WavBitFormat.PCM_24BIT) up else down
   val w=Sp404UsbProtocol.floatPcmToWav(a,f,f.exportSampleRate,ch)
   val b=ByteBuffer.wrap(w).order(ByteOrder.LITTLE_ENDIAN)
   val size=a.size*f.bitsPerSample/8
   check(b.getInt(4)==w.size-8 && b.getInt(40)==size && w.size==44+size+size%2)
   check(b.getInt(24)==f.exportSampleRate && b.getShort(22).toInt()==ch && b.getShort(34).toInt()==f.bitsPerSample)
  }
 }
 for(ch in listOf(0,3)) check(runCatching{Sp404UsbProtocol.floatPcmToWav(FloatArray(6),WavBitFormat.PCM_24BIT,96000,ch)}.isFailure)
 for(rate in listOf(0,-1,Int.MAX_VALUE)) check(runCatching{Sp404UsbProtocol.pcmToWav(ShortArray(2),sampleRate=rate)}.isFailure)
 fun rms(freq:Double):Double {val x=FloatArray(9600){sin(2*PI*freq*it/96000).toFloat()};val y=ExportRateConverter.halfRate(x,1);return sqrt(y.drop(100).dropLast(100).map{it.toDouble()*it}.average())}
 check(rms(1000.0)>.69 && rms(30000.0)<.001)
 println("24 WAV cases, 5 invalid inputs, DC stereo and anti-alias checks passed")
}
