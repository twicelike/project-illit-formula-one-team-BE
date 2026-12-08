package project.illit.smedia.shop.service;

import java.text.Normalizer;
import java.util.Locale;

public final class ShopSlugUtil {

    private ShopSlugUtil() {
    }

    public static String toSlug(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String normalized = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return normalized;
    }
}
