package online.graphica.gantt.web;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import online.graphica.gantt.core.LinkType;
import online.graphica.gantt.core.Project;

/** То, что сервер отдаёт браузеру в виде JSON. */
final class Views {
    private Views() {
    }

    record TaskView(int id, String number, String name, LocalDate start, LocalDate end, int duration,
                    int progress, boolean done, LinkType link, int lag, Set<Integer> predecessors,
                    Integer parentId, boolean stage) {
    }

    record ProjectView(int id, String name, String description, boolean workdaysOnly, int progress,
                       List<TaskView> tasks) {
    }

    /** accepted = false, если дату начала пришлось поправить. */
    record StartView(boolean accepted, ProjectView project) {
    }

    /** Задачи идут в порядке показа: 1, 2, 2.1. */
    static ProjectView of(int id, Project p) {
        List<TaskView> tasks = p.numbered().entrySet().stream().map(e -> {
            var t = e.getValue();
            return new TaskView(t.getId(), e.getKey(), t.getName(), t.getStart(), t.getEnd(),
                    t.getDuration(), t.getProgress(), t.isDone(), t.getLinkType(), t.getLag(),
                    Set.copyOf(t.getPredecessors()), t.getParentId(), p.isStage(t.getId()));
        }).toList();
        return new ProjectView(id, p.getName(), p.getDescription(), p.isWorkdaysOnly(), p.progress(), tasks);
    }
}
