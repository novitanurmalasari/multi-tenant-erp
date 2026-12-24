package io.github.novitanurmalasari.erp.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class MailTests {

    private final MailProperties properties = new MailProperties("Mini ERP <no-reply@test>", "https://erp.example/");
    private final MailMessage message = new MailMessage("ana@example.com", "Hello", "Body");

    @Test
    void smtpDeliverySendsFromTheConfiguredAddress() {
        JavaMailSender smtp = mock(JavaMailSender.class);
        StaticListableBeanFactory beans = new StaticListableBeanFactory();
        beans.addBean("mailSender", smtp);
        new SmtpMailDelivery(beans.getBeanProvider(JavaMailSender.class), properties).deliver(message);

        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp).send(sent.capture());
        assertThat(sent.getValue().getFrom()).isEqualTo("Mini ERP <no-reply@test>");
        assertThat(sent.getValue().getTo()).containsExactly("ana@example.com");
        assertThat(sent.getValue().getSubject()).isEqualTo("Hello");
        assertThat(sent.getValue().getText()).isEqualTo("Body");
    }

    @Test
    void withoutAMailServerTheMessageIsLoggedInstead() {
        StaticListableBeanFactory none = new StaticListableBeanFactory();
        assertThatCode(() -> new SmtpMailDelivery(none.getBeanProvider(JavaMailSender.class), properties)
                .deliver(message)).doesNotThrowAnyException();
    }

    @Test
    void linksAreBuiltOnTheBaseUrlWithoutADoubleSlash() {
        assertThat(properties.link("/set-password#abc")).isEqualTo("https://erp.example/set-password#abc");
    }

    @Test
    void inATransactionTheMailWaitsForTheCommit() throws Exception {
        List<MailMessage> delivered = new CopyOnWriteArrayList<>();
        Mailer mailer = new Mailer(delivered::add);
        TransactionSynchronizationManager.initSynchronization();
        try {
            mailer.send(message);
            Thread.sleep(200);
            assertThat(delivered).isEmpty(); // not before the commit
            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        mailer.stop(); // waits for the background delivery
        assertThat(delivered).containsExactly(message);
    }

    @Test
    void aRolledBackTransactionSendsNothing() {
        List<MailMessage> delivered = new CopyOnWriteArrayList<>();
        Mailer mailer = new Mailer(delivered::add);
        TransactionSynchronizationManager.initSynchronization();
        try {
            mailer.send(message);
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        mailer.stop();
        assertThat(delivered).isEmpty();
    }

    @Test
    void aFailingMailServerDoesNotBreakTheCaller() {
        MailDelivery broken = mock(MailDelivery.class);
        doThrow(new MailSendException("connection refused")).when(broken).deliver(any());
        Mailer mailer = new Mailer(broken);
        assertThatCode(() -> mailer.send(message)).doesNotThrowAnyException();
        mailer.stop();
        verify(broken).deliver(message);
    }

    @Test
    void theRequestContextGoesAlongToTheBackgroundDelivery() {
        List<String> seen = new CopyOnWriteArrayList<>();
        Mailer mailer = new Mailer(sent -> seen.add(MDC.get("requestId") + "/" + MDC.get("tenantId")));
        MDC.put("requestId", "req-12345678");
        MDC.put("tenantId", "t-1");
        try {
            mailer.send(message);
        } finally {
            MDC.clear();
        }
        mailer.stop();
        assertThat(seen).containsExactly("req-12345678/t-1");
    }
}
