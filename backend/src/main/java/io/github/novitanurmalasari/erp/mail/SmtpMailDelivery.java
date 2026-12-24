package io.github.novitanurmalasari.erp.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Sends through SMTP when a mail server is configured (spring.mail.host; MailHog in docker
 * compose). Without one, for example when the backend runs alone on a laptop, the message is
 * written to the log instead, so the link in it can still be used.
 */
@Component
class SmtpMailDelivery implements MailDelivery {

    private static final Logger log = LoggerFactory.getLogger(SmtpMailDelivery.class);

    private final ObjectProvider<JavaMailSender> sender;
    private final MailProperties properties;

    SmtpMailDelivery(ObjectProvider<JavaMailSender> sender, MailProperties properties) {
        this.sender = sender;
        this.properties = properties;
    }

    @Override
    public void deliver(MailMessage message) {
        JavaMailSender smtp = sender.getIfAvailable();
        if (smtp == null) {
            log.warn("No mail server configured (spring.mail.host). Mail to {}: {}\n{}", message.to(),
                    message.subject(), message.body());
            return;
        }
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(properties.from());
        mail.setTo(message.to());
        mail.setSubject(message.subject());
        mail.setText(message.body());
        smtp.send(mail);
    }
}
