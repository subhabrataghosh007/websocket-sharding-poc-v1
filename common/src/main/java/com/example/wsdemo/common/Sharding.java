package com.example.wsdemo.common;

public final class Sharding {

    private Sharding() {}

    public static int serverIndex(String userId, int serverCount) {
        if (userId == null || userId.isBlank()) {
            throw new IllegalArgumentException("userId must be non-blank");
        }
        if (serverCount <= 0) {
            throw new IllegalArgumentException("serverCount must be positive");
        }
        return Math.floorMod(userId.hashCode(), serverCount);
    }

    public static String serverId(String userId, int serverCount) {
        return "server" + (serverIndex(userId, serverCount) + 1);
    }
}
