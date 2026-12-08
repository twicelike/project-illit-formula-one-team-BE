package project.illit.smedia.wallet.dto;

public record JellyPackResponse(
        String packId,
        String name,
        int jellyAmount,
        int bonusJelly,
        int totalJelly,
        int priceCents,
        String badge
) {
}
