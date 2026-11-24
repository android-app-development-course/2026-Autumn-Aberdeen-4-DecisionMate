package com.decisionmate.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomTableTest {
    @Test fun repeatsVetoAndNewRoundsKeepEverySeatAccountedFor() {
        val table = RoomTable("owner", "房主", listOf("面", "饭"), 2)
        fun send(who: String, action: String, extra: JSONObject = JSONObject()): RoomView =
            RoomView.read(table.handle(extra.put("member", who).put("action", action)))
        fun vote(who: String, noodles: Vote, rice: Vote) = send(who, "vote", JSONObject().put("round", 1)
            .put("votes", JSONObject(mapOf("面" to noodles.name, "饭" to rice.name))))
        send("friend", "join")
        assertEquals(2, send("friend", "join").members.size)
        assertFalse(vote("owner", Vote.PREFER, Vote.ACCEPT).finished)
        val partial = send("friend", "status")
        assertTrue(partial.myVotes.isEmpty())
        assertTrue(partial.tallies.isEmpty())
        val outcome = vote("friend", Vote.VETO, Vote.PREFER)
        assertEquals(1, outcome.winners.size)
        assertEquals(RoomTally("面", 1, 0, 1), outcome.tallies.first())
        assertEquals(3, outcome.tallies.last().score)
        assertTrue(outcome.winners.single().startsWith("饭 · 3 分"))
        assertTrue(vote("friend", Vote.VETO, Vote.VETO).winners.isEmpty())
        val next = send("owner", "add", JSONObject().put("option", "粥"))
        assertEquals(2, next.round)
        assertFalse(next.finished)
        assertTrue(next.members.none { it.submitted })
        try {
            vote("friend", Vote.PREFER, Vote.PREFER)
            fail("旧轮次的选票应被拒绝")
        } catch (_: RoomProblem) { }
    }
}
