package project.illit.smedia.shop.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import project.illit.smedia.shop.entity.OrderItem;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    @EntityGraph(attributePaths = {"product", "sku"})
    List<OrderItem> findByOrder_IdOrderByIdAsc(Long orderId);

    @EntityGraph(attributePaths = {"product", "sku", "order"})
    List<OrderItem> findByOrder_IdInOrderByIdAsc(Collection<Long> orderIds);

    @EntityGraph(attributePaths = {"order", "product", "sku"})
    Optional<OrderItem> findWithDetailsByIdAndOrder_Id(Long id, Long orderId);
}
