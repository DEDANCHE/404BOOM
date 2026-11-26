package com.dedanche.sp404companion.core.audio
fun probe(){
 val c=Class.forName("com.dedanche.sp404companion.core.audio.ModalVoiceRenderer\$ModalResonator")
 val ctor=c.declaredConstructors.first{it.parameterCount==4}; ctor.isAccessible=true
 val mode=ctor.parameterTypes[3].enumConstants.first()
 val process=c.getDeclaredMethod("process",Double::class.javaPrimitiveType); process.isAccessible=true
 for(r in listOf(48000,96000)) for(f in listOf(220.0,1000.0,8000.0,16000.0)) for(q in listOf(10.0,50.0,200.0)){
 val o=ctor.newInstance(f,q,r,mode); val b=java.nio.ByteBuffer.allocate(r*4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
 repeat(r){b.putFloat((process.invoke(o,if(it==0) 1.0 else 0.0) as Double).toFloat())}
 java.io.File("validation/mdl-c16/p-$r-$f-$q.f32").writeBytes(b.array())
 }
}
