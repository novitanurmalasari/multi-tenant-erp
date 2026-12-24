package io.github.novitanurmalasari.erp.mail;

/** Hands a message to the mail server. Replaced in tests by one that keeps the messages. */
public interface MailDelivery {

    void deliver(MailMessage message);
}
