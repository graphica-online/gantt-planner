package online.graphica.gantt.web;

import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.output.MigrateResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Миграции Flyway для постоянного хранилища.
 * Применяются один раз при первом обращении к базе, а не при старте:
 * так приложение поднимается, даже если база временно недоступна.
 */
@Component
@ConditionalOnProperty(name = "app.storage", havingValue = "supabase")
class SupabaseMigrations {
    private static final Logger log = LoggerFactory.getLogger(SupabaseMigrations.class);
    private final DataSource dataSource;
    private volatile boolean applied;

    SupabaseMigrations(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    /** Применяет миграции при первом вызове. Потокобезопасно и ровно один раз. */
    synchronized void migrate() {
        if (applied) {
            return;
        }
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .load();
        MigrateResult result = flyway.migrate();
        applied = true;
        log.info("Миграции Supabase применены: версия {}, применено {} скриптов",
                result.targetSchemaVersion, result.migrationsExecuted);
    }
}
