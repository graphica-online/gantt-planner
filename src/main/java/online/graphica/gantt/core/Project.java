package online.graphica.gantt.core;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Проект и все действия над его задачами. После каждого изменения даты пересчитываются. */
public class Project {
    private String name;
    private String description = "";
    private boolean workdaysOnly;
    private int nextId = 1;
    private String color = "#0066FF";
    private String icon = "Flag01";
    private Long coverAssetId;
    private String coverUrl;             // временная ссылка, не сохраняется в истории
    private Map<String, Crop> coverCrops = Crop.defaults();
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
    public String getColor() { return color; }
    public String getIcon() { return icon; }
    public Long getCoverAssetId() { return coverAssetId; }
    public String getCoverUrl() { return coverUrl; }
    public Map<String, Crop> getCoverCrops() { return new LinkedHashMap<>(coverCrops); }
    public int getNextId() { return nextId; }

    public void setColor(String color) {
        if (color == null || !color.matches("#[0-9A-Fa-f]{6}")) {
            throw new PlannerException("Цвет должен быть в виде #RRGGBB");
        }
        this.color = color.toUpperCase();
    }

    public void setIcon(String icon) {
        if (icon == null || icon.isBlank() || icon.length() > 80) {
            throw new PlannerException("У значка проекта должно быть имя");
        }
        this.icon = icon.trim();
    }

