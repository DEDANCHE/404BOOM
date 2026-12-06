package com.dedanche.sp404companion

import com.dedanche.sp404companion.core.seq.SeqChainRepeat
import com.dedanche.sp404companion.core.seq.SeqPatternChain
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SeqPatternChainTest {
    @Test
    fun chainRepeatPolicyMatchesTransportSemantics() {
        assertTrue(SeqPatternChain.chainRepeats(SeqChainRepeat.ALL))
        assertTrue(SeqPatternChain.chainRepeats(SeqChainRepeat.CURRENT))
        assertFalse(SeqPatternChain.chainRepeats(SeqChainRepeat.OFF))

        assertTrue(SeqPatternChain.chainOneShot(SeqChainRepeat.OFF))
        assertFalse(SeqPatternChain.chainOneShot(SeqChainRepeat.ALL))
        assertFalse(SeqPatternChain.chainOneShot(SeqChainRepeat.CURRENT))
    }
}
