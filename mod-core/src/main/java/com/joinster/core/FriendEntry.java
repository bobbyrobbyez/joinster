package com.joinster.core;

public class FriendEntry {
    public String userId;
    public String username;
    public String relationStatus; // PENDING_INCOMING, ACCEPTED, BLOCKED
    public String presenceStatus; // ONLINE, IN_WORLD, OFFLINE
    public boolean allowJoiningInWorld;
    public String worldName;
    public boolean notifyOnline;
}
