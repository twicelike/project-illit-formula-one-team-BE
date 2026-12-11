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
public class AuthResponse {

    private String accessToken;
    private String refreshToken;
    private String tokenType;
    private Long expiresIn;
    private AuthUserSummary user;
    private Boolean requiresTwoFactor;
    private String challengeToken;
    private String maskedEmail;
    private Integer expiresInSeconds;
    private Integer resendAfterSeconds;
}
