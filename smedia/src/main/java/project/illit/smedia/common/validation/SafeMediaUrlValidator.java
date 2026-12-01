package project.illit.smedia.common.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class SafeMediaUrlValidator implements ConstraintValidator<SafeMediaUrl, String> {

    private static final Pattern IPV4_PATTERN = Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");

    @Override
    public boolean isValid(String rawValue, ConstraintValidatorContext context) {
        if (rawValue == null || rawValue.isBlank()) {
            return true;
        }
        String value = rawValue.trim();

        if (value.startsWith("/")) {
            if (value.startsWith("//") || value.contains("..")) {
                return false;
            }
            return value.startsWith("/sites/");
        }

        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException ex) {
            return false;
        }

        String scheme = uri.getScheme();
        if (scheme == null || !"https".equalsIgnoreCase(scheme)) {
            return false;
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return false;
        }

        return !isRestrictedHost(host.toLowerCase(Locale.ROOT));
    }

    private boolean isRestrictedHost(String host) {
        if ("localhost".equals(host)
                || host.endsWith(".localhost")
                || host.endsWith(".local")
                || "0.0.0.0".equals(host)
                || "::1".equals(host)
                || "[::1]".equals(host)) {
            return true;
        }

        Matcher ipv4 = IPV4_PATTERN.matcher(host);
        if (!ipv4.matches()) {
            return false;
        }
        int a = Integer.parseInt(ipv4.group(1));
        int b = Integer.parseInt(ipv4.group(2));
        if (a == 127 || a == 10 || a == 0) {
            return true;
        }
        if (a == 169 && b == 254) {
            return true;
        }
        if (a == 192 && b == 168) {
            return true;
        }
        return a == 172 && b >= 16 && b <= 31;
    }
}
