package online.graphica.gantt.web;

import online.graphica.gantt.core.PlannerException;

/** Проекта нет или он принадлежит другому посетителю. */
class ProjectNotFoundException extends PlannerException {
    ProjectNotFoundException() {
        super("Проект не найден");
    }
}
