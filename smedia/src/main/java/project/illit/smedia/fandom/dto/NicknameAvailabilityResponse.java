package project.illit.smedia.fandom.dto;

public record NicknameAvailabilityResponse(
        boolean available,
        String normalizedNickname,
        String reason
) {
}
