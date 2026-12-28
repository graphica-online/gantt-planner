package online.graphica.gantt.web;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.context.ApplicationContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Временная диагностика: показывает, поднялся ли DataSource и что видит приложение.
 * Секреты не выводятся, только имя пользователя и факт ошибки.
 * Удалить после настройки постоянного хранилища.
 */
@RestController
@RequestMapping("/api/diag")
class DiagController {
    private final ApplicationContext context;

    DiagController(ApplicationContext context) {
        this.context = context;
    }

    @GetMapping
    Map<String, Object> diag() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("storage", System.getenv("APP_STORAGE"));
        body.put("dbUrl", System.getenv("SUPABASE_DB_URL"));
        body.put("dbUser", System.getenv("SUPABASE_DB_USER"));
        body.put("dbPasswordSet", notBlank(System.getenv("SUPABASE_DB_PASSWORD")));
        body.put("supabaseUrlSet", notBlank(System.getenv("SUPABASE_URL")));
        body.put("serviceKeySet", notBlank(System.getenv("SUPABASE_SERVICE_ROLE_KEY")));
        body.put("bucket", System.getenv("SUPABASE_STORAGE_BUCKET"));
        try {
            DataSource dataSource = context.getBean(DataSource.class);
            try (java.sql.Connection c = dataSource.getConnection()) {
                body.put("db", "ok " + c.getMetaData().getDatabaseProductVersion());
            }
        } catch (Exception e) {
            body.put("db", "fail " + e.getClass().getName() + " " + e.getMessage());
        }
        return body;
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
