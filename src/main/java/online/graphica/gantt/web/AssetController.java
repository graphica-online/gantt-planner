package online.graphica.gantt.web;

import java.util.Set;
import online.graphica.gantt.core.PlannerException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import java.util.UUID;

/** Выдаёт одноразовую ссылку для прямой загрузки обложки в приватный bucket. */
@RestController
@RequestMapping("/api/assets")
class AssetController {
    private static final String KEY = "X-Owner-Key";
    private static final long MAX_COVER = 10L * 1024 * 1024;
    private static final Set<String> IMAGES = Set.of("image/webp", "image/jpeg", "image/png");

    private final ObjectProvider<AssetStore> stores;
    private final AssetService storage;

    AssetController(ObjectProvider<AssetStore> stores, AssetService storage) {
        this.stores = stores;
        this.storage = storage;
    }

    @PostMapping("/upload")
    @ResponseStatus(HttpStatus.CREATED)
    Views.UploadTicketView upload(@RequestHeader(KEY) String key, @RequestBody Requests.AssetUpload data) {
        WorkspaceStore.checkKey(key);
        AssetStore store = stores.getIfAvailable();
        if (store == null) {
            throw new PlannerException("Сначала подключите постоянное хранилище");
        }
        String mime = data.contentType();
        long size = data.size() == null ? 0 : data.size();
        if (!"cover".equals(data.kind()) || !IMAGES.contains(mime) || size <= 0 || size > MAX_COVER) {
            throw new PlannerException("Для обложки нужен WebP, JPEG или PNG не больше 10 МБ");
        }
        String extension = "image/png".equals(mime) ? "png" : "image/jpeg".equals(mime) ? "jpg" : "webp";
        String path = "covers/" + UUID.randomUUID() + "." + extension;
        AssetRecord asset = store.createAsset(key, path, mime, size, "cover");
        return storage.uploadTicket(asset);
    }
}
