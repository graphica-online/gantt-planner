package online.graphica.gantt.web;

import tools.jackson.databind.json.JsonMapper;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import online.graphica.gantt.core.Crop;
import online.graphica.gantt.core.LinkType;
import online.graphica.gantt.core.PlannerException;
import online.graphica.gantt.core.Project;
import org.postgresql.util.PGobject;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Postgres-хранилище: нормализованные таблицы плюс JSON-снимки для undo/redo. */
@Component
@ConditionalOnProperty(name = "app.storage", havingValue = "supabase")
class JdbcWorkspaceRepository extends WorkspaceStore implements AssetStore {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final WorkspaceCodec codec;
    private final AssetService assetService;
    private final JsonMapper mapper;
    private final SupabaseMigrations migrations;

    JdbcWorkspaceRepository(JdbcTemplate jdbc, TransactionTemplate transactions, WorkspaceCodec codec,
                            AssetService assetService, JsonMapper mapper, SupabaseMigrations migrations) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.codec = codec;
        this.assetService = assetService;
        this.mapper = mapper;
        this.migrations = migrations;
    }

    /** Применяет миграции при первом обращении к базе. */
    private void ensureMigrated() {
        migrations.migrate();
    }

    @Override Workspace find(String key) {
        checkKey(key);
        ensureMigrated();
        Long owner = findOwner(key);
        return owner == null ? new Workspace() : load(owner);
    }

    @Override Workspace findOrCreate(String key) {
        checkKey(key);
        ensureMigrated();
        return transactions.execute(status -> {
            Long owner = findOwner(key);
            if (owner == null) {
                owner = createOwner(key);
            }
            return load(owner);
        });
    }

    @Override void save(String key, Workspace workspace) {
        checkKey(key);
        ensureMigrated();
        transactions.executeWithoutResult(status -> {
            Long owner = findOwner(key);
            if (owner == null) {
                owner = createOwner(key);
            }
            Map<String, Object> row = jdbc.queryForMap(
                    "select current_revision, next_project_id from owners where id = ? for update", owner);
            long current = number(row.get("current_revision")).longValue();
            if (current != workspace.revision()) {
                throw new PlannerException("Проект изменился в другом окне. Обновите страницу");
            }
            String snapshot = codec.toJson(workspace);
            List<String> old = jdbc.query("select snapshot::text from workspace_history where owner_id = ? and revision = ?",
                    (rs, n) -> rs.getString(1), owner, current);
            if (!old.isEmpty() && snapshot.equals(codec.toJson(codec.fromJson(old.get(0))))) {
                Long later = jdbc.queryForObject("select count(*) from workspace_history where owner_id = ? and revision > ?",
                        Long.class, owner, current);
                workspace.historyFlags(current > 0, later != null && later > 0);
                return;
            }
            writeProjects(owner, workspace);
            long next = current + 1;
            jdbc.update("delete from workspace_history where owner_id = ? and revision > ?", owner, current);
            jdbc.update("insert into workspace_history(owner_id, revision, snapshot) values (?, ?, ?)",
                    owner, next, rawJson(snapshot));
            jdbc.update("update owners set current_revision = ?, next_project_id = ? where id = ?",
                    next, workspace.nextId(), owner);
            workspace.revision(next);
            workspace.historyFlags(true, false);
        });
    }

    @Override Workspace undo(String key) {
        return travel(key, -1);
    }

    @Override Workspace redo(String key) {
        return travel(key, 1);
    }

    private Workspace travel(String key, int direction) {
        checkKey(key);
        ensureMigrated();
        return transactions.execute(status -> {
            Long owner = findOwner(key);
            if (owner == null) {
                throw new PlannerException(direction < 0 ? "Отменять нечего" : "Повторять нечего");
            }
            long current = jdbc.queryForObject("select current_revision from owners where id = ? for update",
                    Long.class, owner);
            long target = current + direction;
            List<String> snapshots = jdbc.query("select snapshot::text from workspace_history where owner_id = ? and revision = ?",
                    (rs, n) -> rs.getString(1), owner, target);
            if (snapshots.isEmpty()) {
                throw new PlannerException(direction < 0 ? "Отменять нечего" : "Повторять нечего");
            }
            Workspace restored = codec.fromJson(snapshots.get(0));
            writeProjects(owner, restored);
            jdbc.update("update owners set current_revision = ?, next_project_id = ? where id = ?",
                    target, restored.nextId(), owner);
            restored.revision(target);
            Long later = jdbc.queryForObject("select count(*) from workspace_history where owner_id = ? and revision > ?",
                    Long.class, owner, target);
            restored.historyFlags(target > 0, later != null && later > 0);
            attachCoverUrls(owner, restored.projects());
            return restored;
        });
    }

    @Override boolean persistent() { return true; }

    @Override public AssetRecord createAsset(String ownerKey, String objectPath, String mimeType,
                                              long size, String kind) {
        checkKey(ownerKey);
        ensureMigrated();
        return transactions.execute(status -> {
            Long owner = findOwner(ownerKey);
            if (owner == null) {
                owner = createOwner(ownerKey);
            }
            Long id = jdbc.queryForObject("insert into assets(owner_id, object_path, kind, mime_type, size_bytes) "
                    + "values (?, ?, ?, ?, ?) returning id", Long.class, owner, objectPath, kind, mimeType, size);
            return new AssetRecord(id, owner, objectPath, mimeType, size, kind);
        });
    }

    @Override public AssetRecord findAsset(String ownerKey, long id) {
        checkKey(ownerKey);
        ensureMigrated();
        Long owner = findOwner(ownerKey);
        if (owner == null) {
            return null;
        }
        List<AssetRecord> rows = assetRows("where a.owner_id = ? and a.id = ? and a.deleted_at is null", owner, id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override public List<AssetRecord> assetsForOwner(String ownerKey) {
        checkKey(ownerKey);
        ensureMigrated();
        Long owner = findOwner(ownerKey);
        return owner == null ? List.of() : assetRows("where a.owner_id = ? and a.deleted_at is null", owner);
    }

    private Workspace load(Long owner) {
        Map<String, Object> ownerRow = jdbc.queryForMap(
                "select next_project_id, current_revision from owners where id = ?", owner);
        Workspace workspace = new Workspace();
        workspace.nextId(number(ownerRow.get("next_project_id")).intValue());
        long revision = number(ownerRow.get("current_revision")).longValue();
        workspace.revision(revision);
        Map<Integer, Project> projects = new LinkedHashMap<>();
        jdbc.query("select * from projects where owner_id = ? order by position, id", (RowCallbackHandler) rs -> {
            Project project = new Project(rs.getString("name"));
            project.setDescription(rs.getString("description"));
            project.setWorkdaysOnly(rs.getBoolean("workdays_only"));
            project.setColor(rs.getString("color"));
            project.setIcon(rs.getString("icon"));
            project.setCoverAssetId(nullableLong(rs, "cover_asset_id"));
            project.setCoverCrops(readCrops(rs.getString("cover_crops")));
            project.setNextId(rs.getInt("next_task_id"));
            projects.put((int) rs.getLong("id"), project);
        }, owner);
        jdbc.query("select t.* from tasks t join projects p on p.id = t.project_id "
                + "where p.owner_id = ? order by t.project_id, t.position, t.task_id", (RowCallbackHandler) rs -> {
            Project project = projects.get((int) rs.getLong("project_id"));
            project.restoreTask(rs.getInt("task_id"), rs.getString("name"), rs.getDate("chosen_start").toLocalDate(),
                    rs.getInt("duration"), rs.getInt("progress"), rs.getInt("progress_before_done"),
                    LinkType.valueOf(rs.getString("link_type")), rs.getInt("lag"),
                    nullableLong(rs, "parent_task_id") == null ? null : nullableLong(rs, "parent_task_id").intValue(),
                    rs.getString("description"), rs.getString("color"), nullableLong(rs, "cover_asset_id"),
                    readCrops(rs.getString("cover_crops")), List.of());
        }, owner);
        jdbc.query("select d.project_id, d.task_id, d.predecessor_id from task_dependencies d "
                + "join projects p on p.id = d.project_id where p.owner_id = ? order by d.project_id, d.task_id, d.position",
                (RowCallbackHandler) rs -> projects.get((int) rs.getLong("project_id")).restoreDependency(
                        rs.getInt("task_id"), rs.getInt("predecessor_id")), owner);
        jdbc.query("select u.project_id, u.task_id, u.url from task_urls u "
                + "join projects p on p.id = u.project_id where p.owner_id = ? order by u.project_id, u.task_id, u.position",
                (RowCallbackHandler) rs -> projects.get((int) rs.getLong("project_id")).restoreUrl(rs.getInt("task_id"), rs.getString("url")), owner);
        projects.forEach((id, project) -> {
            project.finishRestore();
            workspace.projects().put(id, project);
        });
        Long later = jdbc.queryForObject("select count(*) from workspace_history where owner_id = ? and revision > ?",
                Long.class, owner, revision);
        workspace.historyFlags(revision > 0, later != null && later > 0);
        attachCoverUrls(owner, projects);
        return workspace;
    }

    private void attachCoverUrls(Long owner, Map<Integer, Project> projects) {
        if (!assetService.enabled()) {
            return;
        }
        Map<Long, AssetRecord> assets = new HashMap<>();
        for (AssetRecord asset : assetRows("where a.owner_id = ? and a.deleted_at is null", owner)) {
            assets.put(asset.id(), asset);
        }
        for (Project project : projects.values()) {
            project.setCoverUrl(safeSignedUrl(assets.get(project.getCoverAssetId())));
            for (var task : project.getTasks()) {
                task.setCoverUrl(safeSignedUrl(assets.get(task.getCoverAssetId())));
            }
        }
    }

    private String safeSignedUrl(AssetRecord asset) {
        if (asset == null) {
            return null;
        }
        try {
            return assetService.signedUrl(asset);
        } catch (PlannerException ignored) {
            return null;
        }
    }

    private void writeProjects(Long owner, Workspace workspace) {
        jdbc.update("delete from projects where owner_id = ?", owner);
        // Собираем строки и отправляем пакетами: один round-trip на тип таблицы
        // вместо отдельного запроса на каждую строку.
        List<Object[]> projectRows = new ArrayList<>();
        List<Object[]> taskRows = new ArrayList<>();
        List<Object[]> dependencyRows = new ArrayList<>();
        List<Object[]> urlRows = new ArrayList<>();
        List<Object[]> parentRows = new ArrayList<>();
        int projectPosition = 0;
        for (var entry : workspace.projects().entrySet()) {
            int projectId = entry.getKey();
            Project project = entry.getValue();
            projectRows.add(new Object[]{projectId, owner, projectPosition++, project.getName(), project.getDescription(),
                    project.isWorkdaysOnly(), project.getColor(), project.getIcon(), project.getCoverAssetId(),
                    json(project.getCoverCrops()), project.getNextId()});
            int taskPosition = 0;
            for (var task : project.getTasks()) {
                taskRows.add(new Object[]{projectId, task.getId(), taskPosition++, task.getName(), task.getChosenStart(),
                        task.getDuration(), task.getProgress(), task.getProgressBeforeDone(), task.getLinkType().name(),
                        task.getLag(), null, task.getColor(), task.getDescription(), task.getCoverAssetId(),
                        json(task.getCoverCrops()), task.getStart(), task.getEnd()});
                int linkPosition = 0;
                for (Integer predecessor : task.getPredecessors()) {
                    dependencyRows.add(new Object[]{projectId, task.getId(), predecessor, linkPosition++});
                }
                int urlPosition = 0;
                for (String url : task.getUrls()) {
                    urlRows.add(new Object[]{projectId, task.getId(), urlPosition++, url});
                }
                if (task.getParentId() != null) {
                    parentRows.add(new Object[]{task.getParentId(), projectId, task.getId()});
                }
            }
        }
        if (!projectRows.isEmpty()) {
            jdbc.batchUpdate("insert into projects(id, owner_id, position, name, description, workdays_only, color, icon, "
                    + "cover_asset_id, cover_crops, next_task_id) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", projectRows);
        }
        if (!taskRows.isEmpty()) {
            jdbc.batchUpdate("insert into tasks(project_id, task_id, position, name, chosen_start, duration, progress, "
                    + "progress_before_done, link_type, lag, parent_task_id, color, description, cover_asset_id, "
                    + "cover_crops, start_date, end_date) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", taskRows);
        }
        if (!dependencyRows.isEmpty()) {
            jdbc.batchUpdate("insert into task_dependencies(project_id, task_id, predecessor_id, position) values (?, ?, ?, ?)",
                    dependencyRows);
        }
        if (!urlRows.isEmpty()) {
            jdbc.batchUpdate("insert into task_urls(project_id, task_id, position, url) values (?, ?, ?, ?)", urlRows);
        }
        if (!parentRows.isEmpty()) {
            jdbc.batchUpdate("update tasks set parent_task_id = ? where project_id = ? and task_id = ?", parentRows);
        }
    }

    private Long findOwner(String key) {
        List<Long> rows = jdbc.query("select id from owners where key_hash = ?", (rs, n) -> rs.getLong(1), hash(key));
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Long createOwner(String key) {
        Long owner = jdbc.queryForObject("insert into owners(key_hash, next_project_id, current_revision) "
                + "values (?, 1, 0) returning id", Long.class, hash(key));
        jdbc.update("insert into workspace_history(owner_id, revision, snapshot) values (?, 0, ?)",
                owner, rawJson(codec.emptyJson()));
        return owner;
    }

    private List<AssetRecord> assetRows(String where, Object... args) {
        return jdbc.query("select a.id, a.owner_id, a.object_path, a.mime_type, a.size_bytes, a.kind "
                + "from assets a " + where, (rs, n) -> new AssetRecord(rs.getLong("id"), rs.getLong("owner_id"),
                rs.getString("object_path"), rs.getString("mime_type"), rs.getLong("size_bytes"), rs.getString("kind")), args);
    }

    private PGobject json(Object value) {
        try {
            PGobject object = new PGobject();
            object.setType("jsonb");
            object.setValue(mapper.writeValueAsString(value));
            return object;
        } catch (SQLException e) {
            throw new PlannerException("Не удалось подготовить данные для Postgres");
        }
    }

    private PGobject rawJson(String value) {
        try {
            PGobject object = new PGobject();
            object.setType("jsonb");
            object.setValue(value);
            return object;
        } catch (SQLException e) {
            throw new PlannerException("Не удалось подготовить историю проекта");
        }
    }

    private Map<String, Crop> readCrops(String json) {
        if (json == null || json.isBlank()) {
            return Crop.defaults();
        }
        try {
            return mapper.readValue(json, mapper.getTypeFactory().constructMapType(LinkedHashMap.class, String.class, Crop.class));
        } catch (RuntimeException e) {
            throw new PlannerException("Не удалось прочитать кадр обложки");
        }
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static Number number(Object value) {
        return (Number) value;
    }

    private static String hash(String key) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte b : bytes) {
                result.append(String.format("%02x", b));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
