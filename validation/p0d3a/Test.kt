package com.dedanche.sp404companion.core.audio
import java.nio.ByteBuffer
import java.nio.ByteOrder
fun wav(fmt:Int,bits:Int,data:ByteArray):ByteArray = ByteBuffer.allocate(44+data.size).order(ByteOrder.LITTLE_ENDIAN).apply { put("RIFF".toByteArray()); putInt(36+data.size); put("WAVEfmt ".toByteArray()); putInt(16); putShort(fmt.toShort()); putShort(1); putInt(48000); putInt(48000*bits/8); putShort((bits/8).toShort()); putShort(bits.toShort()); put("data".toByteArray()); putInt(data.size); put(data) }.array()
fun main(){
 val a=WavFileDecoder.decodeOrNull(wav(1,24,byteArrayOf(1,0,0,-1,-1,-1)))!!
 check(a.pcmFloat!!.contentEquals(floatArrayOf(1/8388608f,-1/8388608f)))
 val b=WavFileDecoder.decodeOrNull(wav(3,32,ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putFloat(0.000001f).putFloat(Float.NaN).array()))!!
 check(b.pcmFloat!!.contentEquals(floatArrayOf(0.000001f,0f)))
 check(WavFileDecoder.decodeOrNull(wav(1,16,byteArrayOf(1,0)))!!.pcmFloat==null)
 println("3 checks passed")
}
