package online.graphica.gantt.core;

import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Проверки ядра. */
class CoreTest {
    private static LocalDate d(String text) {
        return LocalDate.parse(text);
    }

    private static void check(String name, boolean condition) {
        assertTrue(condition, name);
    }

    private static boolean refused(Runnable action) {
        try {
            action.run();
            return false;
        } catch (PlannerException e) {
            return true;
        }
    }

    @Test
    void calendar() {
        WorkCalendar c = new WorkCalendar();
        check("31.12.2026 выходной", c.isDayOff(d("2026-12-31")));
        check("рабочая суббота", !c.isDayOff(d("2027-02-20")));
        check("обычная суббота", c.isDayOff(d("2027-02-27")));
        check("через каникулы", c.endDate(d("2026-12-30"), 2, true).equals(d("2027-01-11")));
        check("календарные дни", c.endDate(d("2026-12-30"), 2, false).equals(d("2026-12-31")));
        check("сдвиг назад", c.shift(d("2027-01-11"), -1, true).equals(d("2026-12-30")));
        check("расстояние", c.distance(d("2026-12-30"), d("2027-01-11"), true) == 1);
    }

    @Test
    void links() {
        Project p = new Project("Связи");
        int a = p.addTask("A", d("2026-12-01"), 3).getId();
        int b = p.addTask("B", d("2026-12-01"), 2).getId();
        int c = p.addTask("C", d("2026-12-01"), 5).getId();
        p.linkAfter(b, a);
        p.linkParallel(c, b);
        check("после", p.task(b).getStart().equals(d("2026-12-04")));
        check("параллельно", p.task(c).getStart().equals(p.task(b).getStart()));
        p.setDuration(a, 10);
        check("цепочка сдвинулась", p.task(c).getStart().equals(d("2026-12-11")));
        check("круг A после C", refused(() -> p.linkAfter(a, c)));
        check("сама с собой", refused(() -> p.linkAfter(a, a)));
        check("после отказа связей нет", p.task(a).getPredecessors().isEmpty());
        p.unlink(b, a);
        check("отвязанная стоит на месте", p.task(b).getStart().equals(d("2026-12-11")));
        check("пустое название", refused(() -> p.addTask(" ", d("2026-12-01"), 1)));
        check("длительность 0", refused(() -> p.setDuration(a, 0)));
    }

    @Test
    void manualDates() {
        Project p = new Project("Даты");
        int a = p.addTask("A", d("2026-12-01"), 3).getId();
        int b = p.addTask("B", d("2026-12-01"), 2).getId();
        p.linkAfter(b, a);
        check("принято", p.setStartDate(b, d("2026-12-10")));
        check("отступ", p.task(b).getLag() == 6);
        p.setDuration(a, 5);
        check("отступ сохранился", p.task(b).getStart().equals(d("2026-12-12")));
        check("слишком рано", !p.setStartDate(b, d("2026-11-01")));
        check("прижата к A", p.task(b).getStart().equals(d("2026-12-06")));
        p.setEndDate(b, d("2026-12-15"));
        check("длительность по датам", p.task(b).getDuration() == 10);
    }

    @Test
    void stages() {
        Project p = new Project("Этапы");
        int stage = p.addTask("Этап", d("2026-12-01"), 1).getId();
        int a = p.addTask("A", d("2026-12-01"), 2).getId();
        int b = p.addTask("B", d("2026-12-05"), 6).getId();
        p.moveToStage(a, stage);
        p.moveToStage(b, stage);
        check("начало этапа", p.task(stage).getStart().equals(d("2026-12-01")));
        check("конец этапа", p.task(stage).getEnd().equals(d("2026-12-10")));
        p.setDone(a, true);
        check("готовность этапа", p.task(stage).getProgress() == 25);
        p.setDone(a, false);
        check("процент вернулся", p.task(a).getProgress() == 0);
        check("даты этапа не меняются", refused(() -> p.setDuration(stage, 5)));
        check("этап не связывают", refused(() -> p.linkAfter(stage, a)));
        check("подзадача после своего этапа", refused(() -> p.linkAfter(a, stage)));
        check("второй уровень", refused(() -> p.moveToStage(stage, a)));
        check("нумерация", p.numbered().keySet().toString().equals("[1, 1.1, 1.2]"));
    }

    @Test
    void removal() {
        Project p = new Project("Удаление");
        int stage = p.addTask("Этап", d("2026-12-01"), 1).getId();
        int a = p.addTask("A", d("2026-12-01"), 2).getId();
        int after = p.addTask("После этапа", d("2026-12-01"), 1).getId();
        p.moveToStage(a, stage);
        p.linkAfter(after, stage);
        p.removeTask(stage);
        check("подзадачи удалены", p.getTasks().size() == 1);
        check("зависимая осталась на дате", p.task(after).getStart().equals(d("2026-12-03")));
        check("связь убрана", p.task(after).getLinkType() == LinkType.DATE);
    }

