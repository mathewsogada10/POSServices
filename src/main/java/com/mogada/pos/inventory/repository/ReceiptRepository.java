package com.mogada.pos.inventory.repository;

import com.mogada.pos.inventory.model.GoodsReceipt;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReceiptRepository extends JpaRepository<GoodsReceipt, UUID> {}
