package online.graphica.gantt.web;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import org.junit.jupiter.api.Test;

/**
 * Временная диагностика: проверяет подключение к Supabase на сборочной машине.
 * Удалить после настройки постоянного хранилища.
 */
class SupabaseProbeTest {
    @Test
    void probe() throws Exception {
        String url = System.getenv("SUPABASE_DB_URL");
        String user = System.getenv("SUPABASE_DB_USER");
        String pass = System.getenv("SUPABASE_DB_PASSWORD");
        if (url == null || url.isBlank()) {
            System.out.println("PROBE skipped: SUPABASE_DB_URL is empty");
            return;
        }
        System.out.println("PROBE start url=" + url + " user=" + user
                + " passLen=" + (pass == null ? -1 : pass.length()));
        try (Connection c = DriverManager.getConnection(url, user, pass)) {
            System.out.println("PROBE ok product=" + c.getMetaData().getDatabaseProductVersion());
        } catch (SQLException e) {
            System.out.println("PROBE fail " + e.getClass().getName() + " sqlState=" + e.getSQLState()
                    + " message=" + e.getMessage());
            throw e;
        }
    }
}
