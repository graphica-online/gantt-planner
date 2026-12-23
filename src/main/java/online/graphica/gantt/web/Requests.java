package online.graphica.gantt.web;

import java.time.LocalDate;
import online.graphica.gantt.core.LinkType;
import online.graphica.gantt.core.PlannerException;

/** То, что браузер присылает серверу. */
final class Requests {
    private Requests() {
    }

    record ProjectData(String name, String description, Boolean workdaysOnly) {
    }

    record NewTask(String name, LocalDate start, Integer duration) {
    }

    record Name(String name) {
    }

    record DateValue(LocalDate date) {
    }

    record Days(Integer days) {
    }

    record Percent(Integer percent) {
    }

    record Done(Boolean done) {
    }

    record Link(LinkType type, Integer other) {
    }

    /** stageId = null убирает задачу из этапа. */
    record Stage(Integer stageId) {
    }

    static <T> T require(T value) {
        if (value == null) {
            throw new PlannerException("В запросе не хватает данных");
        }
        return value;
    }
}
