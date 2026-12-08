package project.illit.smedia.shop.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import project.illit.smedia.shop.config.ShopProperties;
import project.illit.smedia.shop.entity.OrderStatus;
import project.illit.smedia.shop.entity.ShopOrder;
import project.illit.smedia.shop.repository.ShopOrderRepository;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class OrderExpirationScheduler {

    private final ShopOrderRepository orderRepository;
    private final OrderService orderService;
    private final ShopProperties shopProperties;

    @Scheduled(fixedDelay = 60000)
    public void processOrderTimers() {
        LocalDateTime now = LocalDateTime.now();

        List<ShopOrder> expiredOrders = orderRepository.findByStatusAndExpiresAtBefore(
                OrderStatus.PENDING_PAYMENT.name(),
                now
        );
        for (ShopOrder order : expiredOrders) {
            try {
                orderService.expirePendingOrder(order.getId());
            } catch (Exception ex) {
                log.warn("Failed to expire pending order {}: {}", order.getId(), ex.getMessage());
            }
        }

        int autoCompleteDays = Math.max(1, shopProperties.getAutoCompleteDays());
        LocalDateTime deliveryCutoff = now.minusDays(autoCompleteDays);
        List<ShopOrder> deliveredOrders = orderRepository.findByStatusAndDeliveredAtBefore(
                OrderStatus.DELIVERED.name(),
                deliveryCutoff
        );
        for (ShopOrder order : deliveredOrders) {
            try {
                orderService.autoCompleteDeliveredOrder(order.getId());
            } catch (Exception ex) {
                log.warn("Failed to auto-complete delivered order {}: {}", order.getId(), ex.getMessage());
            }
        }
    }
}
