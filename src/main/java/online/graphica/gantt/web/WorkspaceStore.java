package online.graphica.gantt.web;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import online.graphica.gantt.core.PlannerException;
import org.springframework.stereotype.Component;

/**
 * Хранилище проектов по секретным ключам посетителей.
 * Пока всё лежит в памяти и пропадает при перезапуске. Следующий шаг — база данных.
 */
@Component
class WorkspaceStore {
    private static final int MAX_OWNERS = 1000;
    private final Map<String, Workspace> workspaces = new ConcurrentHashMap<>();

    /** Для чтения: незнакомому ключу отдаём пустое место и ничего не запоминаем. */
    Workspace find(String key) {
        checkKey(key);
        Workspace found = workspaces.get(key);
        return found != null ? found : new Workspace();
    }

    /** Для создания первого проекта. */
    Workspace findOrCreate(String key) {
        checkKey(key);
        if (workspaces.size() >= MAX_OWNERS && !workspaces.containsKey(key)) {
            throw new PlannerException("Сервер переполнен, попробуйте позже");
        }
        return workspaces.computeIfAbsent(key, k -> new Workspace());
    }

    private void checkKey(String key) {
        if (!key.matches("[A-Za-z0-9-]{32,128}")) {
            throw new PlannerException("Неверный ключ посетителя");
        }
    }
}
