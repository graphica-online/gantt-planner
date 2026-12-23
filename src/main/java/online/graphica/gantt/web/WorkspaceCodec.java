package online.graphica.gantt.web;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import online.graphica.gantt.core.Crop;
import online.graphica.gantt.core.LinkType;
import online.graphica.gantt.core.Project;
import online.graphica.gantt.core.Task;
import org.springframework.stereotype.Component;

/** JSON-снимок для истории. Даты и готовность после восстановления считает Java Scheduler. */
@Component
class WorkspaceCodec {
    private final ObjectMapper mapper;

    WorkspaceCodec(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    record WorkspaceState(int nextId, List<ProjectState> projects) {}
    record ProjectState(int id, String name, String description, boolean workdaysOnly,
                        String color, String icon, Long coverAssetId,
                        Map<String, Crop> coverCrops, int nextTaskId, List<TaskState> tasks) {}
    record TaskState(int id, String name, java.time.LocalDate chosenStart, int duration,
                     int progress, int progressBeforeDone, LinkType linkType, int lag,
                     Integer parentId, List<Integer> predecessors, String description,
                     String color, Long coverAssetId, Map<String, Crop> coverCrops,
                     List<String> urls) {}

    String emptyJson() {
        return toJson(new WorkspaceState(1, List.of()));
    }

    String toJson(Workspace workspace) {
        return toJson(toState(workspace));
    }

    String toJson(WorkspaceState state) {
        try {
            return mapper.writeValueAsString(state);
        } catch (JsonProcessingException e) {
            throw new PlannerException("Не удалось сохранить историю проекта");
        }
    }

    Workspace fromJson(String json) {
        try {
            return fromState(mapper.readValue(json, WorkspaceState.class));
        } catch (JsonProcessingException e) {
            throw new PlannerException("Не удалось восстановить историю проекта");
        }
    }

    WorkspaceState toState(Workspace workspace) {
        List<ProjectState> projects = new ArrayList<>();
        workspace.projects().forEach((id, project) -> projects.add(new ProjectState(
                id, project.getName(), project.getDescription(), project.isWorkdaysOnly(),
                project.getColor(), project.getIcon(), project.getCoverAssetId(),
                project.getCoverCrops(), project.getNextId(), taskStates(project))));
        return new WorkspaceState(workspace.nextId(), projects);
    }

    private List<TaskState> taskStates(Project project) {
        List<TaskState> result = new ArrayList<>();
        for (Task task : project.getTasks()) {
            result.add(new TaskState(task.getId(), task.getName(), task.getChosenStart(),
                    task.getDuration(), task.getProgress(), task.getProgressBeforeDone(),
                    task.getLinkType(), task.getLag(), task.getParentId(),
                    new ArrayList<>(task.getPredecessors()), task.getDescription(), task.getColor(),
                    task.getCoverAssetId(), task.getCoverCrops(), task.getUrls()));
        }
        return result;
    }

    Workspace fromState(WorkspaceState state) {
        Workspace workspace = new Workspace();
        workspace.nextId(state.nextId());
        for (ProjectState projectState : state.projects()) {
            Project project = new Project(projectState.name());
            project.setDescription(projectState.description());
            project.setWorkdaysOnly(projectState.workdaysOnly());
            project.setColor(projectState.color());
            project.setIcon(projectState.icon());
            project.setCoverAssetId(projectState.coverAssetId());
            project.setCoverCrops(projectState.coverCrops());
            project.setNextId(projectState.nextTaskId());
            for (TaskState taskState : projectState.tasks()) {
                project.restoreTask(taskState.id(), taskState.name(), taskState.chosenStart(),
                        taskState.duration(), taskState.progress(), taskState.progressBeforeDone(),
                        taskState.linkType(), taskState.lag(), taskState.parentId(),
                        taskState.description(), taskState.color(), taskState.coverAssetId(),
                        taskState.coverCrops(), taskState.urls());
                for (Integer predecessor : taskState.predecessors()) {
                    project.restoreDependency(taskState.id(), predecessor);
                }
            }
            project.finishRestore();
            workspace.projects().put(projectState.id(), project);
        }
        return workspace;
    }
}
