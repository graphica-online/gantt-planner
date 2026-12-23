package online.graphica.gantt.web;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import online.graphica.gantt.core.LinkType;
import online.graphica.gantt.core.PlannerException;
import online.graphica.gantt.core.Project;
import online.graphica.gantt.web.Views.ProjectView;
import online.graphica.gantt.web.Views.StartView;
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

/**
 * REST API. Правил планирования здесь нет: контроллер находит проект посетителя
 * и передаёт действие в ядро. Посетителя узнаём по заголовку X-Owner-Key.
 */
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

    // ---------- проекты ----------

    @GetMapping
    List<ProjectView> list(@RequestHeader(KEY) String key) {
        Workspace space = store.find(key);
        synchronized (space) {
            return space.projects.entrySet().stream()
                    .map(e -> Views.of(e.getKey(), e.getValue()))
                    .toList();
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ProjectView create(@RequestHeader(KEY) String key, @RequestBody Requests.ProjectData data) {
        Project project = new Project(data.name()); // сначала проверяем название
        project.setDescription(data.description());
        project.setWorkdaysOnly(Boolean.TRUE.equals(data.workdaysOnly()));
        Workspace space = store.findOrCreate(key);
        synchronized (space) {
            if (space.projects.size() >= MAX_PROJECTS) {
                throw new PlannerException("Не больше " + MAX_PROJECTS + " проектов");
            }
            int id = space.nextId++;
            space.projects.put(id, project);
            return Views.of(id, project);
        }
    }

    @GetMapping("/{id}")
    ProjectView get(@RequestHeader(KEY) String key, @PathVariable int id) {
        return change(key, id, p -> {
        });
    }

    @PatchMapping("/{id}")
    ProjectView update(@RequestHeader(KEY) String key, @PathVariable int id,
                       @RequestBody Requests.ProjectData data) {
        return change(key, id, p -> {
            if (data.name() != null) {
                p.setName(data.name());
            }
            if (data.description() != null) {
                p.setDescription(data.description());
            }
            if (data.workdaysOnly() != null) {
                p.setWorkdaysOnly(data.workdaysOnly());
            }
        });
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@RequestHeader(KEY) String key, @PathVariable int id) {
        Workspace space = store.find(key);
        synchronized (space) {
            if (space.projects.remove(id) == null) {
                throw new ProjectNotFoundException();
            }
        }
    }

    // ---------- задачи ----------

    @PostMapping("/{id}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    ProjectView addTask(@RequestHeader(KEY) String key, @PathVariable int id,
                        @RequestBody Requests.NewTask data) {
        return change(key, id, p -> {
            if (p.getTasks().size() >= MAX_TASKS) {
                throw new PlannerException("Не больше " + MAX_TASKS + " задач в проекте");
            }
            p.addTask(data.name(), data.start(), require(data.duration()));
        });
    }

    @DeleteMapping("/{id}/tasks/{task}")
    ProjectView removeTask(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task) {
        return change(key, id, p -> p.removeTask(task));
    }

    @PutMapping("/{id}/tasks/{task}/name")
    ProjectView rename(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                       @RequestBody Requests.Name data) {
        return change(key, id, p -> p.task(task).setName(data.name()));
    }

    @PutMapping("/{id}/tasks/{task}/start")
    StartView start(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                    @RequestBody Requests.DateValue data) {
        return withProject(key, id, p -> {
            boolean accepted = p.setStartDate(task, data.date());
            return new StartView(accepted, Views.of(id, p));
        });
    }

    @PutMapping("/{id}/tasks/{task}/end")
    ProjectView end(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                    @RequestBody Requests.DateValue data) {
        return change(key, id, p -> p.setEndDate(task, data.date()));
    }

    @PutMapping("/{id}/tasks/{task}/duration")
    ProjectView duration(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                         @RequestBody Requests.Days data) {
        return change(key, id, p -> p.setDuration(task, require(data.days())));
    }

    @PutMapping("/{id}/tasks/{task}/progress")
    ProjectView progress(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                         @RequestBody Requests.Percent data) {
        return change(key, id, p -> p.setProgress(task, require(data.percent())));
    }

    @PutMapping("/{id}/tasks/{task}/done")
    ProjectView done(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                     @RequestBody Requests.Done data) {
        return change(key, id, p -> p.setDone(task, require(data.done())));
    }

    // ---------- связи и этапы ----------

    @PostMapping("/{id}/tasks/{task}/links")
    ProjectView link(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                     @RequestBody Requests.Link data) {
        return change(key, id, p -> {
            int other = require(data.other());
            if (require(data.type()) == LinkType.AFTER) {
                p.linkAfter(task, other);
            } else if (data.type() == LinkType.WITH) {
                p.linkParallel(task, other);
            } else {
                throw new PlannerException("Связь бывает AFTER или WITH");
            }
        });
    }

    @DeleteMapping("/{id}/tasks/{task}/links/{other}")
    ProjectView unlink(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                       @PathVariable int other) {
        return change(key, id, p -> p.unlink(task, other));
    }

    @PutMapping("/{id}/tasks/{task}/stage")
    ProjectView stage(@RequestHeader(KEY) String key, @PathVariable int id, @PathVariable int task,
                      @RequestBody Requests.Stage data) {
        return change(key, id, p -> {
            if (data.stageId() == null) {
                p.removeFromStage(task);
            } else {
                p.moveToStage(task, data.stageId());
            }
        });
    }

    // ---------- общее ----------

    private ProjectView change(String key, int id, Consumer<Project> action) {
        return withProject(key, id, p -> {
            action.accept(p);
            return Views.of(id, p);
        });
    }

    /* synchronized: два запроса одного посетителя не меняют проект одновременно. */
    private <T> T withProject(String key, int id, Function<Project, T> action) {
        Workspace space = store.find(key);
        synchronized (space) {
            Project project = space.projects.get(id);
            if (project == null) {
                throw new ProjectNotFoundException();
            }
            return action.apply(project);
        }
    }
}
