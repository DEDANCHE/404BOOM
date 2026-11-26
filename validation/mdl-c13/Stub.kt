package com.dedanche.sp404companion.core.audio
class KitPad(val pcm: ShortArray=shortArrayOf(), val padIndex:Int=0, val voice:DrumVoice?=null,val sfx2Patch:Any?=null,val malletPatch:Any?=null,val sub808Patch:Any?=null)
fun KitPad.isWorldPercussion()=false
fun reservePercussionHeadroom(x:ShortArray)=x
fun reservePercussionHeadroomFloat(x:FloatArray)=x
