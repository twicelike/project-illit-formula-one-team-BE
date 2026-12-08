package project.illit.smedia.shop.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import project.illit.smedia.shop.entity.ProductOption;

import java.util.List;

public interface ProductOptionRepository extends JpaRepository<ProductOption, Integer> {

    List<ProductOption> findByProduct_IdOrderByPositionAscIdAsc(Integer productId);
}
