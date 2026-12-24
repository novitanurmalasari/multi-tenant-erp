package io.github.novitanurmalasari.erp;

import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.concurrent.ConcurrentLinkedQueue;

import io.github.novitanurmalasari.erp.mail.MailDelivery;
import io.github.novitanurmalasari.erp.mail.MailMessage;

/** Keeps sent e-mails instead of delivering them, so tests can open the links in them. */
public class RecordingMailDelivery implements MailDelivery {

    private final ConcurrentLinkedQueue<MailMessage> sent = new ConcurrentLinkedQueue<>();

    @Override
    public void deliver(MailMessage message) {
        sent.add(message);
    }

    /** Takes the oldest e-mail to the address, waiting a little: e-mails go out in the background. */
    public MailMessage take(String to) throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
        while (Instant.now().isBefore(deadline)) {
            for (Iterator<MailMessage> it = sent.iterator(); it.hasNext();) {
                MailMessage message = it.next();
                if (message.to().equalsIgnoreCase(to)) {
                    it.remove();
                    return message;
                }
            }
            Thread.sleep(20);
        }
        throw new AssertionError("No e-mail to " + to);
    }

    /** True if no e-mail to the address arrives within a short while. */
    public boolean noneTo(String to) throws InterruptedException {
        Thread.sleep(300);
        return sent.stream().noneMatch(message -> message.to().equalsIgnoreCase(to));
    }
}
