package online.graphica.gantt.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import online.graphica.gantt.core.PlannerException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Короткие ссылки для приватного Storage. Секретный ключ остаётся только на сервере. */
@Component
class AssetService {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ObjectMapper mapper;
    private final String baseUrl;
    private final String secretKey;
    private final String bucket;
    private final Map<Long, CachedUrl> signedUrls = new ConcurrentHashMap<>();

    AssetService(ObjectMapper mapper, @Value("${supabase.url:}") String baseUrl,
                 @Value("${supabase.service-role-key:}") String secretKey,
                 @Value("${supabase.storage-bucket:gantt-private}") String bucket) {
        this.mapper = mapper;
        this.baseUrl = baseUrl == null ? "" : baseUrl.replaceAll("/$", "");
        this.secretKey = secretKey == null ? "" : secretKey;
        this.bucket = bucket;
    }

    boolean enabled() {
        return !baseUrl.isBlank() && !secretKey.isBlank();
    }

    String signedUrl(AssetRecord asset) {
        if (asset == null || !enabled()) {
            return null;
        }
        CachedUrl cached = signedUrls.get(asset.id());
        long now = System.currentTimeMillis();
        if (cached != null && cached.until > now) {
            return cached.value;
        }
        JsonNode response = post("/object/sign/" + bucket + "/" + encodePath(asset.objectPath()),
                "{\"expiresIn\":3600}", false);
        String value = response.path("signedURL").asText(response.path("signedUrl").asText(null));
        if (value == null) {
            throw new PlannerException("Supabase не выдал ссылку на обложку");
        }
        String url = absolute(value);
        signedUrls.put(asset.id(), new CachedUrl(url, now + 50 * 60 * 1000));
        return url;
    }

    Views.UploadTicketView uploadTicket(AssetRecord asset) {
        if (!enabled()) {
            throw new PlannerException("Supabase Storage не настроен");
        }
        JsonNode response = post("/object/upload/sign/" + bucket + "/" + encodePath(asset.objectPath()),
                null, false);
        String relative = response.path("url").asText(null);
        if (relative == null || relative.isBlank()) {
            throw new PlannerException("Supabase не выдал ссылку для загрузки");
        }
        String token = response.path("token").asText("");
        String url = absolute(relative) + (token.isBlank() ? "" : (relative.contains("?") ? "&" : "?") + "token=" + token);
        return new Views.UploadTicketView(asset.id(), url, "PUT", asset.mimeType());
    }

    private JsonNode post(String path, String json, boolean upsert) {
        HttpRequest.BodyPublisher publisher = json == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8);
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(baseUrl + "/storage/v1" + path))
                .timeout(Duration.ofSeconds(20))
                .header("apikey", secretKey)
                .header("Authorization", "Bearer " + secretKey)
                .header("x-upsert", upsert ? "true" : "false");
        if (json != null) {
            builder.header("Content-Type", "application/json");
        }
        try {
            HttpResponse<String> response = http.send(builder.POST(publisher).build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new PlannerException("Supabase Storage ответил с ошибкой " + response.statusCode());
            }
            return mapper.readTree(response.body());
        } catch (IOException e) {
            throw new PlannerException("Не удалось обратиться к Supabase Storage");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PlannerException("Запрос к Supabase Storage прерван");
        }
    }

    private String absolute(String value) {
        return value.startsWith("http") ? value : baseUrl + "/storage/v1" + value;
    }

    private static String encodePath(String path) {
        return java.util.Arrays.stream(path.split("/"))
                .map(part -> URLEncoder.encode(part, StandardCharsets.UTF_8).replace("+", "%20"))
                .reduce((a, b) -> a + "/" + b).orElse("");
    }

    private record CachedUrl(String value, long until) {
    }
}
