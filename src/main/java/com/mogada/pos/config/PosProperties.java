package com.mogada.pos.config;

import jakarta.validation.constraints.*;
import java.time.ZoneId;
import java.util.Currency;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties("pos")
public class PosProperties {
  @NotBlank
  @Size(max = 100)
  private String storeName = "Mogada Retail";

  @Pattern(regexp = "[A-Z]{3}")
  private String currency = "KES";

  @NotBlank private String zone = "Africa/Nairobi";

  @Pattern(regexp = "[a-zA-Z0-9._-]{3,50}")
  private String adminUsername = "admin";

  private String adminPassword = "";
  private boolean demoData;
  private boolean secureCookies;

  @Min(1)
  @Max(24)
  private int sessionHours = 8;

  public ZoneId zoneId() {
    return ZoneId.of(zone);
  }

  public void validateLocale() {
    zoneId();
    Currency.getInstance(currency);
  }
}
