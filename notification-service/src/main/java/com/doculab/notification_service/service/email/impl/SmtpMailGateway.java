package com.doculab.notification_service.service.email.impl;

import com.doculab.notification_service.config.EmailProperties;
import com.doculab.notification_service.service.email.EmailMessage;
import com.doculab.notification_service.service.email.MailGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SmtpMailGateway implements MailGateway {

    private final JavaMailSender mailSender;
    private final EmailProperties properties;

    @Override
    public void send(EmailMessage message) {
        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(properties.from());
        mail.setTo(message.to());
        mail.setSubject(message.subject());
        mail.setText(message.body());
        mailSender.send(mail);
    }
}
