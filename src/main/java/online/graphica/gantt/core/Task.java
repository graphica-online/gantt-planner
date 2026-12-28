package online.graphica.gantt.core;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Одна задача. Читать данные можно отовсюду, а менять — только внутри пакета:
 * все изменения идут через Project, который проверяет правила и пересчитывает даты.
 * Оформление задачи хранится здесь тоже, чтобы проект был одним целым для API и истории.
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

    private String description = "";
    private String color = "#0066FF";
    private Long coverAssetId;
    private String coverUrl;             // временная ссылка, не сохраняется в истории
    private Map<String, Crop> coverCrops = Crop.defaults();
    private final List<String> urls = new ArrayList<>();

    Task(int id, String name, LocalDate chosenStart, int duration) {
        this.id = id;
        this.chosenStart = chosenStart;
        this.duration = duration;
        setName(name);
    }

    /** Копия нужна для копирования проекта и для preview без изменения текущего проекта. */
    Task(Task other) {
        this.id = other.id;
        this.name = other.name;
        this.chosenStart = other.chosenStart;
        this.duration = other.duration;
        this.progress = other.progress;
        this.progressBeforeDone = other.progressBeforeDone;
        this.linkType = other.linkType;
        this.predecessors.addAll(other.predecessors);
        this.lag = other.lag;
        this.parentId = other.parentId;
        this.start = other.start;
        this.end = other.end;
        this.description = other.description;
        this.color = other.color;
        this.coverAssetId = other.coverAssetId;
        this.coverUrl = other.coverUrl;
        this.coverCrops = new LinkedHashMap<>(other.coverCrops);
        this.urls.addAll(other.urls);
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
    public LocalDate getChosenStart() { return chosenStart; }
    public int getDuration() { return duration; }
    public int getProgress() { return progress; }
    public int getProgressBeforeDone() { return progressBeforeDone; }
    public boolean isDone() { return progress == 100; }
    public LinkType getLinkType() { return linkType; }
    public int getLag() { return lag; }
    public Integer getParentId() { return parentId; }

    public String getDescription() { return description; }
    public String getColor() { return color; }
    public Long getCoverAssetId() { return coverAssetId; }
    public String getCoverUrl() { return coverUrl; }
    public Map<String, Crop> getCoverCrops() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(coverCrops));
    }
    public List<String> getUrls() { return Collections.unmodifiableList(new ArrayList<>(urls)); }

    public void setDescription(String description) {
        this.description = description == null ? "" : description.trim();
    }

    public void setColor(String color) {
        if (color == null || !color.matches("#[0-9A-Fa-f]{6}")) {
            throw new PlannerException("Цвет должен быть в виде #RRGGBB");
        }
        this.color = color.toUpperCase();
    }

    public void setCoverAssetId(Long coverAssetId) {
        this.coverAssetId = coverAssetId;
        this.coverUrl = null;
    }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl; }

    public void setCoverCrops(Map<String, Crop> coverCrops) {
        this.coverCrops = coverCrops == null ? Crop.defaults() : new LinkedHashMap<>(coverCrops);
    }

    public void setUrls(List<String> urls) {
        if (urls != null) {
            for (String url : urls) {
                if (url == null || url.isBlank() || url.length() > 2000 || !url.matches("(?i)https?://.+")) {
                    throw new PlannerException("Ссылка должна начинаться с http:// или https://");
                }
            }
        }
        this.urls.clear();
        if (urls != null) {
            this.urls.addAll(urls);
        }
    }

    /** Восстановление ссылки из хранилища без проверки пользовательского ввода. */
    void addUrl(String url) {
        if (url != null && !url.isBlank()) {
            urls.add(url);
        }
    }

    /** Только для чтения: снаружи связи изменить нельзя. */
    public Set<Integer> getPredecessors() {
        return Collections.unmodifiableSet(predecessors);
    }
}
