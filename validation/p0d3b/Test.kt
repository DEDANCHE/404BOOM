package com.dedanche.sp404companion.core.audio
import java.nio.ByteBuffer
import java.nio.ByteOrder
fun wav(fmt:Int,bits:Int,data:ByteArray, rate:Int=48000):ByteArray = ByteBuffer.allocate(44+data.size).order(ByteOrder.LITTLE_ENDIAN).apply { put("RIFF".toByteArray()); putInt(36+data.size); put("WAVEfmt ".toByteArray()); putInt(16); putShort(fmt.toShort()); putShort(1); putInt(rate); putInt(rate*bits/8); putShort((bits/8).toShort()); putShort(bits.toShort()); put("data".toByteArray()); putInt(data.size); put(data) }.array()
fun main(){
 val a=WavFileDecoder.decodeOrNull(wav(1,24,byteArrayOf(1,0,0,-1,-1,-1)))!!
 check(a.pcmFloat!!.contentEquals(floatArrayOf(1/8388608f,-1/8388608f)))
 val b=WavFileDecoder.decodeOrNull(wav(3,32,ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putFloat(0.000001f).putFloat(Float.NaN).array()))!!
 check(b.pcmFloat!!.contentEquals(floatArrayOf(0.000001f,0f)))
 check(WavFileDecoder.decodeOrNull(wav(1,16,byteArrayOf(1,0)))!!.pcmFloat==null)
 val tiny=WavFileDecoder.decodeOrNull(wav(1,24,ByteArray(300){if(it%3==0) 1 else 0},96000))!!
 check(tiny.pcmFloat!!.size==50 && tiny.pcmFloat!!.all { kotlin.math.abs(it-1/8388608f)<1e-10 })
 fun tone(hz:Int)=FloatArray(9600){ kotlin.math.sin(2*Math.PI*hz*it/96000).toFloat() }
 fun rms(a:FloatArray)=kotlin.math.sqrt(a.drop(100).dropLast(100).map{it.toDouble()*it}.average())
 check(rms(WavFileDecoder.resampleFloat(tone(1000),1,96000,48000))>0.69)
 check(rms(WavFileDecoder.resampleFloat(tone(30000),1,96000,48000))<0.001)
 val stereo= WavFileDecoder.resampleFloat(FloatArray(200){if(it%2==0) 0.25f else -0.5f},2,44100,48000)
 check(stereo.size==216 && stereo.indices.all { kotlin.math.abs(stereo[it]-(if(it%2==0) 0.25f else -0.5f))<1e-6 })
 check(WavFileDecoder.resampleFloat(FloatArray(100){0.1f},1,3000,48000,maxOutputFrames=120).size==120)
 check(WavFileDecoder.resampleFloat(FloatArray(200){0.1f},2,3000,48000,maxOutputFrames=120).size==240)
 check(WavFileDecoder.resampleFloat(FloatArray(200),2,48000,48000,maxOutputFrames=30).size==60)
 check(runCatching { WavFileDecoder.resampleFloat(floatArrayOf(0f),0,48000,48000) }.isFailure)
 println("11 checks passed")
}
