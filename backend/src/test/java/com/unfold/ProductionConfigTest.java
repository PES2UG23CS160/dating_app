package com.unfold;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProductionConfigTest {
 private ProductionConfig settings(String mode, String origin, String host, boolean tls) {
  return new ProductionConfig(mode, origin, "moderator@unfold.in", "support@unfold.in",
   host, "smtp-user", "smtp-secret", true, tls, "hello@unfold.in");
 }
 @Test void acceptsConfiguredProduction() {
  assertDoesNotThrow(() -> settings("production", "https://unfold.example.com", "smtp.provider.net", true));
 }
 @Test void rejectsInsecureOriginAndLocalEmail() {
  assertThrows(IllegalArgumentException.class, () -> settings("production", "http://unfold.example.com", "smtp.provider.net", true));
  assertThrows(IllegalArgumentException.class, () -> settings("production", "https://unfold.example.com/path", "smtp.provider.net", true));
  assertThrows(IllegalArgumentException.class, () -> settings("production", "https://unfold.example.com", "localhost", true));
  assertThrows(IllegalArgumentException.class, () -> settings("production", "https://unfold.example.com", "smtp.provider.net", false));
 }
 @Test void leavesLocalDemoAvailable() {
  assertDoesNotThrow(() -> new ProductionConfig("demo", "http://localhost:5173", "", "", "localhost", "", "", false, false, "hello@unfold.example"));
 }
}
