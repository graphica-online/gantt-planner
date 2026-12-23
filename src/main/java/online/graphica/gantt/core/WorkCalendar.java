package online.graphica.gantt.core;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Календарь России. Все расчёты с датами собраны здесь.
 * Если workdaysOnly = false, считаются все дни подряд.
 */
public class WorkCalendar {
    /* Нерабочие праздничные дни и переносы. Для 2026 и 2027 — по постановлениям Правительства РФ. */
    private static final Map<Integer, Set<MonthDay>> HOLIDAYS = new HashMap<>();
    /* Для остальных лет — только праздники из статьи 112 ТК РФ, без переносов. */
    private static final Set<MonthDay> BASE = parse(
            "01-01 01-02 01-03 01-04 01-05 01-06 01-07 01-08 02-23 03-08 05-01 05-09 06-12 11-04");
    /* Суббота, ставшая рабочей из-за переноса. */
    private static final Set<LocalDate> WORKING_SATURDAYS = Set.of(LocalDate.of(2027, 2, 20));

    static {
        HOLIDAYS.put(2026, parse("01-01 01-02 01-03 01-04 01-05 01-06 01-07 01-08 01-09 "
                + "02-23 03-08 03-09 05-01 05-09 05-11 06-12 11-04 12-31"));
        HOLIDAYS.put(2027, parse("01-01 01-02 01-03 01-04 01-05 01-06 01-07 01-08 02-22 02-23 "
                + "03-08 05-01 05-03 05-09 05-10 06-12 06-14 11-04 11-05 12-31"));
    }

    private static Set<MonthDay> parse(String list) {
        Set<MonthDay> days = new HashSet<>();
        for (String text : list.split(" ")) {
            days.add(MonthDay.parse("--" + text));
        }
        return days;
    }

    public boolean isHoliday(LocalDate date) {
        return HOLIDAYS.getOrDefault(date.getYear(), BASE).contains(MonthDay.from(date));
    }

    public boolean isDayOff(LocalDate date) {
        boolean weekend = (date.getDayOfWeek() == DayOfWeek.SATURDAY
                || date.getDayOfWeek() == DayOfWeek.SUNDAY) && !WORKING_SATURDAYS.contains(date);
        return weekend || isHoliday(date);
    }

    /** Праздники для показа в интерфейсе: их не нужно дублировать в JavaScript. */
    public List<LocalDate> holidays(int year) {
        if (year < 2000 || year > 2100) {
            throw new PlannerException("Год должен быть между 2000 и 2100");
        }
        List<LocalDate> result = new ArrayList<>();
        for (LocalDate date = LocalDate.of(year, 1, 1); date.getYear() == year; date = date.plusDays(1)) {
            if (isHoliday(date)) {
                result.add(date);
            }
        }
        return result;
    }

    public List<LocalDate> workingSaturdays() {
        return new ArrayList<>(WORKING_SATURDAYS);
    }

    /** Сама дата, если она рабочая, иначе ближайшая рабочая после неё. */
    public LocalDate firstWorkday(LocalDate date, boolean workdaysOnly) {
        while (workdaysOnly && isDayOff(date)) {
            date = date.plusDays(1);
        }
        return date;
    }

    /** Сдвиг на days дней вперёд (или назад, если число отрицательное). */
    public LocalDate shift(LocalDate from, int days, boolean workdaysOnly) {
        if (!workdaysOnly) {
            return from.plusDays(days);
        }
        LocalDate date = firstWorkday(from, true);
        int step = days > 0 ? 1 : -1;
        for (int left = Math.abs(days); left > 0; ) {
            date = date.plusDays(step);
            if (!isDayOff(date)) {
                left--;
            }
        }
        return date;
    }

    /** Обратное действие к shift: на сколько дней дата to отстоит от from. */
    public int distance(LocalDate from, LocalDate to, boolean workdaysOnly) {
        if (!workdaysOnly) {
            return (int) ChronoUnit.DAYS.between(from, to);
        }
        LocalDate a = firstWorkday(from, true);
        LocalDate b = firstWorkday(to, true);
        LocalDate later = a.isAfter(b) ? a : b;
        int count = 0;
        for (LocalDate d = a.isAfter(b) ? b : a; d.isBefore(later); d = d.plusDays(1)) {
            if (!isDayOff(d.plusDays(1))) {
                count++;
            }
        }
        return b.isBefore(a) ? -count : count;
    }

    /** Дата окончания: задача на 1 день заканчивается в день начала. */
    public LocalDate endDate(LocalDate start, int duration, boolean workdaysOnly) {
        return shift(start, duration - 1, workdaysOnly);
    }

    /** Длительность по двум датам, не меньше 1. */
    public int duration(LocalDate start, LocalDate end, boolean workdaysOnly) {
        int count = 0;
        for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
            if (!workdaysOnly || !isDayOff(d)) {
                count++;
            }
        }
        return Math.max(1, count);
    }
}
