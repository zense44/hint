package com.jinwoo.jarvispro.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RouterDecisionParserTest {

    @Test
    fun yesVariants() {
        assertEquals(RouterDecision.YES, RouterDecisionParser.parse("YES"))
        assertEquals(RouterDecision.YES, RouterDecisionParser.parse(" yes "))
        assertEquals(RouterDecision.YES, RouterDecisionParser.parse("YES."))
        assertEquals(RouterDecision.YES, RouterDecisionParser.parse("YES, it is a question."))
        assertEquals(RouterDecision.YES, RouterDecisionParser.parse("\"YES\""))
        assertEquals(RouterDecision.YES, RouterDecisionParser.parse("예"))
        assertEquals(RouterDecision.YES, RouterDecisionParser.parse("네"))
    }

    @Test
    fun noVariants() {
        assertEquals(RouterDecision.NO, RouterDecisionParser.parse("NO"))
        assertEquals(RouterDecision.NO, RouterDecisionParser.parse("no."))
        assertEquals(RouterDecision.NO, RouterDecisionParser.parse("NO - casual chatter"))
        assertEquals(RouterDecision.NO, RouterDecisionParser.parse("아니오"))
        assertEquals(RouterDecision.NO, RouterDecisionParser.parse("아니요"))
        assertEquals(RouterDecision.NO, RouterDecisionParser.parse("N"))
    }

    @Test
    fun everythingElseIsUnknown() {
        assertEquals(RouterDecision.UNKNOWN, RouterDecisionParser.parse(""))
        assertEquals(RouterDecision.UNKNOWN, RouterDecisionParser.parse("   "))
        assertEquals(RouterDecision.UNKNOWN, RouterDecisionParser.parse(null))
        assertEquals(RouterDecision.UNKNOWN, RouterDecisionParser.parse("maybe"))
        assertEquals(RouterDecision.UNKNOWN, RouterDecisionParser.parse("YESNO"))
        assertEquals(RouterDecision.UNKNOWN, RouterDecisionParser.parse("..."))
    }
}
