package online.graphica.gantt.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import online.graphica.gantt.core.PlannerException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Простое хранилище для локального запуска и тестов. Данные живут до перезапуска. */
@Component
@ConditionalOnProperty(name = "app.storage", havingValue = "memory", matchIfMissing = true)
class MemoryWorkspaceStore extends WorkspaceStore {
    private final Map<String, Workspace> workspaces = new ConcurrentHashMap<>();
    private final Map<String, List<String>> history = new ConcurrentHashMap<>();
    private final WorkspaceCodec codec;

    MemoryWorkspaceStore(WorkspaceCodec codec) {
        this.codec = codec;
    }

    @Override Workspace find(String key) {
        checkKey(key);
        Workspace workspace = workspaces.get(key);
        if (workspace == null) {
            return new Workspace();
        }
        List<String> snapshots = history.getOrDefault(key, List.of());
        workspace.historyFlags(workspace.revision() > 0, workspace.revision() + 1 < snapshots.size());
        return workspace;
    }

    @Override Workspace findOrCreate(String key) {
        checkKey(key);
        Workspace workspace = workspaces.computeIfAbsent(key, ignored -> new Workspace());
        history.computeIfAbsent(key, ignored -> new ArrayList<>(List.of(codec.emptyJson())));
        workspace.historyFlags(workspace.revision() > 0, workspace.revision() + 1 < history.get(key).size());
        return workspace;
    }

    @Override void save(String key, Workspace workspace) {
        checkKey(key);
        List<String> snapshots = history.computeIfAbsent(key, ignored -> new ArrayList<>(List.of(codec.emptyJson())));
        String snapshot = codec.toJson(workspace);
        if (workspace.revision() < snapshots.size() && snapshot.equals(snapshots.get((int) workspace.revision()))) {
            workspace.historyFlags(workspace.revision() > 0, workspace.revision() + 1 < snapshots.size());
            return;
        }
        while (snapshots.size() > workspace.revision() + 1) {
            snapshots.remove(snapshots.size() - 1);
        }
        snapshots.add(snapshot);
        workspace.revision(snapshots.size() - 1);
        workspace.historyFlags(workspace.revision() > 0, false);
    }

    @Override Workspace undo(String key) {
        return travel(key, -1);
    }

    @Override Workspace redo(String key) {
        return travel(key, 1);
    }

    private Workspace travel(String key, int direction) {
        Workspace workspace = findOrCreate(key);
        List<String> snapshots = history.get(key);
        long target = workspace.revision() + direction;
        if (target < 0 || target >= snapshots.size()) {
            throw new PlannerException(direction < 0 ? "Отменять нечего" : "Повторять нечего");
        }
        Workspace restored = codec.fromJson(snapshots.get((int) target));
        workspace.projects().clear();
        workspace.projects().putAll(restored.projects());
        workspace.nextId(restored.nextId());
        workspace.revision(target);
        workspace.historyFlags(target > 0, target + 1 < snapshots.size());
        return workspace;
    }

    @Override boolean persistent() { return false; }
}
