package com.dedanche.sp404companion.core.audio

import org.junit.Assert.*
import org.junit.Test

class MatchedAuditionTest {
    @Test fun matchPreservesSourceAndStereoBalance() {
        val a = KitPad(0,"A",ShortArray(5000) { 2000 },stereoPcm=ShortArray(10000) { if(it%2==0) 3000 else 1000 })
        val b = KitPad(0,"B",ShortArray(5000) { 1000 },stereoPcm=ShortArray(10000) { if(it%2==0) 1500 else 500 })
        val (left,right) = MatchedAudition.prepare(a,b,true)
        assertArrayEquals(right.pcm,left.pcm)
        assertArrayEquals(right.stereoPcm,left.stereoPcm)
        assertEquals(3000,a.stereoPcm!![0].toInt())
        assertSame(a.pcm,MatchedAudition.prepare(a,b,false).first.pcm)
        assertSame(a.pcm,MatchedAudition.prepare(a,KitPad(0,"Mute",ShortArray(128)),true).first.pcm)
    }
}
