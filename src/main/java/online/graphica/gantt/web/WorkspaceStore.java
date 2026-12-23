package online.graphica.gantt.web;

import online.graphica.gantt.core.PlannerException;

/** Хранилище рабочих областей. Память — для локального демо, Postgres — для постоянного сайта. */
abstract class WorkspaceStore {
    abstract Workspace find(String key);
    abstract Workspace findOrCreate(String key);
    abstract void save(String key, Workspace workspace);
    abstract Workspace undo(String key);
    abstract Workspace redo(String key);
    abstract boolean persistent();

    protected static void checkKey(String key) {
        if (key == null || !key.matches("[A-Za-z0-9-]{32,128}")) {
            throw new PlannerException("Неверный ключ посетителя");
        }
    }
}
