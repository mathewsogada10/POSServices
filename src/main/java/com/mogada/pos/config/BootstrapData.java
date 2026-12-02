package com.mogada.pos.config;

import com.mogada.pos.auth.model.*;
import com.mogada.pos.auth.repository.UserRepository;
import com.mogada.pos.auth.service.AuthService;
import com.mogada.pos.catalog.model.Product;
import com.mogada.pos.catalog.repository.ProductRepository;
import com.mogada.pos.inventory.dto.InventoryDtos.*;
import com.mogada.pos.inventory.service.InventoryService;
import com.mogada.pos.purchasing.model.Supplier;
import com.mogada.pos.purchasing.repository.SupplierRepository;
import com.mogada.pos.till.model.Register;
import com.mogada.pos.till.repository.RegisterRepository;
import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class BootstrapData implements ApplicationRunner {
  private final PosProperties properties;
  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final RegisterRepository registers;
  private final ProductRepository products;
  private final SupplierRepository suppliers;
  private final InventoryService inventory;

  @Override
  @Transactional
  public void run(ApplicationArguments arguments) {
    properties.validateLocale();
    if (users.count() == 0) {
      String password = properties.getAdminPassword();
      com.mogada.pos.auth.security.PasswordPolicy.validate(password);
      var admin = new UserAccount();
      admin.setUsername(properties.getAdminUsername().toLowerCase(Locale.ROOT));
      admin.setDisplayName("Store owner");
      admin.setRole(Role.ADMIN);
      admin.setPasswordHash(passwords.encode(password));
      users.saveAndFlush(admin);
      log.info("Bootstrap administrator created. No password is written to logs.");
    }
    if (registers.count() == 0) {
      var register = new Register();
      register.setName("Main counter");
      registers.save(register);
    }
    if (properties.isDemoData() && products.count() == 0) {
      var owner =
          users.findAll().stream().filter(u -> u.getRole() == Role.ADMIN).findFirst().orElseThrow();
      var supplier = new Supplier();
      supplier.setName("Demo wholesale supplier");
      supplier.setContact("Training data only");
      suppliers.save(supplier);
      String[][] data = {
        {"GRO-001", "Basmati rice 1 kg", "Pantry", "320", "240", "42"},
        {"GRO-002", "Rolled oats 500 g", "Pantry", "265", "180", "18"},
        {"GRO-003", "Brown sugar 1 kg", "Pantry", "210", "150", "6"},
        {"DRK-001", "Sparkling water 500 ml", "Drinks", "95", "55", "64"},
        {"DRK-002", "Arabica coffee 250 g", "Drinks", "640", "430", "14"},
        {"DRK-003", "Breakfast tea 100 bags", "Drinks", "390", "260", "4"},
        {"HOM-001", "Hand wash 300 ml", "Household", "280", "175", "28"},
        {"HOM-002", "Laundry detergent 1 kg", "Household", "420", "290", "11"},
        {"HOM-003", "Kitchen towels 2 pack", "Household", "195", "120", "32"},
        {"SNK-001", "Dark chocolate 100 g", "Snacks", "230", "145", "21"},
        {"SNK-002", "Roasted almonds 200 g", "Snacks", "485", "340", "3"},
        {"SNK-003", "Sea salt crackers 150 g", "Snacks", "175", "105", "35"}
      };
      List<ReceiptLine> lines = new ArrayList<>();
      for (int i = 0; i < data.length; i++) {
        String[] row = data[i];
        var p = new Product();
        p.setSku(row[0]);
        p.setName(row[1]);
        p.setCategory(row[2]);
        p.setUnit("each");
        p.setSellingPrice(new BigDecimal(row[3]));
        p.setTaxRate(BigDecimal.ZERO);
        p.setReorderLevel(BigDecimal.valueOf(8));
        p.getBarcodes().add("200000000" + String.format(Locale.ROOT, "%04d", i + 1));
        products.save(p);
        lines.add(new ReceiptLine(p.getId(), new BigDecimal(row[5]), new BigDecimal(row[4])));
      }
      inventory.receive(
          new ReceiptInput(
              "DEMO-OPENING",
              supplier.getId(),
              null,
              BigDecimal.ZERO,
              "Opt-in training opening stock",
              lines),
          "demo-opening-stock-v1",
          AuthService.actor(owner));
      log.info(
          "Opt-in demo catalog and costed opening stock created. No fictitious sales were generated.");
    }
  }
}
