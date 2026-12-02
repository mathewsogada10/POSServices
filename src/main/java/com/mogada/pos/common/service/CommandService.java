package com.mogada.pos.common.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mogada.pos.common.exception.BusinessException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.HexFormat;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CommandService {
  private final JdbcTemplate jdbc;
  private final ObjectMapper mapper;

  @Transactional
  public <T> T once(
      String scope, String key, Object request, Class<T> resultType, Supplier<T> action) {
    if (key == null || !key.matches("[a-zA-Z0-9._:-]{8,100}"))
      throw BusinessException.invalid("An Idempotency-Key of 8-100 safe characters is required.");
    String identity = scope + ":" + key;
    jdbc.execute(
        (ConnectionCallback<Void>)
            connection -> {
              try (var statement =
                  connection.prepareStatement(
                      "select pg_advisory_xact_lock(hashtextextended(?, 0))")) {
                statement.setString(1, identity);
                statement.execute();
              }
              return null;
            });
    String fingerprint = hash(json(request));
    var previous =
        jdbc.queryForList(
            "select fingerprint, response from command_result where identity = ?", identity);
    if (!previous.isEmpty()) {
      var row = previous.getFirst();
      if (!fingerprint.equals(row.get("fingerprint")))
        throw BusinessException.conflict(
            "This request key has already been used with different content.");
      try {
        return mapper.readValue((String) row.get("response"), resultType);
      } catch (JsonProcessingException e) {
        throw new IllegalStateException("Stored command response could not be decoded", e);
      }
    }
    T result = action.get();
    jdbc.update(
        "insert into command_result(identity,fingerprint,response,created_at) values (?,?,?,now())",
        identity,
        fingerprint,
        json(result));
    return result;
  }

  private String json(Object value) {
    try {
      return mapper.writeValueAsString(value);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("Command could not be serialized", e);
    }
  }

  public static String hash(String value) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 unavailable", e);
    }
  }
}
