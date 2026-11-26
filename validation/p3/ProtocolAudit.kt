import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol as P
import kotlin.random.Random
fun main() {
 var n=0
 fun verify(ok:Boolean){check(ok);n++}
 val rng=Random(91)
 for(v in listOf(Int.MIN_VALUE,-1,0,1,127,128,Int.MAX_VALUE)+List(10000){rng.nextInt()}) {
  verify(P.decodeSeptetOrNull(P.encodeSeptet(v),0)==v)
  for(f in 0..7){val d=P.decodeSeptetFullOrNull(P.encodeSeptet(v,f shl 4),0)!!;verify(d.value==v);if(f!=0||v>=0)verify(d.flags==f)}
 }
 for(c in 1..2) for(frames in listOf(1,16,127,1024,48000)) {
  val pcm=ShortArray(frames*c){rng.nextInt(-32768,32768).toShort()}
  val b=P.buildRfwvHeader(pcm.size*2,c)+P.pcmToBigEndianBytes(pcm)
  val d=P.parseRfwvSmp(b)!!;verify(d.pcm.contentEquals(pcm));verify(d.channels==c)
  verify(P.parseRfwvSmp(b.copyOf(b.size-1))==null)
  val corrupt=b.clone();corrupt[32]=(corrupt[32].toInt() xor 1).toByte();verify(P.parseRfwvSmp(corrupt)==null)
  verify(runCatching{P.parseRfwvSmp(b,0)}.isFailure)
 }
 for(i in 0..1000){val b=ByteArray(i%80){rng.nextInt().toByte()};P.parseFileApiReplyOrNull(b);P.parseRfwvSmp(b);n++}
 println("$n protocol checks passed")
}
