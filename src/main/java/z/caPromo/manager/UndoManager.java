package z.caPromo.manager;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Keeps an in-memory history of reversible admin actions (create/edit/remove/link/unlink/
 * reset/command add-remove) so the last one can be undone with /capr undo.
 * History is not persisted across server restarts.
 */
public final class UndoManager {

    public record UndoAction(String description, Runnable action) {
    }

    private static final int MAX_HISTORY = 20;
    private final Deque<UndoAction> history = new ArrayDeque<>();

    public void push(String description, Runnable action) {
        history.push(new UndoAction(description, action));
        while (history.size() > MAX_HISTORY) {
            history.removeLast();
        }
    }

    public UndoAction popLast() {
        return history.poll();
    }

    public boolean hasHistory() {
        return !history.isEmpty();
    }

    public void clear() {
        history.clear();
    }
}
