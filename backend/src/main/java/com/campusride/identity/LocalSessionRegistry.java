package com.campusride.identity;

import java.time.Instant;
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
    private static final int MAX_ISSUES_PER_MINUTE = 10;
    private final Map<HttpSession, Entry> sessions = new WeakHashMap<>();
    private static final class Entry {
        final UUID user; final UUID binding; long issueWindow; int issues;
        Entry(UUID user) { this.user=user; this.binding=UUID.randomUUID(); }
    }
    public synchronized void register(UUID user, HttpSession session) { sessions.put(session, new Entry(user)); }
    public synchronized UUID bindingFor(UUID user, HttpSession session) {
        Entry entry=sessions.get(session);
        return entry!=null && entry.user.equals(user) && active(session,Instant.now()) ? entry.binding : null;
    }
    public synchronized boolean valid(UUID user, UUID binding, Instant now) {
        return sessions.entrySet().stream().anyMatch(e->e.getValue().user.equals(user) && e.getValue().binding.equals(binding) && active(e.getKey(),now));
    }
    private boolean active(HttpSession session, Instant now) {
        try {
            session.getCreationTime();
            int timeout=session.getMaxInactiveInterval();
            return timeout<=0 || now.toEpochMilli() < session.getLastAccessedTime() + timeout*1000L;
        } catch (IllegalStateException e) { return false; }
    }
    /** Local per-session issuance throttle; it does not retain credentials. */
    public synchronized boolean allowIssue(UUID user, UUID binding, Instant now) {
        for (var item:sessions.entrySet()) {
            Entry e=item.getValue();
            if(e.user.equals(user) && e.binding.equals(binding) && active(item.getKey(),now)) {
                if(now.toEpochMilli()-e.issueWindow>=60000) { e.issueWindow=now.toEpochMilli();e.issues=0; }
                if(e.issues>=MAX_ISSUES_PER_MINUTE) return false;
                e.issues++;return true;
            }
        }
        return false;
    }
    public void invalidateUser(UUID user) {
        ArrayList<HttpSession> found = new ArrayList<>();
        synchronized (this) {
            sessions.entrySet().removeIf(entry -> { if (entry.getValue().user.equals(user)) { found.add(entry.getKey()); return true; } return false; });
        }
        for (HttpSession session : found) {
            try { session.invalidate(); } catch (IllegalStateException ignored) { /* already invalidated */ }
        }
    }
}
