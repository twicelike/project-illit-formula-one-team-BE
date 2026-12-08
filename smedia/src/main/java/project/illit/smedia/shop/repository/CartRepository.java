package project.illit.smedia.shop.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import project.illit.smedia.shop.entity.Cart;

import java.util.Optional;

public interface CartRepository extends JpaRepository<Cart, Integer> {

    Optional<Cart> findByUserId(Integer userId);
}
