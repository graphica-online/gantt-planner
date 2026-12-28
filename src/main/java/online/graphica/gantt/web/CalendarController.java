package online.graphica.gantt.web;

import online.graphica.gantt.core.WorkCalendar;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Календарь отдаёт Java: интерфейсу не нужно поддерживать вторую копию праздников. */
@RestController
@RequestMapping("/api/calendar")
class CalendarController {
    @GetMapping
    Views.CalendarView calendar(@RequestParam int year) {
        WorkCalendar calendar = new WorkCalendar();
        return new Views.CalendarView(calendar.holidays(year), calendar.workingSaturdays());
    }
}
