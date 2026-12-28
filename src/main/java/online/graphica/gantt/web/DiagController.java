package online.graphica.gantt.web;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Временная диагностика: показывает, поднялся ли DataSource и что видит приложение.
 * Секреты не выводятся, только имя пользователя и хост из URL.
 * Удалить после настройки постоянного хранилища.
 */
@RestController
@RequestMapping("/api/diag")
class DiagController {

    @GetMapping
    Map<String, Object> diag(DataSource dataSource) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("storage", System.getenv("APP_STORAGE"));
        body.put("dbUrl", System.getenv("SUPABASE_DB_URL"));
        body.put("dbUser", System.getenv("SUPABASE_DB_USER"));
        body.put("dbPasswordSet", System.getenv("SUPABASE_DB_PASSWORD") != null
                && !System.getenv("SUPABASE_DB_PASSWORD").isBlank());
        body.put("supabaseUrlSet", System.getenv("SUPABASE_URL") != null
                && !System.getenv("SUPABASE_URL").isBlank());
        body.put("serviceKeySet", System.getenv("SUPABASE_SERVICE_ROLE_KEY") != null
                && !System.getenv("SUPABASE_SERVICE_ROLE_KEY").isBlank());
        body.put("bucket", System.getenv("SUPABASE_STORAGE_BUCKET"));
        try (java.sql.Connection c = dataSource.getConnection()) {
            body.put("db", "ok " + c.getMetaData().getDatabaseProductVersion());
        } catch (Exception e) {
            body.put("db", "fail " + e.getClass().getName() + " " + e.getMessage());
        }
        return body;
    }
}
