
package com.inventory.service;

import com.inventory.entity.*;
import com.inventory.repository.*;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class InventoryTransactionService {

    private final InventoryTransactionRepository transactionRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final WarehouseStockRepository warehouseStockRepository;
    private final WarehouseRepository warehouseRepository;

    @Autowired
    public InventoryTransactionService(
            InventoryTransactionRepository transactionRepository,
            ProductRepository productRepository,
            UserRepository userRepository,
            NotificationService notificationService,
            WarehouseStockRepository warehouseStockRepository,
            WarehouseRepository warehouseRepository) {

        this.transactionRepository = transactionRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.warehouseStockRepository = warehouseStockRepository;
        this.warehouseRepository = warehouseRepository;
    }

    // --------------------------------------------------
    // STOCK IN
    // --------------------------------------------------

    /*
     * Backward-compatible Stock In method.
     * Uses the configured default warehouse.
     */
    @Transactional
    public InventoryTransaction recordStockIn(
            Long productId,
            Integer quantity,
            Long userId,
            Long referencePurchaseOrderId) {

        validateQuantity(quantity);

        Warehouse warehouse = getDefaultWarehouse();

        return recordStockIn(
                productId,
                quantity,
                userId,
                warehouse.getId(),
                referencePurchaseOrderId
        );
    }

    /*
     * Stock In into a specifically selected warehouse.
     * Updates global product stock and selected warehouse stock.
     *
     * Manual Stock In does not reference a purchase order.
     * Purchase order receiving is handled separately by
     * PurchaseOrderService.
     */
    @Transactional
    public InventoryTransaction recordStockIn(
            Long productId,
            Integer quantity,
            Long userId,
            Long warehouseId,
            Long referencePurchaseOrderId) {

        validateQuantity(quantity);

        Product product = productRepository.findById(productId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Product not found"));

        User performedBy = userRepository.findById(userId)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        Warehouse warehouse = getActiveWarehouse(warehouseId);

        int before = product.getCurrentQuantity();
        int after = before + quantity;

        WarehouseStock warehouseStock = warehouseStockRepository
                .findByWarehouseIdAndProductId(warehouseId, productId)
                .orElseGet(() ->
                        new WarehouseStock(
                                null,
                                warehouse,
                                product,
                                0,
                                null
                        )
                );

        InventoryTransaction transaction = new InventoryTransaction();
        transaction.setProduct(product);
        transaction.setWarehouse(warehouse);
        transaction.setType("STOCK_IN");
        transaction.setQuantity(quantity);
        transaction.setQuantityBefore(before);
        transaction.setQuantityAfter(after);
        transaction.setStatus("COMPLETED");
        transaction.setPerformedBy(performedBy);

        // Manual Stock In is separate from PO receiving.
        transaction.setReferencePurchaseOrder(null);

        try {
            product.setCurrentQuantity(after);

            warehouseStock.setCurrentQuantity(
                    warehouseStock.getCurrentQuantity() + quantity
            );

            productRepository.save(product);
            warehouseStockRepository.save(warehouseStock);

        } catch (ObjectOptimisticLockingFailureException exception) {
            throw new IllegalStateException(
                    "Stock was updated by another transaction. "
                            + "Please refresh and try again."
            );
        }

        return transactionRepository.save(transaction);
    }

    // --------------------------------------------------
    // STOCK OUT
    // --------------------------------------------------

    /*
     * Backward-compatible Stock Out method.
     * Checks global stock before looking up the default warehouse.
     */
    @Transactional
    public InventoryTransaction recordStockOut(
            Long productId,
            Integer quantity,
            Long userId) {

        validateQuantity(quantity);

        Product product = productRepository.findById(productId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Product not found"));

        if (product.getCurrentQuantity() < quantity) {
            throw new IllegalArgumentException(
                    "Insufficient global stock available."
            );
        }

        Warehouse warehouse = getDefaultWarehouse();

        return recordStockOut(
                productId,
                quantity,
                userId,
                warehouse.getId()
        );
    }

    /*
     * Stock Out from a specifically selected warehouse.
     * Checks global and selected warehouse quantities.
     */
    @Transactional
    public InventoryTransaction recordStockOut(
            Long productId,
            Integer quantity,
            Long userId,
            Long warehouseId) {

        validateQuantity(quantity);

        Product product = productRepository.findById(productId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Product not found"));

        User performedBy = userRepository.findById(userId)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        int before = product.getCurrentQuantity();

        if (before < quantity) {
            throw new IllegalArgumentException(
                    "Insufficient global stock available."
            );
        }

        Warehouse warehouse = getActiveWarehouse(warehouseId);

        WarehouseStock warehouseStock = warehouseStockRepository
                .findByWarehouseIdAndProductId(warehouseId, productId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "No stock available in the selected warehouse."
                        )
                );

        int warehouseQuantity = warehouseStock.getCurrentQuantity();

        if (warehouseQuantity < quantity) {
            throw new IllegalArgumentException(
                    "Insufficient stock in the selected warehouse."
            );
        }

        int after = before - quantity;

        InventoryTransaction transaction = new InventoryTransaction();
        transaction.setProduct(product);
        transaction.setWarehouse(warehouse);
        transaction.setType("STOCK_OUT");
        transaction.setQuantity(quantity);
        transaction.setQuantityBefore(before);
        transaction.setQuantityAfter(after);
        transaction.setStatus("COMPLETED");
        transaction.setPerformedBy(performedBy);

        try {
            product.setCurrentQuantity(after);

            warehouseStock.setCurrentQuantity(
                    warehouseQuantity - quantity
            );

            productRepository.save(product);
            warehouseStockRepository.save(warehouseStock);

            notificationService.checkAndNotifyLowStock(product, after);

        } catch (ObjectOptimisticLockingFailureException exception) {
            throw new IllegalStateException(
                    "Stock was updated by another transaction. "
                            + "Please refresh and try again."
            );
        }

        return transactionRepository.save(transaction);
    }

    // --------------------------------------------------
    // COMMON VALIDATION AND WAREHOUSE HELPERS
    // --------------------------------------------------

    private void validateQuantity(Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException(
                    "Quantity must be positive"
            );
        }
    }

    private Warehouse getDefaultWarehouse() {
        return warehouseRepository.findByIsDefaultTrue()
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "No default warehouse is configured."
                        )
                );
    }

    private Warehouse getActiveWarehouse(Long warehouseId) {

        if (warehouseId == null) {
            throw new IllegalArgumentException(
                    "Warehouse is required."
            );
        }

        Warehouse warehouse = warehouseRepository.findById(warehouseId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Warehouse not found")
                );

        if (!Boolean.TRUE.equals(warehouse.getIsActive())) {
            throw new IllegalArgumentException(
                    "Selected warehouse is inactive."
            );
        }

        return warehouse;
    }

    // --------------------------------------------------
    // ADJUSTMENT REQUEST
    // --------------------------------------------------

    @Transactional
    public InventoryTransaction requestAdjustment(
            Long productId,
            String type,
            Integer quantity,
            Long userId,
            String reason) {

        if (!List.of(
                "DAMAGED",
                "LOST",
                "ADJUSTMENT",
                "CORRECTION"
        ).contains(type)) {
            throw new IllegalArgumentException("Invalid adjustment type");
        }

        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException(
                    "A reason is required for this transaction type"
            );
        }

        Product product = productRepository.findById(productId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Product not found"));

        User performedBy = userRepository.findById(userId)
                .orElseThrow(() ->
                        new IllegalArgumentException("User not found"));

        InventoryTransaction transaction = new InventoryTransaction();
        transaction.setProduct(product);
        transaction.setType(type);
        transaction.setQuantity(quantity);
        transaction.setQuantityBefore(product.getCurrentQuantity());
        transaction.setQuantityAfter(
                product.getCurrentQuantity() - quantity
        );
        transaction.setStatus("PENDING_APPROVAL");
        transaction.setPerformedBy(performedBy);
        transaction.setReason(reason);

        return transactionRepository.save(transaction);
    }

    // --------------------------------------------------
    // APPROVE ADJUSTMENT
    // --------------------------------------------------

    @Transactional
    public InventoryTransaction approveAdjustment(
            Long transactionId,
            Long approverId) {

        InventoryTransaction transaction = transactionRepository
                .findById(transactionId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Transaction not found"));

        if (!"PENDING_APPROVAL".equals(transaction.getStatus())) {
            throw new IllegalArgumentException(
                    "Only pending transactions can be approved"
            );
        }

        User approver = userRepository.findById(approverId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Approver not found"));

        Product product = transaction.getProduct();

        int currentQuantity = product.getCurrentQuantity();
        int newQuantity = currentQuantity - transaction.getQuantity();

        if (newQuantity < 0) {
            throw new IllegalArgumentException(
                    "Cannot approve: resulting stock would be negative"
            );
        }

        transaction.setQuantityBefore(currentQuantity);
        transaction.setQuantityAfter(newQuantity);
        transaction.setStatus("COMPLETED");
        transaction.setApprovedBy(approver);

        product.setCurrentQuantity(newQuantity);

        try {
            productRepository.save(product);

            notificationService.checkAndNotifyLowStock(
                    product,
                    newQuantity
            );

        } catch (ObjectOptimisticLockingFailureException exception) {
            throw new IllegalStateException(
                    "Product was updated by another transaction. "
                            + "Please refresh and try again."
            );
        }

        return transactionRepository.save(transaction);
    }

    // --------------------------------------------------
    // REJECT ADJUSTMENT
    // --------------------------------------------------

    @Transactional
    public InventoryTransaction rejectAdjustment(
            Long transactionId,
            Long approverId) {

        InventoryTransaction transaction = transactionRepository
                .findById(transactionId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Transaction not found"));

        if (!"PENDING_APPROVAL".equals(transaction.getStatus())) {
            throw new IllegalArgumentException(
                    "Only pending transactions can be rejected"
            );
        }

        User approver = userRepository.findById(approverId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Approver not found"));

        transaction.setStatus("REJECTED");
        transaction.setApprovedBy(approver);

        return transactionRepository.save(transaction);
    }

    // --------------------------------------------------
    // TRANSACTION HISTORY
    // --------------------------------------------------

    public List<InventoryTransaction> getHistoryForProduct(
            Long productId) {

        return transactionRepository
                .findByProductIdOrderByCreatedAtDesc(productId);
    }

    public List<InventoryTransaction> getPendingApprovals() {
        return transactionRepository.findByStatus("PENDING_APPROVAL");
    }

    public List<InventoryTransaction> getAllTransactions() {
        return transactionRepository.findAll(
                org.springframework.data.domain.Sort.by(
                        org.springframework.data.domain.Sort.Direction.DESC,
                        "createdAt"
                )
        );
    }
}
