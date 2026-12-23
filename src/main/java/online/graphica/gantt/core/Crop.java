package online.graphica.gantt.core;

import java.util.LinkedHashMap;
import java.util.Map;

/** Кадр одной обложки: положение в процентах и масштаб. */
public record Crop(double x, double y, double z) {
    public Crop {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                || x < 0 || x > 100 || y < 0 || y > 100 || z < 1 || z > 3) {
            throw new PlannerException("Некорректный кадр обложки");
        }
    }
    public static Map<String, Crop> defaults() {
        Map<String, Crop> crops = new LinkedHashMap<>();
        crops.put("a", new Crop(50, 50, 1));
        crops.put("b", new Crop(50, 50, 1));
        return crops;
    }
}
