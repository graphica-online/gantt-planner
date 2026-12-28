package online.graphica.gantt.web;

import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import online.graphica.gantt.core.PlannerException;

/** DataSource создаётся только при явном выборе постоянного хранилища. */
@Configuration
@ConditionalOnProperty(name = "app.storage", havingValue = "supabase")
class SupabaseDataSourceConfiguration {
    @Bean
    DataSource dataSource(@Value("${spring.datasource.url:}") String url,
                          @Value("${spring.datasource.username:}") String username,
                          @Value("${spring.datasource.password:}") String password) {
        if (url == null || url.isBlank()) {
            throw new PlannerException("Для Supabase нужен SUPABASE_DB_URL");
        }
        HikariDataSource source = new HikariDataSource();
        source.setPoolName("gantt-supabase");
        source.setJdbcUrl(url);
        source.setUsername(username);
        source.setPassword(password);
        source.setMaximumPoolSize(3);
        source.setConnectionTimeout(10_000);
        // Ленивая инициализация: приложение стартует, даже если база недоступна.
        // Ошибка подключения всплывёт при первом запросе и будет видна в логах/диагностике.
        source.setInitializationFailTimeout(-1);
        return source;
    }

    @Bean
    PlatformTransactionManager transactionManager(DataSource source) {
        return new DataSourceTransactionManager(source);
    }

    @Bean
    TransactionTemplate transactionTemplate(PlatformTransactionManager manager) {
        return new TransactionTemplate(manager);
    }
}
