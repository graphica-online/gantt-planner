package online.graphica.gantt;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Точка входа: запускает веб-сервер. */
@SpringBootApplication
public class GanttPlannerApplication {
    public static void main(String[] args) {
        SpringApplication.run(GanttPlannerApplication.class, args);
    }
}
