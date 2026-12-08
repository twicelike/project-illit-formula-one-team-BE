package project.illit.smedia.shop.dto;

import project.illit.smedia.shop.entity.Category;

public record CategoryResponse(
        Integer id,
        String name,
        String slug,
        String description,
        String imageUrl,
        Integer displayOrder,
        Boolean isActive
) {
    public static CategoryResponse from(Category category) {
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.getSlug(),
                category.getDescription(),
                category.getImageUrl(),
                category.getDisplayOrder(),
                category.getIsActive()
        );
    }
}
