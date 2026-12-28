package online.graphica.gantt.web;

import java.util.LinkedHashMap;
import java.util.Map;
import online.graphica.gantt.core.Project;

/** Всё, что принадлежит одному посетителю. */
class Workspace {
    private final Map<Integer, Project> projects = new LinkedHashMap<>();
    private int nextId = 1;
    private long revision;
    private boolean canUndo;
    private boolean canRedo;

    Map<Integer, Project> projects() { return projects; }
    int nextId() { return nextId; }
    void nextId(int nextId) { this.nextId = Math.max(1, nextId); }
    long revision() { return revision; }
    void revision(long revision) { this.revision = revision; }
    boolean canUndo() { return canUndo; }
    boolean canRedo() { return canRedo; }
    void historyFlags(boolean canUndo, boolean canRedo) {
        this.canUndo = canUndo;
        this.canRedo = canRedo;
    }
}
