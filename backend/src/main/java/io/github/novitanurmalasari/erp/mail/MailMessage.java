package io.github.novitanurmalasari.erp.mail;

/** A plain-text e-mail. */
public record MailMessage(String to, String subject, String body) {
}
