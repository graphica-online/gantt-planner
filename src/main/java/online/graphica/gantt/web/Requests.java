package online.graphica.gantt.web;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import online.graphica.gantt.core.Crop;
import online.graphica.gantt.core.LinkType;
import online.graphica.gantt.core.PlannerException;

/** То, что браузер присылает серверу. */
final class Requests {
    private Requests() {
    }

    record ProjectData(String name, String description, Boolean workdaysOnly, String color, String icon,
                       Long coverAssetId, Map<String, Crop> coverCrops, Boolean removeCover) {
    }

    record NewTask(String name, LocalDate start, LocalDate end, Integer duration, Integer afterId, Integer parentId,
                   String color, String description, Long coverAssetId, Map<String, Crop> coverCrops,
                   List<String> urls, Link link, Integer lag) {
    }

    record TaskData(String name, String description, String color, Long coverAssetId,
                    Map<String, Crop> coverCrops, List<String> urls, Boolean removeCover) {
    }

    record Links(LinkType type, List<Integer> predecessors, LocalDate date, Integer lag) {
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

    /** beforeId = null ставит задачу последней в своём уровне. */
    record MoveTask(Integer beforeId) {
    }

    record AssetUpload(String fileName, String contentType, Long size, String kind) {
    }

    static <T> T require(T value) {
        if (value == null) {
            throw new PlannerException("В запросе не хватает данных");
        }
        return value;
    }
}
