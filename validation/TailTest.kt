import com.dedanche.sp404companion.core.audio.RenderTailPolicy
fun main() {
 for (rate in listOf(48000,96000)) {
  val n=rate; val end=rate/4
  check(RenderTailPolicy.length(n,rate){if(it<end) 0.5 else 0.0} == end+rate/100)
  check(RenderTailPolicy.length(n,rate){0.5}==n)
  check(RenderTailPolicy.length(n,rate){0.0}==rate/16)
 }
 println("PASS: rate-invariant tail, silence, sustained signal")
}
