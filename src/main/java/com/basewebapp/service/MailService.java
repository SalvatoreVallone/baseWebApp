package com.basewebapp.service;

import com.basewebapp.domain.User;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import tech.jhipster.config.JHipsterProperties;

/**
 * Service for sending emails asynchronously.
 * <p>
 * We use the {@link Async} annotation to send emails asynchronously.
 */
@Service
public class MailService {

    private static final Logger LOG = LoggerFactory.getLogger(MailService.class);

    private static final String USER = "user";

    private static final String BASE_URL = "baseUrl";

    private final JHipsterProperties jHipsterProperties;

    private final JavaMailSender javaMailSender;

    private final MessageSource messageSource;

    private final SpringTemplateEngine templateEngine;

    private final SupportedLanguages supportedLanguages;

    public MailService(
        JHipsterProperties jHipsterProperties,
        JavaMailSender javaMailSender,
        MessageSource messageSource,
        SpringTemplateEngine templateEngine,
        SupportedLanguages supportedLanguages
    ) {
        this.jHipsterProperties = jHipsterProperties;
        this.javaMailSender = javaMailSender;
        this.messageSource = messageSource;
        this.templateEngine = templateEngine;
        this.supportedLanguages = supportedLanguages;
    }

    /**
     * Sends an email in the background. A failed delivery is only logged: the caller does not know about it.
     *
     * @param to the address of the recipient.
     * @param subject the subject.
     * @param content the body, text or HTML.
     * @param isMultipart true to allow attachments and inline images.
     * @param isHtml true if the body is HTML.
     */
    @Async
    public void sendEmail(String to, String subject, String content, boolean isMultipart, boolean isHtml) {
        sendEmailSync(to, subject, content, isMultipart, isHtml);
    }

    /**
     * Sends an email and waits for the mail server. A failed delivery is logged and not thrown again.
     *
     * @param to the address of the recipient.
     * @param subject the subject.
     * @param content the body, text or HTML.
     * @param isMultipart true to allow attachments and inline images.
     * @param isHtml true if the body is HTML.
     */
    private void sendEmailSync(String to, String subject, String content, boolean isMultipart, boolean isHtml) {
        // B11: il contenuto non va nei log: ha il link con la chiave di attivazione o di reset. Vedi docs/sicurezza.md §5.2.
        LOG.debug("Send email[multipart '{}' and html '{}'] to '{}' with subject '{}'", isMultipart, isHtml, to, subject);

        // Prepare message using a Spring helper
        MimeMessage mimeMessage = javaMailSender.createMimeMessage();
        try {
            MimeMessageHelper message = new MimeMessageHelper(mimeMessage, isMultipart, StandardCharsets.UTF_8.name());
            message.setTo(to);
            message.setFrom(jHipsterProperties.getMail().getFrom());
            message.setSubject(subject);
            message.setText(content, isHtml);
            javaMailSender.send(mimeMessage);
            LOG.debug("Sent email to User '{}'", to);
        } catch (MailException | MessagingException e) {
            LOG.warn("Email could not be sent to user '{}'", to, e);
        }
    }

    /**
     * Sends in the background an email written from a template, in the language of the user or, if the application does not have
     * it, in the default one. Nothing is sent to a user without an email.
     *
     * @param user the recipient, available in the template as {@code user}.
     * @param templateName the Thymeleaf template, for example {@code mail/activationEmail}.
     * @param titleKey the message key of the subject.
     */
    @Async
    public void sendEmailFromTemplate(User user, String templateName, String titleKey) {
        sendEmailFromTemplateSync(user, templateName, titleKey);
    }

    /**
     * Writes the email from the template and sends it, waiting for the mail server.
     *
     * @param user the recipient; without an email nothing is sent.
     * @param templateName the Thymeleaf template.
     * @param titleKey the message key of the subject.
     */
    private void sendEmailFromTemplateSync(User user, String templateName, String titleKey) {
        if (user.getEmail() == null) {
            LOG.debug("Email doesn't exist for user '{}'", user.getLogin());
            return;
        }
        Locale locale = Locale.forLanguageTag(supportedLanguages.resolve(user.getLangKey()));
        Context context = new Context(locale);
        context.setVariable(USER, user);
        context.setVariable(BASE_URL, jHipsterProperties.getMail().getBaseUrl());
        String content = templateEngine.process(templateName, context);
        String subject = messageSource.getMessage(titleKey, null, locale);
        sendEmailSync(user.getEmail(), subject, content, false, true);
    }

    /**
     * Sends in the background the link to activate a registration.
     *
     * @param user the user just registered, with its activation key.
     */
    @Async
    public void sendActivationEmail(User user) {
        LOG.debug("Sending activation email to '{}'", user.getEmail());
        sendEmailFromTemplateSync(user, "mail/activationEmail", "email.activation.title");
    }

    /**
     * Sends in the background, to a user created by an administrator, the link to choose the password.
     *
     * @param user the user just created, with its reset key.
     */
    @Async
    public void sendCreationEmail(User user) {
        LOG.debug("Sending creation email to '{}'", user.getEmail());
        sendEmailFromTemplateSync(user, "mail/creationEmail", "email.activation.title");
    }

    /**
     * Sends in the background the link to choose a new password.
     *
     * @param user the user who asked for the reset, with its reset key.
     */
    @Async
    public void sendPasswordResetMail(User user) {
        LOG.debug("Sending password reset email to '{}'", user.getEmail());
        sendEmailFromTemplateSync(user, "mail/passwordResetEmail", "email.reset.title");
    }
}
