package online.graphica.gantt.core;

import java.time.LocalDate;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Одна задача. Читать данные можно отовсюду, а менять — только внутри пакета:
 * все изменения идут через Project, который проверяет правила и пересчитывает даты.
 */
public class Task {
    private final int id;
    private String name;

    LocalDate chosenStart;               // дата пользователя, для LinkType.DATE
    int duration;                        // в днях, не меньше 1
    int progress;                        // 0..100
    int progressBeforeDone;              // чтобы вернуть процент, когда сняли «Выполнено»
    LinkType linkType = LinkType.DATE;
    final Set<Integer> predecessors = new LinkedHashSet<>();
    int lag;                             // отступ от связи в днях
    Integer parentId;                    // этап, в который входит задача, или null

    LocalDate start;                     // рассчитывает Scheduler
    LocalDate end;                       // рассчитывает Scheduler

    Task(int id, String name, LocalDate chosenStart, int duration) {
        this.id = id;
        this.chosenStart = chosenStart;
        this.duration = duration;
        setName(name);
    }

    public void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new PlannerException("У задачи должно быть название");
        }
        this.name = name.trim();
    }

    public int getId() { return id; }
    public String getName() { return name; }
    public LocalDate getStart() { return start; }
    public LocalDate getEnd() { return end; }
    public int getDuration() { return duration; }
    public int getProgress() { return progress; }
    public boolean isDone() { return progress == 100; }
    public LinkType getLinkType() { return linkType; }
    public int getLag() { return lag; }
    public Integer getParentId() { return parentId; }

    /** Только для чтения: снаружи связи изменить нельзя. */
    public Set<Integer> getPredecessors() {
        return Collections.unmodifiableSet(predecessors);
    }
}
