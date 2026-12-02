package com.mogada.pos;

import com.mogada.pos.config.PosProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@EnableConfigurationProperties(PosProperties.class)
public class PosApplication {
  public static void main(String[] args) {
    SpringApplication.run(PosApplication.class, args);
  }
}
