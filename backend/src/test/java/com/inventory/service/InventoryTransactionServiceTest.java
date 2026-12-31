
package com.inventory.service;

import com.inventory.entity.*;
import com.inventory.repository.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryTransactionServiceTest {

    @Mock
    private InventoryTransactionRepository transactionRepository;

    @Mock
    private ProductRepository productRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private WarehouseRepository warehouseRepository;

    @Mock
    private WarehouseStockRepository warehouseStockRepository;

    @Mock
    private NotificationService notificationService;

    @InjectMocks
    private InventoryTransactionService transactionService;

    private Product testProduct;
    private User testUser;
    private Warehouse testWarehouse;
    private WarehouseStock testWarehouseStock;
    private InventoryTransaction pendingTransaction;

    @BeforeEach
    void setUp() {
        testProduct = new Product();
        testProduct.setId(1L);
        testProduct.setCurrentQuantity(100);
        testProduct.setMinStockThreshold(10);

        testUser = new User();
        testUser.setId(1L);

        testWarehouse = new Warehouse();
        testWarehouse.setId(1L);
        testWarehouse.setCode("WH-BLR-01");
        testWarehouse.setName("Bengaluru Main Warehouse");
        testWarehouse.setIsActive(true);
        testWarehouse.setIsDefault(true);

        testWarehouseStock = new WarehouseStock(
                1L,
                testWarehouse,
                testProduct,
                100,
                null
        );

        pendingTransaction = new InventoryTransaction();
        pendingTransaction.setId(1L);
        pendingTransaction.setProduct(testProduct);
        pendingTransaction.setQuantity(20);
        pendingTransaction.setType("ADJUSTMENT");
        pendingTransaction.setStatus("PENDING_APPROVAL");
    }

    // ---------------- STOCK IN TESTS ----------------

    @Test
    void recordStockIn_success() {
        when(warehouseRepository.findByIsDefaultTrue())
                .thenReturn(Optional.of(testWarehouse));
        when(warehouseRepository.findById(1L))
                .thenReturn(Optional.of(testWarehouse));
        when(productRepository.findById(1L))
                .thenReturn(Optional.of(testProduct));
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(testUser));
        when(warehouseStockRepository.findByWarehouseIdAndProductId(1L, 1L))
                .thenReturn(Optional.of(testWarehouseStock));
        when(transactionRepository.save(any(InventoryTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        InventoryTransaction result =
                transactionService.recordStockIn(1L, 50, 1L, null);

        assertThat(result.getType()).isEqualTo("STOCK_IN");
        assertThat(result.getQuantity()).isEqualTo(50);
        assertThat(result.getStatus()).isEqualTo("COMPLETED");
        assertThat(result.getWarehouse()).isEqualTo(testWarehouse);
        assertThat(testProduct.getCurrentQuantity()).isEqualTo(150);
        assertThat(testWarehouseStock.getCurrentQuantity()).isEqualTo(150);

        verify(productRepository).save(testProduct);
        verify(warehouseStockRepository).save(testWarehouseStock);
        verify(transactionRepository).save(result);
    }

    @Test
    void recordStockIn_selectedWarehouse_success() {
        when(warehouseRepository.findById(1L))
                .thenReturn(Optional.of(testWarehouse));
        when(productRepository.findById(1L))
                .thenReturn(Optional.of(testProduct));
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(testUser));
        when(warehouseStockRepository.findByWarehouseIdAndProductId(1L, 1L))
                .thenReturn(Optional.of(testWarehouseStock));
        when(transactionRepository.save(any(InventoryTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        InventoryTransaction result =
                transactionService.recordStockIn(1L, 25, 1L, 1L, null);

        assertThat(result.getType()).isEqualTo("STOCK_IN");
        assertThat(result.getWarehouse()).isEqualTo(testWarehouse);
        assertThat(testProduct.getCurrentQuantity()).isEqualTo(125);
        assertThat(testWarehouseStock.getCurrentQuantity()).isEqualTo(125);
    }

    @Test
    void recordStockIn_createsWarehouseStockWhenMissing() {
        when(warehouseRepository.findById(1L))
                .thenReturn(Optional.of(testWarehouse));
        when(productRepository.findById(1L))
                .thenReturn(Optional.of(testProduct));
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(testUser));
        when(warehouseStockRepository.findByWarehouseIdAndProductId(1L, 1L))
                .thenReturn(Optional.empty());
        when(warehouseStockRepository.save(any(WarehouseStock.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(transactionRepository.save(any(InventoryTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        InventoryTransaction result =
                transactionService.recordStockIn(1L, 25, 1L, 1L, null);

        assertThat(result.getWarehouse()).isEqualTo(testWarehouse);
        assertThat(testProduct.getCurrentQuantity()).isEqualTo(125);

        verify(warehouseStockRepository).save(
                argThat(stock ->
                        stock.getWarehouse().equals(testWarehouse)
                                && stock.getProduct().equals(testProduct)
                                && stock.getCurrentQuantity() == 25
                )
        );
    }

    @Test
    void recordStockIn_negativeQuantity_throwsException() {
        assertThatThrownBy(() ->
                transactionService.recordStockIn(1L, -10, 1L, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Quantity must be positive");

        verifyNoInteractions(warehouseRepository);
    }

    @Test
    void recordStockIn_nullQuantity_throwsException() {
        assertThatThrownBy(() ->
                transactionService.recordStockIn(1L, null, 1L, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Quantity must be positive");
    }

    @Test
    void recordStockIn_productNotFound_throwsException() {
        when(warehouseRepository.findByIsDefaultTrue())
                .thenReturn(Optional.of(testWarehouse));
        when(productRepository.findById(99L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                transactionService.recordStockIn(99L, 50, 1L, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Product not found");
    }

    @Test
    void recordStockIn_noDefaultWarehouse_throwsException() {
        when(warehouseRepository.findByIsDefaultTrue())
                .thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                transactionService.recordStockIn(1L, 10, 1L, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No default warehouse");
    }

    // ---------------- STOCK OUT TESTS ----------------

    @Test
    void recordStockOut_success() {
        when(warehouseRepository.findByIsDefaultTrue())
                .thenReturn(Optional.of(testWarehouse));
        when(warehouseRepository.findById(1L))
                .thenReturn(Optional.of(testWarehouse));
        when(productRepository.findById(1L))
                .thenReturn(Optional.of(testProduct));
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(testUser));
        when(warehouseStockRepository.findByWarehouseIdAndProductId(1L, 1L))
                .thenReturn(Optional.of(testWarehouseStock));
        when(transactionRepository.save(any(InventoryTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        InventoryTransaction result =
                transactionService.recordStockOut(1L, 30, 1L);

        assertThat(result.getType()).isEqualTo("STOCK_OUT");
        assertThat(result.getWarehouse()).isEqualTo(testWarehouse);
        assertThat(testProduct.getCurrentQuantity()).isEqualTo(70);
        assertThat(testWarehouseStock.getCurrentQuantity()).isEqualTo(70);

        verify(productRepository).save(testProduct);
        verify(warehouseStockRepository).save(testWarehouseStock);
        verify(notificationService)
                .checkAndNotifyLowStock(testProduct, 70);
    }

    @Test
    void recordStockOut_selectedWarehouse_success() {
        when(warehouseRepository.findById(1L))
                .thenReturn(Optional.of(testWarehouse));
        when(productRepository.findById(1L))
                .thenReturn(Optional.of(testProduct));
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(testUser));
        when(warehouseStockRepository.findByWarehouseIdAndProductId(1L, 1L))
                .thenReturn(Optional.of(testWarehouseStock));
        when(transactionRepository.save(any(InventoryTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        InventoryTransaction result =
                transactionService.recordStockOut(1L, 25, 1L, 1L);

        assertThat(result.getType()).isEqualTo("STOCK_OUT");
        assertThat(result.getWarehouse()).isEqualTo(testWarehouse);
        assertThat(testProduct.getCurrentQuantity()).isEqualTo(75);
        assertThat(testWarehouseStock.getCurrentQuantity()).isEqualTo(75);
    }

    @Test
    void recordStockOut_insufficientStock_throwsException() {
        when(productRepository.findById(1L))
                .thenReturn(Optional.of(testProduct));

        assertThatThrownBy(() ->
                transactionService.recordStockOut(1L, 150, 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Insufficient global stock");

        verify(warehouseRepository, never()).findByIsDefaultTrue();
        verifyNoInteractions(warehouseStockRepository);
        verify(productRepository, never()).save(any(Product.class));
    }

    @Test
    void recordStockOut_insufficientWarehouseStock_throwsException() {
        testWarehouseStock.setCurrentQuantity(10);

        when(warehouseRepository.findById(1L))
                .thenReturn(Optional.of(testWarehouse));
        when(productRepository.findById(1L))
                .thenReturn(Optional.of(testProduct));
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(testUser));
        when(warehouseStockRepository.findByWarehouseIdAndProductId(1L, 1L))
                .thenReturn(Optional.of(testWarehouseStock));

        assertThatThrownBy(() ->
                transactionService.recordStockOut(1L, 20, 1L, 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Insufficient stock in the selected warehouse");

        assertThat(testProduct.getCurrentQuantity()).isEqualTo(100);
        assertThat(testWarehouseStock.getCurrentQuantity()).isEqualTo(10);

        verify(productRepository, never()).save(any(Product.class));
        verify(warehouseStockRepository, never()).save(any(WarehouseStock.class));
    }

    @Test
    void recordStockOut_missingWarehouseStock_throwsException() {
        when(warehouseRepository.findById(1L))
                .thenReturn(Optional.of(testWarehouse));
        when(productRepository.findById(1L))
                .thenReturn(Optional.of(testProduct));
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(testUser));
        when(warehouseStockRepository.findByWarehouseIdAndProductId(1L, 1L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                transactionService.recordStockOut(1L, 10, 1L, 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("No stock available in the selected warehouse");

        assertThat(testProduct.getCurrentQuantity()).isEqualTo(100);
    }

    @Test
    void recordStockOut_inactiveWarehouse_throwsException() {
        testWarehouse.setIsActive(false);

        when(warehouseRepository.findById(1L))
                .thenReturn(Optional.of(testWarehouse));
        when(productRepository.findById(1L))
                .thenReturn(Optional.of(testProduct));
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(testUser));

        assertThatThrownBy(() ->
                transactionService.recordStockOut(1L, 10, 1L, 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Selected warehouse is inactive");
    }

    // ---------------- ADJUSTMENT TESTS ----------------

    @Test
    void requestAdjustment_success_pendingStatus() {
        when(productRepository.findById(1L))
                .thenReturn(Optional.of(testProduct));
        when(userRepository.findById(1L))
                .thenReturn(Optional.of(testUser));
        when(transactionRepository.save(any(InventoryTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        InventoryTransaction result =
                transactionService.requestAdjustment(
                        1L,
                        "ADJUSTMENT",
                        20,
                        1L,
                        "Found extras"
                );

        assertThat(result.getStatus()).isEqualTo("PENDING_APPROVAL");
        assertThat(testProduct.getCurrentQuantity()).isEqualTo(100);
    }

    @Test
    void requestAdjustment_missingReason_throwsException() {
        assertThatThrownBy(() ->
                transactionService.requestAdjustment(
                        1L,
                        "ADJUSTMENT",
                        20,
                        1L,
                        ""
                ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("reason is required");
    }

    @Test
    void requestAdjustment_invalidType_throwsException() {
        assertThatThrownBy(() ->
                transactionService.requestAdjustment(
                        1L,
                        "STOCK_IN",
                        20,
                        1L,
                        "Reason"
                ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Invalid adjustment type");
    }

    @Test
    void approveAdjustment_success() {
        when(transactionRepository.findById(1L))
                .thenReturn(Optional.of(pendingTransaction));
        when(userRepository.findById(2L))
                .thenReturn(Optional.of(new User()));
        when(transactionRepository.save(any(InventoryTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        InventoryTransaction result =
                transactionService.approveAdjustment(1L, 2L);

        assertThat(result.getStatus()).isEqualTo("COMPLETED");
        assertThat(testProduct.getCurrentQuantity()).isEqualTo(80);

        verify(productRepository).save(testProduct);
    }

    @Test
    void approveAdjustment_notPending_throwsException() {
        pendingTransaction.setStatus("COMPLETED");

        when(transactionRepository.findById(1L))
                .thenReturn(Optional.of(pendingTransaction));

        assertThatThrownBy(() ->
                transactionService.approveAdjustment(1L, 2L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Only pending transactions");
    }

    @Test
    void rejectAdjustment_success() {
        when(transactionRepository.findById(1L))
                .thenReturn(Optional.of(pendingTransaction));
        when(userRepository.findById(2L))
                .thenReturn(Optional.of(new User()));
        when(transactionRepository.save(any(InventoryTransaction.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        InventoryTransaction result =
                transactionService.rejectAdjustment(1L, 2L);

        assertThat(result.getStatus()).isEqualTo("REJECTED");
        assertThat(testProduct.getCurrentQuantity()).isEqualTo(100);
    }

    @Test
    void getPendingApprovals_delegatesToRepository() {
        when(transactionRepository.findByStatus("PENDING_APPROVAL"))
                .thenReturn(List.of(pendingTransaction));

        List<InventoryTransaction> result =
                transactionService.getPendingApprovals();

        assertThat(result).hasSize(1);
    }
}
