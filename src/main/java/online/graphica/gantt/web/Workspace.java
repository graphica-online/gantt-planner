package online.graphica.gantt.web;

import java.util.LinkedHashMap;
import java.util.Map;
import online.graphica.gantt.core.Project;

/** Всё, что принадлежит одному посетителю. */
class Workspace {
    final Map<Integer, Project> projects = new LinkedHashMap<>();
    int nextId = 1;
}
