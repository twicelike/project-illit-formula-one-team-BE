package project.illit.smedia.shop.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import project.illit.smedia.shop.entity.CartItem;

import java.util.List;
import java.util.Optional;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    @EntityGraph(attributePaths = {"sku", "sku.product", "sku.product.fandom"})
    List<CartItem> findByCart_UserIdOrderByCreatedAtAscIdAsc(Integer userId);

    Optional<CartItem> findByCart_UserIdAndSku_Id(Integer userId, Integer skuId);

    Optional<CartItem> findByIdAndCart_UserId(Long id, Integer userId);

    void deleteAllByCart_UserId(Integer userId);
}
