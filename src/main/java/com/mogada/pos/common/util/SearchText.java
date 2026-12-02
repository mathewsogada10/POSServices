package com.mogada.pos.common.util;

import java.util.Locale;

public final class SearchText {
  private SearchText() {}

  public static String containsPattern(String value) {
    return "%"
        + value.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_")
        + "%";
  }
}
