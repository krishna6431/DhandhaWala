package com.dhandhawala.product;

import com.dhandhawala.auth.Permission;
import com.dhandhawala.auth.RequirePermission;
import com.dhandhawala.shop.ShopNotFoundException;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops/{slug}/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @RequirePermission(Permission.MANAGE_PRODUCTS)
    @PostMapping
    public ResponseEntity<ProductResponse> createProduct(
            @PathVariable String slug, @Valid @RequestBody CreateProductRequest request) {
        Product product = productService.createProduct(slug, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ProductResponse.from(product));
    }

    @RequirePermission(Permission.MANAGE_PRODUCTS)
    @PatchMapping("/{sku}/details")
    public ProductResponse updateDetails(
            @PathVariable String slug,
            @PathVariable String sku,
            @Valid @RequestBody UpdateProductDetailsRequest request) {
        return ProductResponse.from(productService.updateDetails(slug, sku, request));
    }

    @RequirePermission(Permission.VIEW_PRODUCTS)
    @GetMapping
    public List<ProductResponse> listProducts(@PathVariable String slug) {
        return productService.listProducts(slug).stream()
                .map(ProductResponse::from)
                .toList();
    }

    @RequirePermission(Permission.MANAGE_PRODUCTS)
    @PatchMapping("/{sku}/stock")
    public ProductResponse adjustStock(
            @PathVariable String slug,
            @PathVariable String sku,
            @Valid @RequestBody AdjustStockRequest request) {
        return ProductResponse.from(productService.adjustStock(slug, sku, request.delta()));
    }

    @RequirePermission(Permission.VIEW_PRODUCTS)
    @GetMapping("/low-stock")
    public List<ProductResponse> listLowStockProducts(
            @PathVariable String slug,
            @RequestParam(defaultValue = "5") int threshold) {
        return productService.listLowStockProducts(slug, threshold).stream()
                .map(ProductResponse::from)
                .toList();
    }

    @ExceptionHandler(DuplicateSkuException.class)
    public ResponseEntity<String> handleDuplicateSku(DuplicateSkuException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }

    @ExceptionHandler({ProductNotFoundException.class})
    public ResponseEntity<String> handleProductNotFound(ProductNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(exception.getMessage());
    }

    @ExceptionHandler(InsufficientStockException.class)
    public ResponseEntity<String> handleInsufficientStock(InsufficientStockException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(exception.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<String> handleIllegalArgument(IllegalArgumentException exception) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(exception.getMessage());
    }

    @ExceptionHandler(ShopNotFoundException.class)
    public ResponseEntity<String> handleShopNotFound(ShopNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(exception.getMessage());
    }
}
