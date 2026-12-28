package online.graphica.gantt.web;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Временная диагностика: проверяет, какие строки подключения к Supabase работают.
 * Удалить после настройки постоянного хранилища.
 */
class SupabaseProbeTest {
    @Test
    void probe() {
        String url = System.getenv("SUPABASE_DB_URL");
        String user = System.getenv("SUPABASE_DB_USER");
        String pass = System.getenv("SUPABASE_DB_PASSWORD");
        List<String> results = new ArrayList<>();

        if (url == null || url.isBlank()) {
            results.add("SUPABASE_DB_URL is empty");
        } else {
            results.add("SUPABASE_DB_URL=" + url + " user=" + user
                    + " passLen=" + (pass == null ? -1 : pass.length()));
            results.add("probe: " + attempt(url, user, pass));
        }

        if (url != null && url.startsWith("jdbc:postgresql://")) {
            String base = url.substring("jdbc:".length());
            if (base.startsWith("postgresql://")) {
                int cut = base.indexOf('?');
                if (cut > 0) {
                    base = base.substring(0, cut);
                }
                String session = base.replace(":6543/", ":5432/");
                results.add("probe session 5432: " + attempt(session, user, pass));
            }
        }

        for (String line : results) {
            System.out.println("PROBE " + line);
        }
    }

    private static String attempt(String url, String user, String pass) {
        if (url == null || url.isBlank()) {
            return "skipped (empty url)";
        }
        try (Connection connection = DriverManager.getConnection(url, user, pass)) {
            return "ok " + connection.getMetaData().getDatabaseProductVersion();
        } catch (SQLException e) {
            return "fail " + e.getClass().getName() + " sqlState=" + e.getSQLState()
                    + " message=" + e.getMessage();
        } catch (RuntimeException e) {
            return "fail " + e.getClass().getName() + " message=" + e.getMessage();
        }
    }
}
