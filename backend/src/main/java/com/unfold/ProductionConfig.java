package com.unfold;

import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Reject incomplete production configuration before the service accepts traffic. */
@Component
class ProductionConfig {
 ProductionConfig(
  @Value("${unfold.mode}") String mode,
  @Value("${unfold.origin}") String origin,
  @Value("${unfold.admin-email}") String admin,
  @Value("${unfold.support-email}") String support,
  @Value("${spring.mail.host}") String smtpHost,
  @Value("${spring.mail.username:}") String smtpUser,
  @Value("${spring.mail.password:}") String smtpPassword,
  @Value("${spring.mail.properties.mail.smtp.auth:false}") boolean smtpAuth,
  @Value("${spring.mail.properties.mail.smtp.starttls.enable:false}") boolean smtpTls,
  @Value("${SMTP_FROM:hello@unfold.example}") String smtpFrom
 ) {
  if (!mode.equals("production")) return;
  URI url;
  try { url = URI.create(origin); }
  catch (IllegalArgumentException e) { throw new IllegalArgumentException("Production APP_ORIGIN must be a public HTTPS origin", e); }
  if (!"https".equalsIgnoreCase(url.getScheme()) || url.getHost() == null ||
      (url.getRawPath() != null && !url.getRawPath().isEmpty()) || url.getRawQuery() != null ||
      url.getRawFragment() != null || url.getUserInfo() != null ||
      url.getHost().equalsIgnoreCase("localhost"))
   throw new IllegalArgumentException("Production APP_ORIGIN must be a public HTTPS origin");
  if (!mailbox(admin) || !mailbox(support))
   throw new IllegalArgumentException("Production requires ADMIN_EMAIL and SUPPORT_EMAIL");
  if (smtpHost.isBlank() || smtpHost.equalsIgnoreCase("localhost") || smtpHost.equalsIgnoreCase("mailpit") ||
      smtpUser.isBlank() || smtpPassword.isBlank() || !smtpAuth || !smtpTls || !mailbox(smtpFrom))
   throw new IllegalArgumentException("Production requires authenticated STARTTLS SMTP and a verified SMTP_FROM address");
 }

 private static boolean mailbox(String value) {
  return value != null && value.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") &&
   !value.matches("(?i).*\\.(example|test|invalid)$");
 }
}
