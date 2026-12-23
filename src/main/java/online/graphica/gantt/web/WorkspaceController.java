package online.graphica.gantt.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Состояние всей рабочей области и серверная история. */
@RestController
@RequestMapping("/api/workspace")
class WorkspaceController {
    private static final String KEY = "X-Owner-Key";
    private final WorkspaceStore store;

    WorkspaceController(WorkspaceStore store) {
        this.store = store;
    }

    @GetMapping
    Views.WorkspaceView get(@RequestHeader(KEY) String key) {
        Workspace workspace = store.find(key);
        synchronized (workspace) {
            return Views.of(workspace, store.persistent());
        }
    }

    @PostMapping("/undo")
    Views.WorkspaceView undo(@RequestHeader(KEY) String key) {
        Workspace workspace = store.undo(key);
        synchronized (workspace) {
            return Views.of(workspace, store.persistent());
        }
    }

    @PostMapping("/redo")
    Views.WorkspaceView redo(@RequestHeader(KEY) String key) {
        Workspace workspace = store.redo(key);
        synchronized (workspace) {
            return Views.of(workspace, store.persistent());
        }
    }
}
