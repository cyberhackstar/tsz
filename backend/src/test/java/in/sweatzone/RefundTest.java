package in.sweatzone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.sweatzone.repo.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:refunds")
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Transactional
class RefundTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepo users;
    @Autowired PaymentRepo payments;
    @Autowired MembershipRepo memberships;

    private String token(String phone) throws Exception {
        var res = send(null, "/api/auth/login", Map.of("phone", phone, "password", "demo1234"));
        return "Bearer " + read(res).path("token").asText();
    }

    private ResultActions send(String auth, String url, Object body) throws Exception {
        var req = post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        if (auth != null) req.header("Authorization", auth);
        return mvc.perform(req);
    }

    private JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    @Test
    void ownerRefundsOnceAndTheAddedDaysAreRemoved() throws Exception {
        var owner = token("9000000000");
        var member = users.findByPhone("9000000001").orElseThrow();
        var before = member.getValidUntil();
        var plan = memberships.findAll().getFirst();
        var paid = read(send(owner, "/api/members/" + member.getId() + "/payments",
            Map.of("membershipId", plan.getId(), "mode", "Cash", "requestId", UUID.randomUUID()))
            .andExpect(status().isOk()));
        assertThat(member.getValidUntil()).isAfter(before);
        var url = "/api/payments/" + paid.path("id").asLong() + "/refund";
        var reason = Map.of("reason", "Paid twice");
        send(token("9000000001"), url, reason).andExpect(status().isForbidden());
        var entry = read(send(owner, url, reason).andExpect(status().isOk()));
        assertThat(entry.path("amount").asInt()).isEqualTo(-paid.path("amount").asInt());
        assertThat(member.getValidUntil()).isEqualTo(before);
        send(owner, url, reason).andExpect(status().isBadRequest());
        send(owner, "/api/payments/" + entry.path("id").asLong() + "/refund", reason).andExpect(status().isBadRequest());
    }
}
