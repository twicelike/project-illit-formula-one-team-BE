package project.illit.smedia.livestream.dto;

public record LivestreamHeartRequest(
        Integer count
) {
    public int resolvedCount() {
        if (count == null || count < 1) {
            return 1;
        }
        return Math.min(count, 50);
    }
}
