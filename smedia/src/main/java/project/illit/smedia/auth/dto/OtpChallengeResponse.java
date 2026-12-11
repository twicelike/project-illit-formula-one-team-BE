package project.illit.smedia.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class OtpChallengeResponse {

    private String email;
    private String maskedEmail;
    private String purpose;
    private int expiresInSeconds;
    private int resendAfterSeconds;
    private String challengeToken;
}