    public void setCoverAssetId(Long coverAssetId) {
        this.coverAssetId = coverAssetId;
        this.coverUrl = null;
    }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl; }

    public void setCoverCrops(Map<String, Crop> coverCrops) {
        this.coverCrops = coverCrops == null ? Crop.defaults() : new LinkedHashMap<>(coverCrops);
    }

    public void setNextId(int nextId) {
        this.nextId = Math.max(1, nextId);
    }

    public List<Task> getTasks() {
        return new ArrayList<>(tasks.values());
    }

    /** Полная копия для нового проекта: связи и номера задач остаются внутри копии. */
    public Project copy() {
        Project copy = new Project(name);
        copy.description = description;
        copy.workdaysOnly = workdaysOnly;
        copy.nextId = nextId;
        copy.color = color;
        copy.icon = icon;
        copy.coverAssetId = coverAssetId;
        copy.coverUrl = coverUrl;
        copy.coverCrops = new LinkedHashMap<>(coverCrops);
        for (Task task : tasks.values()) {
            Task clone = new Task(task);
            copy.tasks.put(clone.getId(), clone);
        }
        copy.recalculate();
        return copy;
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
        return addTask(name, start, duration, null, null);
    }

    /**
     * Добавляет задачу после afterId (или в конец) и, при необходимости, в этап.
     * Порядок важен для интерфейса: новая следующая задача появляется рядом с исходной.
     */
    public Task addTask(String name, LocalDate start, int duration, Integer afterId, Integer parentId) {
        checkDuration(duration);
        checkDate(start);
        if (name == null || name.isBlank()) {
            throw new PlannerException("У задачи должно быть название");
        }
        Task parent = null;
        if (parentId != null) {
            parent = task(parentId);
            if (parent.parentId != null) {
                throw new PlannerException("Подзадача может быть только первого уровня");
            }
        }
        if (afterId != null) {
            Task after = task(afterId);
            if (!Objects.equals(after.parentId, parentId)) {
                throw new PlannerException("Новая задача должна быть в том же уровне, что и исходная");
            }
        }
        Task task = new Task(nextId++, name, start, duration);
        task.parentId = parentId;
        if (parent != null && parent.linkType != LinkType.DATE) {
            detach(parent);
        }
        if (afterId == null) {
            tasks.put(task.getId(), task);
        } else {
            Map<Integer, Task> ordered = new LinkedHashMap<>();
            for (var entry : tasks.entrySet()) {
                ordered.put(entry.getKey(), entry.getValue());
                if (entry.getKey().equals(afterId)) {
                    ordered.put(task.getId(), task);
                }
            }
            tasks.clear();
            tasks.putAll(ordered);
        }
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

    public void setLag(int id, int lag) {
        Task task = leaf(id);
        if (task.linkType == LinkType.AFTER && lag < 0) {
            throw new PlannerException("Для связи «после» отступ не может быть отрицательным");
        }
        task.lag = lag;
        recalculate();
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

    /** Заменяет все связи задачи одной операцией (нужно для панели задачи и истории). */
    public void replaceLinks(int id, LinkType type, List<Integer> predecessors,
                             LocalDate date, Integer lag) {
        leaf(id);
        if (date != null) {
            checkDate(date);
        }
        if (type == LinkType.DATE) {
            detach(task(id));
            if (date != null) {
                checkDate(date);
                task(id).chosenStart = date;
            }
            recalculate();
            return;
        }
        if (predecessors == null || predecessors.isEmpty()) {
            throw new PlannerException("Выберите задачу для связи");
        }
        if (type == LinkType.AFTER && lag != null && lag < 0) {
            throw new PlannerException("Для связи «после» отступ не может быть отрицательным");
        }
        if (type == LinkType.WITH && predecessors.size() != 1) {
            throw new PlannerException("Для параллельной связи нужна одна задача");
        }
        for (int before : predecessors) {
            checkLink(id, before);
        }
        detach(task(id));
        if (type == LinkType.AFTER) {
            for (int before : predecessors) {
                linkAfter(id, before);
            }
        } else {
            linkParallel(id, predecessors.get(0));
        }
        if (date != null) {
            setStartDate(id, date);
        }
        if (lag != null) {
            setLag(id, lag);
        }
    }

    /** Дата, с которой Java предлагает начать новую связанную задачу. */
    public LocalDate suggestedStart(LinkType type, int other) {
        Task task = task(other);
        LocalDate date = type == LinkType.WITH ? task.start : task.end.plusDays(1);
        return calendar.firstWorkday(date, workdaysOnly);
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

    /**
     * Переносит задачу вверх или вниз среди соседей того же уровня.
     * beforeId = null ставит задачу последней в её уровне.
     */
    public void moveTask(int id, Integer beforeId) {
        Task moving = task(id);
        if (beforeId != null && beforeId == id) {
            return;
        }
        if (beforeId != null) {
            Task before = task(beforeId);
            if (!Objects.equals(before.parentId, moving.parentId)) {
                throw new PlannerException("Переставлять задачу можно только среди соседей того же уровня");
            }
        }
        Map<Integer, Task> ordered = new LinkedHashMap<>();
        for (Task t : tasks.values()) {
            if (t.getId() == id) {
                continue;
            }
            if (beforeId != null && t.getId() == beforeId) {
                ordered.put(id, moving);
            }
            ordered.put(t.getId(), t);
        }
        if (beforeId == null) {
            ordered.put(id, moving);
        }
        tasks.clear();
        tasks.putAll(ordered);
        recalculate();
    }

    // ---------- восстановление из хранилища ----------

    /** Осторожно: метод для репозитория, пользовательские действия идут через проверенные методы выше. */
    public void restoreTask(int id, String name, LocalDate chosenStart, int duration, int progress,
                            int progressBeforeDone, LinkType linkType, int lag, Integer parentId,
                            String description, String color, Long coverAssetId,
                            Map<String, Crop> coverCrops, List<String> urls) {
        if (tasks.containsKey(id)) {
            throw new PlannerException("В проекте уже есть задача с таким номером");
        }
        checkDuration(duration);
        checkDate(chosenStart);
        Task task = new Task(id, name, chosenStart, duration);
        task.progress = progress;
        task.progressBeforeDone = progressBeforeDone;
        task.linkType = linkType;
        task.lag = lag;
        task.parentId = parentId;
        task.setDescription(description);
        task.setColor(color);
        task.setCoverAssetId(coverAssetId);
        task.setCoverCrops(coverCrops);
        task.setUrls(urls);
        tasks.put(id, task);
        nextId = Math.max(nextId, id + 1);
    }

    public void restoreDependency(int taskId, int predecessorId) {
        task(taskId).predecessors.add(predecessorId);
    }

    public void restoreUrl(int taskId, String url) {
        task(taskId).addUrl(url);
    }

    /** Вызывается репозиторием после восстановления всех задач и связей. */
    public void finishRestore() {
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
