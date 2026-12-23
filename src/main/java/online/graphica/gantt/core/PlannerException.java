package online.graphica.gantt.core;

/** Действие нарушает правила планировщика. Текст можно показывать пользователю. */
public class PlannerException extends RuntimeException {
    public PlannerException(String message) {
        super(message);
    }
}
