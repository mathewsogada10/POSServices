package com.mogada.pos.config;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

@Controller
@RequiredArgsConstructor
public class WebController {
  private final PosProperties properties;

  @GetMapping({
    "/",
    "/dashboard",
    "/checkout",
    "/inventory",
    "/purchasing",
    "/till",
    "/sales",
    "/reports",
    "/team",
    "/settings"
  })
  String app() {
    return "forward:/index.html";
  }

  @ResponseBody
  @GetMapping("/api/settings")
  Map<String, Object> settings() {
    return Map.of(
        "storeName",
        properties.getStoreName(),
        "currency",
        properties.getCurrency(),
        "timeZone",
        properties.getZone(),
        "taxMode",
        "EXCLUSIVE",
        "costMethod",
        "MOVING_WEIGHTED_AVERAGE",
        "offlineSales",
        false,
        "electronicPayments",
        "EXTERNAL_TERMINAL_RECORDING");
  }
}
