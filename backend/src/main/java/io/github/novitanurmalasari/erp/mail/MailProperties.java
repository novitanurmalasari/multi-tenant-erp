package io.github.novitanurmalasari.erp.mail;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param from    sender address
 * @param baseUrl address of the web app, for the links in the e-mails
 */
@Validated
@ConfigurationProperties("app.mail")
public record MailProperties(@NotBlank String from, @NotBlank String baseUrl) {

    /** The base URL without a trailing slash. */
    public String link(String path) {
        return baseUrl.replaceAll("/+$", "") + path;
    }
}
