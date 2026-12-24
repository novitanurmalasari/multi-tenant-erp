package io.github.novitanurmalasari.erp.auth;

import io.github.novitanurmalasari.erp.mail.MailMessage;
import io.github.novitanurmalasari.erp.mail.MailProperties;
import io.github.novitanurmalasari.erp.mail.Mailer;
import org.springframework.stereotype.Component;

/**
 * E-mails a one-time link with which a user chooses their password: an invitation for a new
 * user, or a reset link. Nobody else ever sees or chooses the password.
 *
 * <p>The token is in the fragment (after #), which browsers never send to a server, so it
 * does not end up in access logs or Referer headers.
 */
@Component
public class AccountLinks {

    private final AccountTokens tokens;
    private final Mailer mailer;
    private final MailProperties mail;

    AccountLinks(AccountTokens tokens, Mailer mailer, MailProperties mail) {
        this.tokens = tokens;
        this.mailer = mailer;
        this.mail = mail;
    }

    /** @param invitedBy who sent the invitation, for the text of the e-mail */
    public void sendInvitation(AppUser user, String invitedBy) {
        String link = link(tokens.issue(user.getId(), AccountTokens.Purpose.INVITATION));
        String company = user.getTenant().getName();
        mailer.send(new MailMessage(user.getEmail(), "You are invited to " + company + " on Mini ERP", """
                Hello %s,

                %s invited you to %s on Mini ERP as %s.

                Choose your password here (the link works once, for 72 hours):
                %s

                If you did not expect this e-mail, you can ignore it.
                """.formatted(user.getFullName(), invitedBy, company, user.getRole().name().toLowerCase(), link)));
    }

    public void sendPasswordReset(AppUser user) {
        String link = link(tokens.issue(user.getId(), AccountTokens.Purpose.PASSWORD_RESET));
        mailer.send(new MailMessage(user.getEmail(), "Reset your Mini ERP password", """
                Hello %s,

                A new password was requested for your Mini ERP account. Choose it here (the link
                works once, for 1 hour):
                %s

                If you did not ask for this, ignore this e-mail: your password stays as it is.
                """.formatted(user.getFullName(), link)));
    }

    private String link(String token) {
        return mail.link("/set-password#" + token);
    }
}
