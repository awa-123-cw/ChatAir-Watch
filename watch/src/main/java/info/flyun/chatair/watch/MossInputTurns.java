package info.flyun.chatair.watch;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;

/**
 * Stable identities for input transcription turns. Protocol turn ids are used when
 * available; otherwise a monotonic local key keeps consecutive utterances apart.
 * Delayed events for a retired turn may still revise that old row, but never replace
 * the current turn or its state.
 */
final class MossInputTurns {
    static final class Update {
        final String key, text;
        final boolean revision, current;
        Update(String key, String text, boolean revision, boolean current) {
            this.key = key;
            this.text = text;
            this.revision = revision;
            this.current = current;
        }
    }

    private int sequence;
    private String key = "", turn = "";
    private boolean started, active, completed, published;
    private final LinkedHashMap<String, String> known = new LinkedHashMap<>();
    private final LinkedHashSet<String> retired = new LinkedHashSet<>();

    /** Begin a new input utterance. The returned key is safe to show immediately. */
    synchronized String start() {
        retireCurrent();
        sequence++;
        key = "local-" + sequence;
        turn = "";
        started = true;
        active = true;
        completed = false;
        published = false;
        return key;
    }

    synchronized void stopped() {
        active = false;
    }

    synchronized Update transcript(String action, String turnId, String text) {
        boolean revision = action != null && action.endsWith("revised");
        String id = turnId == null ? "" : turnId.trim();
        if (id.isEmpty()) {
            if (key.isEmpty()) {
                sequence++;
                key = "local-" + sequence;
                started = true;
            }
            if (text != null && !text.isEmpty()) published = true;
            return new Update(key, text, revision, true);
        }
        if (id.equals(turn)) {
            if (text != null && !text.isEmpty()) published = true;
            return new Update(key, text, revision, true);
        }
        String old = known.get(id);
        if (old != null || retired.contains(id)) {
            // Keep late corrections attached to their own row, never to the new turn.
            return old == null ? null : new Update(old, text, revision, false);
        }
        if (!started && key.isEmpty()) {
            key = id;
            turn = id;
            started = true;
            active = false;
            completed = false;
            known.put(id, key);
            if (text != null && !text.isEmpty()) published = true;
            return new Update(key, text, revision, true);
        }
        if (turn.isEmpty() && !completed) {
            // Bind the protocol id to the current utterance. Keep an already shown
            // local key so the caption updates in place without creating a second row.
            if (key.isEmpty() || !published) key = id;
            turn = id;
            known.put(id, key);
            if (text != null && !text.isEmpty()) published = true;
            return new Update(key, text, revision, true);
        }
        if (completed) {
            // The server started another turn without sending speech.started.
            retireCurrent();
            key = id;
            turn = id;
            started = true;
            active = false;
            completed = false;
            published = text != null && !text.isEmpty();
            known.put(id, key);
            return new Update(key, text, revision, true);
        }
        // An unseen, different turn while the current one is still open is stale.
        return null;
    }

    /** Returns whether a completion belongs to the current input turn. */
    synchronized boolean completed(String turnId) {
        String id = turnId == null ? "" : turnId.trim();
        if (id.isEmpty()) {
            if (!started || completed) return false;
            completed = true;
            return true;
        }
        if (id.equals(turn)) {
            if (!started) return false;
            completed = true;
            return true;
        }
        if (turn.isEmpty() && started && !retired.contains(id)) {
            if (key.isEmpty() || !published) key = id;
            turn = id;
            known.put(id, key);
            completed = true;
            return true;
        }
        // Remember the late completion so its delayed transcript cannot steal the floor.
        retired.add(id);
        if (retired.size() > 64) retired.remove(retired.iterator().next());
        return false;
    }

    private void retireCurrent() {
        if (!turn.isEmpty()) {
            retired.add(turn);
            if (key != null && !key.isEmpty() && !known.containsKey(turn)) known.put(turn, key);
            if (retired.size() > 64) retired.remove(retired.iterator().next());
        }
        active = false;
    }
}
