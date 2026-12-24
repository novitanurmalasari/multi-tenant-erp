package io.github.novitanurmalasari.erp.mail;

import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Sends e-mail in the background, once the current transaction has committed:
 * <ul>
 * <li>an invitation for a user whose creation rolls back is never sent;</li>
 * <li>a slow or unavailable mail server neither slows the request down nor undoes the
 * action (the failure is logged, and the link can be sent again);</li>
 * <li>"forgot password" answers equally fast whether or not a mail goes out.</li>
 * </ul>
 */
@Component
public class Mailer {

    private static final Logger log = LoggerFactory.getLogger(Mailer.class);

    private final MailDelivery delivery;
    private final ExecutorService background = Executors.newVirtualThreadPerTaskExecutor();

    Mailer(MailDelivery delivery) {
        this.delivery = delivery;
    }

    public void send(MailMessage message) {
        // The request id, user and tenant go along, so the delivery log lines belong to the request.
        Map<String, String> context = MDC.getCopyOfContextMap();
        Runnable task = () -> deliver(message, context);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    background.execute(task);
                }
            });
        } else {
            background.execute(task);
        }
    }

    private void deliver(MailMessage message, Map<String, String> context) {
        if (context != null) {
            MDC.setContextMap(context);
        }
        try {
            delivery.deliver(message);
            log.info("Sent \"{}\" to {}", message.subject(), message.to());
        } catch (RuntimeException e) {
            log.error("Could not send \"{}\" to {}", message.subject(), message.to(), e);
        } finally {
            MDC.clear();
        }
    }

    @PreDestroy
    void stop() {
        background.close(); // waits for messages still being sent
    }
}
