package online.graphica.gantt;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;

/** Точка входа: запускает веб-сервер. */
@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)
public class GanttPlannerApplication {
    public static void main(String[] args) {
        SpringApplication.run(GanttPlannerApplication.class, args);
    }
}
