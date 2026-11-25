import com.dedanche.sp404companion.core.audio.OfflineRenderRate
import com.dedanche.sp404companion.core.usb.ExportRateConverter
import kotlin.math.*
fun main() {
 check(OfflineRenderRate.current == 48000)
 OfflineRenderRate.at(96000) { check(OfflineRenderRate.current == 96000); OfflineRenderRate.at(48000) { check(OfflineRenderRate.current == 48000) }; check(OfflineRenderRate.current == 96000) }
 try { OfflineRenderRate.at(96000) { error("test") } } catch (_: IllegalStateException) {}
 check(OfflineRenderRate.current == 48000)
 val x=FloatArray(9600*2) { if(it%2==0) sin(2*PI*1000*(it/2)/96000).toFloat() else 0f }
 val y=ExportRateConverter.halfRate(x,2); check(y.size==9600); check(y.indices.filter{it%2==1}.all{y[it]==0f}); check(abs(y[24]-1f)<0.01)
 val z=ExportRateConverter.halfRate(FloatArray(9600){sin(2*PI*30000*it/96000).toFloat()},1); check(z.drop(40).dropLast(40).maxOf{abs(it)}<0.01)
 println("PASS: scoped clock, restoration, stereo, duration, 30 kHz rejection")
}
