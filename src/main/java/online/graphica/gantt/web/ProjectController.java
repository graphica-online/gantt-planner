package online.graphica.gantt.web;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import online.graphica.gantt.core.LinkType;
import online.graphica.gantt.core.PlannerException;
import online.graphica.gantt.core.Project;
import online.graphica.gantt.core.Task;
import online.graphica.gantt.web.Views.ProjectView;
import online.graphica.gantt.web.Views.StartView;
import online.graphica.gantt.web.Views.TaskPreviewView;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import static online.graphica.gantt.web.Requests.require;

/** REST API. Правил планирования здесь нет: контроллер передаёт действие в ядро. */
@RestController
@RequestMapping("/api/projects")
class ProjectController {
    private static final String KEY = "X-Owner-Key";
    private static final int MAX_PROJECTS = 30;
    private static final int MAX_TASKS = 300;
    private final WorkspaceStore store;

    ProjectController(WorkspaceStore store) {
        this.store = store;
    }

    @GetMapping
    List<ProjectView> list(@RequestHeader(KEY) String key) {
        Workspace space = store.find(key);
        synchronized (space) {
            List<ProjectView> result = new ArrayList<>();
            int position = 0;
            for (var entry : space.projects().entrySet()) {
                result.add(Views.of(entry.getKey(), position++, entry.getValue()));
            }
            return result;
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ProjectView create(@RequestHeader(KEY) String key, @RequestBody Requests.ProjectData data) {
        Workspace space = store.findOrCreate(key);
        synchronized (space) {
            if (space.projects().size() >= MAX_PROJECTS) {
                throw new PlannerException("Не больше " + MAX_PROJECTS + " проектов");
            }
            Project project = new Project(data.name());
            applyProject(project, data);
            int id = space.nextId();
            space.nextId(id + 1);
            space.projects().put(id, project);
            store.save(key, space);
            return Views.of(id, space.projects().size() - 1, project);
        }
    }

    @GetMapping("/{id}")
    ProjectView get(@RequestHeader(KEY) String key, @PathVariable int id) {
        return withProject(key, id, (space, p) -> Views.of(id, position(space, id), p), false);
    }

    @PatchMapping("/{id}")
    ProjectView update(@RequestHeader(KEY) String key, @PathVariable int id,
                       @RequestBody Requests.ProjectData data) {
        if (data.color() != null && !data.color().matches("#[0-9A-Fa-f]{6}")) {
            throw new PlannerException("Цвет должен быть в виде #RRGGBB");
        }
        if (data.icon() != null && (data.icon().isBlank() || data.icon().length() > 80)) {
            throw new PlannerException("У значка проекта должно быть имя");
        }
        return withProject(key, id, (space, p) -> {
            applyProject(p, data);
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@RequestHeader(KEY) String key, @PathVariable int id) {
        Workspace space = store.findOrCreate(key);
        synchronized (space) {
            if (space.projects().remove(id) == null) {
                throw new ProjectNotFoundException();
            }
            store.save(key, space);
        }
    }

    @PostMapping("/{id}/copy")
    @ResponseStatus(HttpStatus.CREATED)
    ProjectView copy(@RequestHeader(KEY) String key, @PathVariable int id) {
        Workspace space = store.findOrCreate(key);
        synchronized (space) {
            Project source = space.projects().get(id);
            if (source == null) {
                throw new ProjectNotFoundException();
            }
            if (space.projects().size() >= MAX_PROJECTS) {
                throw new PlannerException("Не больше " + MAX_PROJECTS + " проектов");
            }
            Project copy = source.copy();
            copy.setName(source.getName() + " (копия)");
            int newId = space.nextId();
            space.nextId(newId + 1);
            Map<Integer, Project> ordered = new LinkedHashMap<>();
            for (var entry : space.projects().entrySet()) {
                ordered.put(entry.getKey(), entry.getValue());
                if (entry.getKey() == id) {
                    ordered.put(newId, copy);
                }
            }
            space.projects().clear();
            space.projects().putAll(ordered);
            store.save(key, space);
            return Views.of(newId, position(space, newId), copy);
        }
    }

    // ---------- задачи ----------

    @PostMapping("/{id}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    ProjectView addTask(@RequestHeader(KEY) String key, @PathVariable int id,
                        @RequestBody Requests.NewTask data) {
        return withProject(key, id, (space, p) -> {
            validateTaskFields(data.color(), data.urls());
            if (p.getTasks().size() >= MAX_TASKS) {
                throw new PlannerException("Не больше " + MAX_TASKS + " задач в проекте");
            }
            LocalDate start = data.start();
            if (start == null && data.link() != null) {
                start = p.suggestedStart(data.link().type(), require(data.link().other()));
            }
            if (start == null) {
                start = LocalDate.now();
            }
            Task task = p.addTask(data.name(), start, durationFor(p, data, start), data.afterId(), data.parentId());
            applyTask(task, data);
            if (data.link() != null) {
                int other = require(data.link().other());
                if (data.link().type() == LinkType.AFTER) {
                    p.linkAfter(task.getId(), other);
                } else if (data.link().type() == LinkType.WITH) {
                    p.linkParallel(task.getId(), other);
                } else {
                    throw new PlannerException("Связь бывает AFTER или WITH");
                }
                if (data.start() != null) {
                    p.setStartDate(task.getId(), data.start());
                }
                if (data.lag() != null) {
                    p.setLag(task.getId(), data.lag());
                }
            }
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @PostMapping("/{id}/tasks/preview")
    TaskPreviewView preview(@RequestHeader(KEY) String key, @PathVariable int id,
                            @RequestBody Requests.NewTask data) {
        return withProject(key, id, (space, original) -> {
            Project draft = original.copy();
            LocalDate start = data.start();
            if (start == null && data.link() != null) {
                start = original.suggestedStart(data.link().type(), require(data.link().other()));
            }
            if (start == null) {
                start = LocalDate.now();
            }
            Task task = draft.addTask(data.name(), start, durationFor(draft, data, start), data.afterId(), data.parentId());
            applyTask(task, data);
            boolean accepted = true;
            if (data.link() != null) {
                int other = require(data.link().other());
                if (data.link().type() == LinkType.AFTER) {
                    draft.linkAfter(task.getId(), other);
                } else if (data.link().type() == LinkType.WITH) {
                    draft.linkParallel(task.getId(), other);
                } else {
                    throw new PlannerException("Связь бывает AFTER или WITH");
                }
                accepted = draft.setStartDate(task.getId(), start);
                if (data.lag() != null) {
                    draft.setLag(task.getId(), data.lag());
                }
            }
            return new TaskPreviewView(task.getStart(), task.getEnd(), task.getDuration(), task.getLag(), accepted);
        }, false);
    }

    @PatchMapping("/{id}/tasks/{task}")
    ProjectView taskDetails(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                            @RequestBody Requests.TaskData data) {
        return withProject(key, id, (space, p) -> {
            validateTaskFields(data.color(), data.urls());
            Task value = p.task(task);
            if (data.name() != null) {
                value.setName(data.name());
            }
            applyTask(value, data);
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @DeleteMapping("/{id}/tasks/{task}")
    ProjectView removeTask(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task) {
        return withProject(key, id, (space, p) -> {
            p.removeTask(task);
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @PutMapping("/{id}/tasks/{task}/name")
    ProjectView rename(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                       @RequestBody Requests.Name data) {
        return withProject(key, id, (space, p) -> {
            p.task(task).setName(data.name());
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @PutMapping("/{id}/tasks/{task}/start")
    StartView start(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                    @RequestBody Requests.DateValue data) {
        return withProject(key, id, (space, p) -> {
            boolean accepted = p.setStartDate(task, data.date());
            return new StartView(accepted, Views.of(id, position(space, id), p));
        }, true);
    }

    @PutMapping("/{id}/tasks/{task}/end")
    ProjectView end(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                    @RequestBody Requests.DateValue data) {
        return withProject(key, id, (space, p) -> {
            p.setEndDate(task, data.date());
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @PutMapping("/{id}/tasks/{task}/duration")
    ProjectView duration(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                         @RequestBody Requests.Days data) {
        return withProject(key, id, (space, p) -> {
            p.setDuration(task, require(data.days()));
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @PutMapping("/{id}/tasks/{task}/progress")
    ProjectView progress(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                         @RequestBody Requests.Percent data) {
        return withProject(key, id, (space, p) -> {
            p.setProgress(task, require(data.percent()));
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @PutMapping("/{id}/tasks/{task}/done")
    ProjectView done(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                     @RequestBody Requests.Done data) {
        return withProject(key, id, (space, p) -> {
            p.setDone(task, require(data.done()));
            return Views.of(id, position(space, id), p);
        }, true);
    }

    // ---------- связи и этапы ----------

    @PostMapping("/{id}/tasks/{task}/links")
    ProjectView link(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                     @RequestBody Requests.Link data) {
        return withProject(key, id, (space, p) -> {
            int other = require(data.other());
            if (require(data.type()) == LinkType.AFTER) {
                p.linkAfter(task, other);
            } else if (data.type() == LinkType.WITH) {
                p.linkParallel(task, other);
            } else {
                throw new PlannerException("Связь бывает AFTER или WITH");
            }
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @PutMapping("/{id}/tasks/{task}/links")
    ProjectView replaceLinks(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                             @RequestBody Requests.Links data) {
        return withProject(key, id, (space, p) -> {
            p.replaceLinks(task, require(data.type()), data.predecessors(), data.date(), data.lag());
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @DeleteMapping("/{id}/tasks/{task}/links/{other}")
    ProjectView unlink(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                       @PathVariable int other) {
        return withProject(key, id, (space, p) -> {
            p.unlink(task, other);
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @PutMapping("/{id}/tasks/{task}/position")
    ProjectView moveTask(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                         @RequestBody Requests.MoveTask data) {
        return withProject(key, id, (space, p) -> {
            p.moveTask(task, data.beforeId());
            return Views.of(id, position(space, id), p);
        }, true);
    }

    @PutMapping("/{id}/tasks/{task}/stage")
    ProjectView stage(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                      @RequestBody Requests.Stage data) {
        return withProject(key, id, (space, p) -> {
            if (data.stageId() == null) {
                p.removeFromStage(task);
            } else {
                p.moveToStage(task, data.stageId());
            }
            return Views.of(id, position(space, id), p);
        }, true);
    }

    // ---------- общее ----------

    private <T> T withProject(String key, int id, java.util.function.BiFunction<Workspace, Project, T> action,
                              boolean write) {
        Workspace space = write ? store.findOrCreate(key) : store.find(key);
        synchronized (space) {
            Project project = space.projects().get(id);
            if (project == null) {
                throw new ProjectNotFoundException();
            }
            T result = action.apply(space, project);
            if (write) {
                store.save(key, space);
            }
            return result;
        }
    }

    private static int position(Workspace space, int id) {
        int position = 0;
        for (Integer projectId : space.projects().keySet()) {
            if (projectId == id) {
                return position;
            }
            position++;
        }
        return position;
    }

    private static void validateTaskFields(String color, List<String> urls) {
        if (color != null && !color.matches("#[0-9A-Fa-f]{6}")) {
            throw new PlannerException("Цвет должен быть в виде #RRGGBB");
        }
        if (urls != null) {
            for (String url : urls) {
                if (url == null || url.isBlank() || url.length() > 2000 || !url.matches("(?i)https?://.+")) {
                    throw new PlannerException("Ссылка должна начинаться с http:// или https://");
                }
            }
        }
    }

    private static int durationFor(Project project, Requests.NewTask data, LocalDate start) {
        if (data.duration() != null) {
            return data.duration();
        }
        if (data.end() == null) {
            throw new PlannerException("В запросе не хватает данных");
        }
        return project.getCalendar().duration(start, data.end(), project.isWorkdaysOnly());
    }

    private static void applyProject(Project project, Requests.ProjectData data) {
        if (data.name() != null) {
            project.setName(data.name());
        }
        if (data.description() != null) {
            project.setDescription(data.description());
        }
        if (data.workdaysOnly() != null) {
            project.setWorkdaysOnly(data.workdaysOnly());
        }
        if (data.color() != null) {
            project.setColor(data.color());
        }
        if (data.icon() != null) {
            project.setIcon(data.icon());
        }
        if (Boolean.TRUE.equals(data.removeCover())) {
            project.setCoverAssetId(null);
        } else if (data.coverAssetId() != null) {
            project.setCoverAssetId(data.coverAssetId());
        }
        if (data.coverCrops() != null) {
            project.setCoverCrops(data.coverCrops());
        }
    }

    private static void applyTask(Task task, Requests.NewTask data) {
        if (data.color() != null) {
            task.setColor(data.color());
        }
        if (data.description() != null) {
            task.setDescription(data.description());
        }
        if (data.coverAssetId() != null) {
            task.setCoverAssetId(data.coverAssetId());
        }
        if (data.coverCrops() != null) {
            task.setCoverCrops(data.coverCrops());
        }
        if (data.urls() != null) {
            task.setUrls(data.urls());
        }
    }

    private static void applyTask(Task task, Requests.TaskData data) {
        if (data.description() != null) {
            task.setDescription(data.description());
        }
        if (data.color() != null) {
            task.setColor(data.color());
        }
        if (Boolean.TRUE.equals(data.removeCover())) {
            task.setCoverAssetId(null);
        } else if (data.coverAssetId() != null) {
            task.setCoverAssetId(data.coverAssetId());
        }
        if (data.coverCrops() != null) {
            task.setCoverCrops(data.coverCrops());
        }
        if (data.urls() != null) {
            task.setUrls(data.urls());
        }
    }
}
