package project.illit.smedia.livestream.dto;

public record AdminLivestreamModerationRequest(
        String visibility,
        Boolean chatEnabled,
        Boolean forceEnd
) {
}
