package online.graphica.gantt.web;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import online.graphica.gantt.core.Crop;
import online.graphica.gantt.core.LinkType;
import online.graphica.gantt.core.Project;
import online.graphica.gantt.core.Task;

/** То, что сервер отдаёт браузеру в виде JSON. */
final class Views {
    private Views() {
    }

    record TaskView(int id, String number, String name, LocalDate start, LocalDate end, int duration,
                    int progress, boolean done, LinkType link, int lag, Set<Integer> predecessors,
                    Integer parentId, boolean stage, String description, String color,
                    Long coverAssetId, String cover, Map<String, Crop> coverCrops, List<String> urls) {
    }

    record ProjectView(int id, int position, String name, String description, boolean workdaysOnly,
                       int progress, String color, String icon, Long coverAssetId, String cover,
                       Map<String, Crop> coverCrops, List<TaskView> tasks) {
    }

    record WorkspaceView(boolean persistent, long revision, boolean canUndo, boolean canRedo,
                         List<ProjectView> projects) {
    }

    record StartView(boolean accepted, ProjectView project) {
    }

    record TaskPreviewView(LocalDate start, LocalDate end, int duration, int lag, boolean accepted) {
    }

    record CalendarView(List<LocalDate> holidays, List<LocalDate> workingSaturdays) {
    }

    record UploadTicketView(long assetId, String uploadUrl, String method, String contentType) {
    }

    /** Задачи идут в порядке показа: 1, 2, 2.1. */
    static ProjectView of(int id, Project p) {
        return of(id, 0, p);
    }

    static ProjectView of(int id, int position, Project p) {
        List<TaskView> tasks = new ArrayList<>();
        p.numbered().forEach((number, t) -> tasks.add(new TaskView(t.getId(), number, t.getName(),
                t.getStart(), t.getEnd(), t.getDuration(), t.getProgress(), t.isDone(), t.getLinkType(),
                t.getLag(), Set.copyOf(t.getPredecessors()), t.getParentId(), p.isStage(t.getId()),
                t.getDescription(), t.getColor(), t.getCoverAssetId(), t.getCoverUrl(),
                t.getCoverCrops(), t.getUrls())));
        return new ProjectView(id, position, p.getName(), p.getDescription(), p.isWorkdaysOnly(),
                p.progress(), p.getColor(), p.getIcon(), p.getCoverAssetId(), p.getCoverUrl(),
                p.getCoverCrops(), tasks);
    }

    static WorkspaceView of(Workspace workspace, boolean persistent) {
        List<ProjectView> projects = new ArrayList<>();
        int position = 0;
        for (var entry : workspace.projects().entrySet()) {
            projects.add(of(entry.getKey(), position++, entry.getValue()));
        }
        return new WorkspaceView(persistent, workspace.revision(), workspace.canUndo(), workspace.canRedo(), projects);
    }
}
