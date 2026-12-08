package project.illit.smedia.shop.dto;

import project.illit.smedia.shop.entity.ProductValue;

public record ProductValueResponse(
        Integer id,
        String value,
        String image,
        Integer displayOrder
) {
    public static ProductValueResponse from(ProductValue pv) {
        return new ProductValueResponse(
                pv.getId(),
                pv.getValue(),
                pv.getImage(),
                pv.getDisplayOrder()
        );
    }
}
