package in.sweatzone.integrations;

import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

@Component
public class RenewalMail {
    private final JavaMailSenderImpl smtp=new JavaMailSenderImpl();
    private final String from;
    private final boolean enabled;

    public RenewalMail(Environment environment, @Value("${TSZ_SMTP_HOST:}") String host, @Value("${TSZ_SMTP_PORT:587}") int port,
                       @Value("${TSZ_SMTP_USER:}") String username, @Value("${TSZ_SMTP_PASSWORD:}") String password,
                       @Value("${TSZ_SMTP_FROM:}") String from) {
        this.from=from;
        enabled=!environment.matchesProfiles("demo") && !host.isBlank() && !username.isBlank() && !password.isBlank() && !from.isBlank();
        smtp.setHost(host);
        smtp.setPort(port);
        smtp.setUsername(username);
        smtp.setPassword(password);
        smtp.setDefaultEncoding("UTF-8");
        var props=smtp.getJavaMailProperties();
        props.setProperty("mail.smtp.auth","true");
        props.setProperty("mail.smtp.starttls.enable","true");
        props.setProperty("mail.smtp.starttls.required","true");
        props.setProperty("mail.smtp.ssl.checkserveridentity","true");
        for(String timeout:List.of("timeout","connectiontimeout","writetimeout"))
            props.setProperty("mail.smtp."+timeout,"6000");
    }

    public boolean enabled(){ return enabled; }

    public static String message(LocalDate expiry) {
        return "Your membership expiry date at The Sweat Zone is "+expiry+
            ". Renew in the member app or visit the front desk. If you already renewed, please disregard this reminder.";
    }

    public void send(String address,LocalDate expiry) {
        if(!enabled) throw new IllegalStateException("Email is disabled");
        var mail=new SimpleMailMessage();
        mail.setFrom(from);
        mail.setTo(address);
        mail.setSubject("The Sweat Zone · Membership reminder");
        mail.setText(message(expiry)+"\n\nTo stop these emails, turn off renewal emails in your profile.");
        smtp.send(mail);
    }
}
