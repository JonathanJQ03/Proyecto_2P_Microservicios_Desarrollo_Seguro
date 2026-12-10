package ec.edu.espe.order.service;

import ec.edu.espe.order.client.ProductDtos.ReservedItem;
import ec.edu.espe.order.entity.KnownProduct;
import ec.edu.espe.order.repository.KnownProductRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class KnownProductService {

    private final KnownProductRepository repository;

    @Transactional
    public KnownProduct upsert(ReservedItem item) {

        KnownProduct product = repository.findById(item.productId())
                .orElseGet(KnownProduct::new);

        product.setProductId(item.productId());
        product.setSku(item.productSku());
        product.setName(item.productName());
        product.setPrice(item.unitPrice());
        product.setStockAvailable(item.remainingStock());
        product.setSyncedAt(Instant.now());

        return repository.save(product);
    }
}
