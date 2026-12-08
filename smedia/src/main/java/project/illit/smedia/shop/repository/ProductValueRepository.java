package project.illit.smedia.shop.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import project.illit.smedia.shop.entity.ProductValue;

import java.util.Collection;
import java.util.List;

public interface ProductValueRepository extends JpaRepository<ProductValue, Integer> {

    List<ProductValue> findByOption_IdInOrderByDisplayOrderAscIdAsc(Collection<Integer> optionIds);

    List<ProductValue> findByOption_IdOrderByDisplayOrderAscIdAsc(Integer optionId);
}