    @Test
    void copyAndOrder() {
        Project p = new Project("Исходный");
        p.setDescription("Описание проекта");
        p.setColor("#FF0000");
        int a = p.addTask("A", d("2026-12-01"), 3).getId();
        int b = p.addTask("B", d("2026-12-01"), 2).getId();
        p.linkAfter(b, a);
        p.task(a).setDescription("Описание задачи");
        p.task(a).setUrls(List.of("https://example.com"));
        p.task(a).setColor("#00FF00");
        int c = p.addTask("C", d("2026-12-02"), 1, a, null).getId();
        check("порядок после A", p.numbered().keySet().toString().equals("[1, 2, 3]"));
        Project copy = p.copy();
        check("копия названия", copy.getName().equals("Исходный"));
        check("копия описания", copy.getDescription().equals("Описание проекта"));
        check("копия цвета", copy.getColor().equals("#FF0000"));
        check("копия ссылок", copy.task(a).getUrls().equals(List.of("https://example.com")));
        check("копия связей", copy.task(b).getPredecessors().contains(a));
        check("копия не меняет исходник", p.getTasks().size() == 3 && c == 3);
    }

    /* Много случайных действий: ядро должно либо выполнить, либо отказать, но не сломаться. */
    @Test
    void randomActions() {
        LocalDate base = d("2026-12-23");
        for (int seed = 0; seed < 300; seed++) {
            Random r = new Random(seed);
            Project p = new Project("Случайный " + seed);
            for (int step = 0; step < 300; step++) {
                act(p, r, base);
                for (Task t : p.getTasks()) {
                    assertFalse(t.getEnd().isBefore(t.getStart()), "неверные даты, seed " + seed);
                }
            }
        }
    }

    @Test
    void farDatesAreRefused() {
        Project p = new Project("Границы");
        int a = p.addTask("A", d("2026-12-01"), 3).getId();
        check("конец в далёком будущем", refused(() -> p.setEndDate(a, d("+999999-01-01"))));
        check("начало в далёком прошлом", refused(() -> p.setStartDate(a, d("1000-01-01"))));
    }

    @Test
    void moveTaskOrder() {
        Project p = new Project("Порядок");
        int a = p.addTask("A", d("2026-12-01"), 2).getId();
        int b = p.addTask("B", d("2026-12-03"), 2).getId();
        int c = p.addTask("C", d("2026-12-05"), 2).getId();
        check("порядок по умолчанию", ids(p).equals(List.of(a, b, c)));

        p.moveTask(c, a);
        check("в начало", ids(p).equals(List.of(c, a, b)));

        p.moveTask(a, null);
        check("в конец", ids(p).equals(List.of(c, b, a)));

        int stage = p.addTask("Этап", d("2026-12-01"), 2).getId();
        int sub = p.addTask("Подзадача", d("2026-12-01"), 1).getId();
        p.moveToStage(sub, stage);
        check("чужой уровень запрещён", refused(() -> p.moveTask(sub, a)));
        check("подзадача осталась в этапе", p.task(sub).getParentId() == stage);
    }

    private static List<Integer> ids(Project p) {
        return p.getTasks().stream().map(Task::getId).toList();
    }

    private static void act(Project p, Random r, LocalDate base) {
        List<Task> list = p.getTasks();
        if (list.size() < 3) {
            p.addTask("T", base, 1 + r.nextInt(5));
            return;
        }
        int a = list.get(r.nextInt(list.size())).getId();
        int b = list.get(r.nextInt(list.size())).getId();
        try {
            switch (r.nextInt(12)) {
                case 0: p.linkAfter(a, b); break;
                case 1: p.linkParallel(a, b); break;
                case 2: p.moveToStage(a, b); break;
                case 3: p.removeFromStage(a); break;
                case 4: p.unlink(a, b); break;
                case 5: p.setStartDate(a, base.plusDays(r.nextInt(30) - 15)); break;
                case 6: p.setDuration(a, 1 + r.nextInt(10)); break;
                case 7: p.setEndDate(a, base.plusDays(r.nextInt(30))); break;
                case 8: p.setDone(a, r.nextBoolean()); break;
                case 9: p.removeTask(a); break;
                case 10: p.setWorkdaysOnly(r.nextBoolean()); break;
                default: if (list.size() < 12) p.addTask("T", base, 1 + r.nextInt(5));
            }
        } catch (CycleException e) {
            // ожидаемый отказ
        } catch (PlannerException e) {
            // ожидаемый отказ
        }
    }
}
