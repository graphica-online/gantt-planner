package online.graphica.gantt.core;

/** Связь замкнула бы задачи в круг: A ждёт B, а B ждёт A. */
public class CycleException extends PlannerException {
    public CycleException() {
        super("Получится замкнутый круг");
    }
}
