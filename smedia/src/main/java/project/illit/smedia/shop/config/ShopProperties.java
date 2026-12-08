package project.illit.smedia.shop.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.shop")
@Getter
@Setter
public class ShopProperties {

    private int jellyRateCents = 25;
    private int freeShippingThresholdCents = 8000;
    private int defaultShippingFeeCents = 500;
    private int orderExpirationMinutes = 15;
    private int autoCompleteDays = 7;
}
