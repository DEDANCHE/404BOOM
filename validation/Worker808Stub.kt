package com.dedanche.sp404companion.core.audio
internal data class KitPad(val padIndex:Int,val sub808Patch:Int?,val pcm:ShortArray)
internal object Sub808Synth { fun render(patch:Int,checkCancelled:()->Unit):ShortArray { checkCancelled(); return shortArrayOf(patch.toShort()) } }
