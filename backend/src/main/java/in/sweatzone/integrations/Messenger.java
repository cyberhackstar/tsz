package in.sweatzone.integrations;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** The approved utility template takes one positional body parameter, the expiry date. */
@Component
public class Messenger {
    private final RestClient client;
    private final String template;
    private final String language;
    private final String endpoint;
    private final String otpTemplate;

    public Messenger(Environment environment, @Value("${TSZ_WA_TOKEN:}") String token,
                     @Value("${TSZ_WA_VERSION:}") String version, @Value("${TSZ_WA_PHONE_ID:}") String phone,
                     @Value("${TSZ_WA_TEMPLATE:}") String template, @Value("${TSZ_WA_LANGUAGE:en}") String language,
                     @Value("${TSZ_WA_ENABLED:false}") boolean enabled,
                     @Value("${TSZ_OTP_TEMPLATE:}") String otpTemplate) {
        this.otpTemplate=otpTemplate;
        this.template=template;
        this.language=language;
        var live=enabled && !environment.matchesProfiles("demo");
        if(live && (token.isBlank() || !version.matches("v[0-9]+[.][0-9]+") || !phone.matches("[0-9]+")
                || !template.matches("[a-z0-9_]+") || language.isBlank())) throw new IllegalStateException("Complete the TSZ_WA settings");
        if(live && !otpTemplate.matches("[a-z0-9_]*")) throw new IllegalStateException("Check TSZ_OTP_TEMPLATE");
        endpoint="https://graph.facebook.com/"+version+"/"+phone+"/messages";
        client=live ? provider(token):null;
    }

    static RestClient provider(String token) {
        var http=new SimpleClientHttpRequestFactory();
        http.setConnectTimeout(Duration.ofSeconds(4));
        http.setReadTimeout(Duration.ofSeconds(14));
        return RestClient.builder().requestFactory(http).defaultHeader("Authorization","Bearer "+token).build();
    }

    public boolean enabled() {return client!=null;}

    public boolean otpEnabled() {return client!=null && !otpTemplate.isBlank();}

    /** A WhatsApp authentication template takes the code in the body and again in its copy-code button. */
    public boolean sendOtp(String phone,String code) {
        var text=List.of(Map.of("type","text","text",code));
        var components=List.of(Map.of("type","body","parameters",text),
            Map.of("type","button","sub_type","url","index","0","parameters",text));
        return deliver(phone,otpTemplate,components);
    }

    public boolean send(String phone,LocalDate expiry) {
        var date=Map.of("type","text","text",expiry.toString());
        var body=Map.of("type","body","parameters",List.of(date));
        return deliver(phone,template,List.of(body));
    }

    private boolean deliver(String phone,String name,List<?> components) {
        var fields=Map.of("name",name,"language",Map.of("code",language),"components",components);
        var response=client.post().uri(endpoint).body(Map.of("messaging_product","whatsapp","to","91"+phone,
            "type","template","template",fields)).retrieve().body(JsonNode.class);
        return response!=null && !response.at("/messages/0/id").asText("").isBlank();
    }
}
