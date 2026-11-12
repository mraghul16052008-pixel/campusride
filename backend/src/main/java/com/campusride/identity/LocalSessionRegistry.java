package com.campusride.identity;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import jakarta.servlet.http.HttpSession;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Single-process sessions only; the production session strategy remains undecided. */
@Component
@Profile("local")
public class LocalSessionRegistry {
    private final Map<HttpSession, UUID> sessions = new WeakHashMap<>();
    public synchronized void register(UUID user, HttpSession session) { sessions.put(session, user); }
    public void invalidateUser(UUID user) {
        ArrayList<HttpSession> found = new ArrayList<>();
        synchronized (this) {
            sessions.entrySet().removeIf(entry -> { if (entry.getValue().equals(user)) { found.add(entry.getKey()); return true; } return false; });
        }
        for (HttpSession session : found) {
            try { session.invalidate(); } catch (IllegalStateException ignored) { /* already invalidated */ }
        }
    }
}
