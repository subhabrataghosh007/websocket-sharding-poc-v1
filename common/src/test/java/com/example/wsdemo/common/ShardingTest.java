package com.example.wsdemo.common;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ShardingTest {

    @Test
    void serverIndexIsInRange() {
        for (String userId : new String[]{"alice", "bob", "carol", "dave", "eve", "frank"}) {
            int idx = Sharding.serverIndex(userId, 3);
            assertTrue(idx >= 0 && idx < 3, "out of range for " + userId + ": " + idx);
        }
    }

    @Test
    void serverIndexIsDeterministic() {
        assertEquals(Sharding.serverIndex("alice", 3), Sharding.serverIndex("alice", 3));
    }

    @Test
    void differentUsersCanMapToDifferentServers() {
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (String userId : new String[]{"alice", "bob", "carol", "dave", "eve", "frank"}) {
            seen.add(Sharding.serverIndex(userId, 3));
        }
        assertTrue(seen.size() >= 2, "expected distribution, got " + seen);
    }

    @Test
    void nullOrBlankUserIdThrows() {
        assertThrows(IllegalArgumentException.class, () -> Sharding.serverIndex(null, 3));
        assertThrows(IllegalArgumentException.class, () -> Sharding.serverIndex("", 3));
        assertThrows(IllegalArgumentException.class, () -> Sharding.serverIndex("   ", 3));
    }

    @Test
    void nonPositiveServerCountThrows() {
        assertThrows(IllegalArgumentException.class, () -> Sharding.serverIndex("alice", 0));
        assertThrows(IllegalArgumentException.class, () -> Sharding.serverIndex("alice", -1));
    }

    @Test
    void serverIdIsOneIndexedAndConsistentWithServerIndex() {
        for (String userId : new String[]{"alice", "bob", "carol"}) {
            int idx = Sharding.serverIndex(userId, 3);
            assertEquals("server" + (idx + 1), Sharding.serverId(userId, 3));
        }
    }
}
