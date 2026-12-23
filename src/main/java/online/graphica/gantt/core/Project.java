package online.graphica.gantt.core;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Проект и все действия над его задачами. После каждого изменения даты пересчитываются. */
public class Project {
    private String name;
    private String description = "";
    private boolean workdaysOnly;
    private int nextId = 1;
    private final WorkCalendar calendar = new WorkCalendar();
    /* LinkedHashMap: быстрый поиск по номеру и сохранение порядка задач. */
    private final Map<Integer, Task> tasks = new LinkedHashMap<>();

    public Project(String name) {
        setName(name);
    }

    public void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new PlannerException("У проекта должно быть название");
        }
        this.name = name.trim();
    }

    public void setDescription(String description) {
        this.description = description == null ? "" : description.trim();
    }

    public void setWorkdaysOnly(boolean workdaysOnly) {
        this.workdaysOnly = workdaysOnly;
        recalculate();
    }

    public String getName() { return name; }
    public String getDescription() { return description; }
    public boolean isWorkdaysOnly() { return workdaysOnly; }
    public WorkCalendar getCalendar() { return calendar; }

    public List<Task> getTasks() {
        return new ArrayList<>(tasks.values());
    }

    public Task task(int id) {
        Task task = tasks.get(id);
        if (task == null) {
            throw new PlannerException("Задачи №" + id + " нет");
        }
        return task;
    }

    public List<Task> subtasks(int id) {
        return tasks.values().stream()
                .filter(t -> t.parentId != null && t.parentId == id)
                .collect(Collectors.toList());
    }

    public boolean isStage(int id) {
        return !subtasks(id).isEmpty();
    }

    // ---------- задачи ----------

    public Task addTask(String name, LocalDate start, int duration) {
        checkDuration(duration);
        checkDate(start);
        Task task = new Task(nextId++, name, start, duration);
        tasks.put(task.getId(), task);
        recalculate();
        return task;
    }

    /** Удаляет задачу, а у этапа — и подзадачи. Зависящие задачи остаются на своих датах. */
    public void removeTask(int id) {
        List<Task> gone = subtasks(id);
        gone.add(task(id));
        for (Task removed : gone) {
            for (Task other : tasks.values()) {
                if (other.predecessors.contains(removed.getId())) {
                    dropLink(other, removed.getId());
                }
            }
        }
        for (Task removed : gone) {
            tasks.remove(removed.getId());
        }
        recalculate();
    }

    public void setDuration(int id, int duration) {
        checkDuration(duration);
        leaf(id).duration = duration;
        recalculate();
    }

    public void setEndDate(int id, LocalDate end) {
        Task task = leaf(id);
        checkDate(end);
        setDuration(id, calendar.duration(task.start, end, workdaysOnly));
    }

    /**
     * Дата начала вручную. У связанной задачи связь остаётся, а меняется отступ.
     * Возвращает false, если пришлось поправить дату: раньше предыдущей задачи начать нельзя.
     */
    public boolean setStartDate(int id, LocalDate date) {
        Task task = leaf(id);
        checkDate(date);
        boolean accepted = true;
        if (task.linkType == LinkType.DATE) {
            task.chosenStart = date;
        } else {
            int lag = calendar.distance(anchor(task), date, workdaysOnly);
            if (task.linkType == LinkType.AFTER && lag < 0) {
                lag = 0;
                accepted = false;
            }
            task.lag = lag;
        }
        recalculate();
        return accepted;
    }

    public void setProgress(int id, int progress) {
        if (progress < 0 || progress > 100) {
            throw new PlannerException("Готовность — от 0 до 100 процентов");
        }
        leaf(id).progress = progress;
        recalculate();
    }

    /** Галочка «Выполнено». У этапа отмечает все подзадачи. */
    public void setDone(int id, boolean done) {
        List<Task> targets = subtasks(id);
        if (targets.isEmpty()) {
            targets.add(task(id));
        }
        for (Task t : targets) {
            if (done && !t.isDone()) {
                t.progressBeforeDone = t.progress;
                t.progress = 100;
            } else if (!done && t.isDone()) {
                t.progress = t.progressBeforeDone;
            }
        }
        recalculate();
    }

    // ---------- связи ----------

    /** Задача id начнётся после задачи before. Таких задач может быть несколько. */
    public void linkAfter(int id, int before) {
        Task task = checkLink(id, before);
        if (task.linkType != LinkType.AFTER) {
            task.predecessors.clear();
        }
        task.predecessors.add(before);
        task.linkType = LinkType.AFTER;
        task.lag = 0;
        recalculate();
    }

    /** Задача id пойдёт параллельно с задачей other. */
    public void linkParallel(int id, int other) {
        Task task = checkLink(id, other);
        task.predecessors.clear();
        task.predecessors.add(other);
        task.linkType = LinkType.WITH;
        task.lag = 0;
        recalculate();
    }

    public void unlink(int id, int before) {
        dropLink(task(id), before);
        recalculate();
    }

    private Task checkLink(int id, int other) {
        Task task = task(id);
        task(other); // проверяем, что вторая задача существует
        if (isStage(id)) {
            throw new PlannerException("Этап начинается по своим подзадачам. Свяжите одну из них");
        }
        if (dependsOn(other, id)) {
            throw new CycleException();
        }
        return task;
    }

    /** Зависит ли задача a от задачи b: напрямую, через другие задачи или как этап. */
    public boolean dependsOn(int a, int b) {
        return dependsOn(a, b, new HashSet<>());
    }

    /* seen хранит уже проверенные задачи, чтобы не обходить одну и ту же цепочку много раз. */
    private boolean dependsOn(int a, int b, Set<Integer> seen) {
        if (a == b) {
            return true;
        }
        if (!seen.add(a)) {
            return false;
        }
        for (int before : task(a).predecessors) {
            if (dependsOn(before, b, seen)) {
                return true;
            }
        }
        for (Task sub : subtasks(a)) {
            if (dependsOn(sub.getId(), b, seen)) {
                return true;
            }
        }
        return false;
    }

    private void dropLink(Task task, int before) {
        task.predecessors.remove(before);
        if (task.predecessors.isEmpty()) {
            detach(task);
        }
    }

    /** Убирает все связи, задача остаётся на своей дате. */
    private void detach(Task task) {
        task.predecessors.clear();
        task.linkType = LinkType.DATE;
        task.chosenStart = task.start;
        task.lag = 0;
    }

    /** Дата, от которой отсчитывается связанная задача. */
    LocalDate anchor(Task task) {
        if (task.linkType == LinkType.WITH) {
            return task(task.predecessors.iterator().next()).start;
        }
        LocalDate latest = null;
        for (int id : task.predecessors) {
            LocalDate end = task(id).end;
            if (latest == null || end.isAfter(latest)) {
                latest = end;
            }
        }
        return calendar.firstWorkday(latest.plusDays(1), workdaysOnly);
    }

    // ---------- этапы ----------

    /** Делает задачу id подзадачей этапа stageId. Уровень вложенности один. */
    public void moveToStage(int id, int stageId) {
        Task task = task(id);
        Task stage = task(stageId);
        if (id == stageId || stage.parentId != null || isStage(id)) {
            throw new PlannerException("Подзадача может быть только первого уровня");
        }
        if (dependsOn(id, stageId)) {
            throw new CycleException();
        }
        detach(stage); // сроки этапа теперь складываются из подзадач
        task.parentId = stageId;
        recalculate();
    }

    public void removeFromStage(int id) {
        task(id).parentId = null;
        recalculate();
    }

    // ---------- итоги ----------

    /** Задачи в порядке показа с номерами: 1, 2, 2.1. */
    public Map<String, Task> numbered() {
        Map<String, Task> result = new LinkedHashMap<>();
        int number = 0;
        for (Task task : tasks.values()) {
            if (task.parentId != null) {
                continue;
            }
            result.put(String.valueOf(++number), task);
            int sub = 0;
            for (Task child : subtasks(task.getId())) {
                result.put(number + "." + ++sub, child);
            }
        }
        return result;
    }

    /** Готовность проекта: длинные задачи весят больше коротких. */
    public int progress() {
        int days = 0;
        int weighted = 0;
        for (Task t : tasks.values()) {
            if (!isStage(t.getId())) {
                days += t.duration;
                weighted += t.progress * t.duration;
            }
        }
        return days == 0 ? 0 : (int) Math.round((double) weighted / days);
    }

    // ---------- внутреннее ----------

    private Task leaf(int id) {
        if (isStage(id)) {
            throw new PlannerException("Сроки и готовность этапа считаются по подзадачам");
        }
        return task(id);
    }

    private void checkDuration(int duration) {
        if (duration < 1 || duration > 1000) {
            throw new PlannerException("Длительность — от 1 до 1000 дней");
        }
    }

    /* Расчёт идёт по дням, поэтому дата из далёкого будущего подвесила бы программу. */
    private void checkDate(LocalDate date) {
        if (date == null || date.getYear() < 2000 || date.getYear() > 2100) {
            throw new PlannerException("Дата должна быть между 2000 и 2100 годом");
        }
    }

    private void recalculate() {
        new Scheduler(this).run();
    }
}
