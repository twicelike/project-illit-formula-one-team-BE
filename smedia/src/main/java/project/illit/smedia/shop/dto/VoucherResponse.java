package project.illit.smedia.shop.dto;

import project.illit.smedia.fandom.entity.OfficialFandom;
import project.illit.smedia.shop.entity.Voucher;

import java.time.LocalDateTime;

public record VoucherResponse(
        Integer id,
        String code,
        String description,
        Integer fandomId,
        String fandomName,
        String discountType,
        Integer discountValue,
        Integer maxDiscountAmount,
        Integer minOrderValue,
        Integer totalUsageLimit,
        Integer usedCount,
        Integer userUsageLimit,
        LocalDateTime startAt,
        LocalDateTime endAt,
        Boolean isActive
) {
    public static VoucherResponse from(Voucher v) {
        OfficialFandom fandom = v.getFandom();
        return new VoucherResponse(
                v.getId(),
                v.getCode(),
                v.getDescription(),
                fandom != null ? fandom.getId() : null,
                fandom != null ? fandom.getName() : null,
                v.getDiscountType(),
                v.getDiscountValue(),
                v.getMaxDiscountAmount(),
                v.getMinOrderValue(),
                v.getTotalUsageLimit(),
                v.getUsedCount(),
                v.getUserUsageLimit(),
                v.getStartAt(),
                v.getEndAt(),
                v.getIsActive()
        );
    }
}
