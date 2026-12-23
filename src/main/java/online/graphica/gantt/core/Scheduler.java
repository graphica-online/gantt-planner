package online.graphica.gantt.core;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Рассчитывает даты всех задач проекта.
 * Идея: прежде чем посчитать задачу, рекурсивно считаем всё, от чего она зависит
 * (это обход графа в глубину).
 */
class Scheduler {
    private final Project project;
    private final Set<Integer> ready = new HashSet<>();      // уже посчитаны
    private final Set<Integer> inProgress = new HashSet<>(); // считаются сейчас

    Scheduler(Project project) {
        this.project = project;
    }

    void run() {
        for (Task task : project.getTasks()) {
            calculate(task);
        }
    }

    private void calculate(Task task) {
        if (ready.contains(task.getId())) {
            return;
        }
        // Вернулись к задаче, которую ещё не досчитали, значит связи замкнуты в круг.
        if (!inProgress.add(task.getId())) {
            throw new CycleException();
        }
        List<Task> subtasks = project.subtasks(task.getId());
        if (subtasks.isEmpty()) {
            calculateTask(task);
        } else {
            calculateStage(task, subtasks);
        }
        inProgress.remove(task.getId());
        ready.add(task.getId());
    }

    private void calculateTask(Task task) {
        WorkCalendar calendar = project.getCalendar();
        boolean work = project.isWorkdaysOnly();
        for (int id : task.predecessors) {
            calculate(project.task(id));
        }
        if (task.linkType == LinkType.DATE) {
            task.start = calendar.firstWorkday(task.chosenStart, work);
        } else {
            task.start = calendar.shift(project.anchor(task), task.lag, work);
        }
        task.end = calendar.endDate(task.start, task.duration, work);
    }

    /** Этап: начало — самое раннее у подзадач, конец — самый поздний. */
    private void calculateStage(Task stage, List<Task> subtasks) {
        LocalDate start = null;
        LocalDate end = null;
        int days = 0;
        int weighted = 0;
        for (Task sub : subtasks) {
            calculate(sub);
            if (start == null || sub.start.isBefore(start)) {
                start = sub.start;
            }
            if (end == null || sub.end.isAfter(end)) {
                end = sub.end;
            }
            days += sub.duration;
            weighted += sub.progress * sub.duration;
        }
        stage.start = start;
        stage.end = end;
        stage.chosenStart = start; // если подзадачи убрать, задача останется на месте
        stage.duration = project.getCalendar().duration(start, end, project.isWorkdaysOnly());
        stage.progress = (int) Math.round((double) weighted / days);
    }
}
