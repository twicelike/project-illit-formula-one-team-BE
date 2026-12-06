package project.illit.smedia.dm.dto;

import project.illit.smedia.common.dto.PageResponse;

public record DmMessagesResponse(
        DmRoomSummaryResponse room,
        PageResponse<DmMessageResponse> messages,
        int remainingFanMessages
) {
}
