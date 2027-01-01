package in.sweatzone;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import in.sweatzone.billing.PaymentLinks;
import in.sweatzone.domain.*;
import in.sweatzone.repo.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:workflows")
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Transactional
class ClubWorkflowsTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepo users;
    @Autowired LeadRepo leads;
    @Autowired GymClassRepo classes;
    @Autowired GatePassRepo passes;
    @Autowired PaymentRepo payments;
    @Autowired RenewalRepo renewals;
    @Autowired MembershipRepo memberships;
    @Autowired Clock clock;
    @MockitoBean PaymentLinks provider;

    private final String owner="9000000000", coach="9000000010", member="9000000001", second="9000000002";
    private final Map<String,String> sessions = new HashMap<>();

    private String auth(String phone) throws Exception {
        if (!sessions.containsKey(phone)) {
            var body = Map.of("phone",phone,"password","demo1234");
            var result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(body))).andExpect(status().isOk());
            sessions.put(phone,"Bearer "+read(result).path("token").asText());
        }
        return sessions.get(phone);
    }

    private JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    private ResultActions call(String phone, MockHttpServletRequestBuilder req, Object body) throws Exception {
        if (phone!=null) req.header("Authorization",auth(phone));
        if (body!=null) req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        return mvc.perform(req);
    }

    private User user(String phone) { return users.findByPhone(phone).orElseThrow(); }
    private String path(String phone) { return "/api/members/"+user(phone).getId(); }

    @Test
    void publicTimetableHasNoRosterAndFiltersStoppedPlans() throws Exception {
        var plan=memberships.findAll().getFirst();
        plan.setActive(false);
        mvc.perform(get("/api/public/club")).andExpect(status().isOk())
            .andExpect(jsonPath("$.plans").isEmpty()).andExpect(jsonPath("$.sessions[0].remaining").exists())
            .andExpect(jsonPath("$.sessions[0].roster").doesNotExist())
            .andExpect(jsonPath("$.sessions[0].trainerId").doesNotExist());
        mvc.perform(get("/api/leads")).andExpect(status().isUnauthorized());
    }

    @Test
    void visitCanBeConvertedOnlyOnceByTheOwner() throws Exception {
        call(null,post("/api/public/leads"),Map.of("name","Test")).andExpect(status().isBadRequest());
        call(null,post("/api/public/leads"),Map.of("name","Test","phone","9999999999","visitDate",
            LocalDate.now(clock).minusDays(1))).andExpect(status().isBadRequest());
        call(null,post("/api/public/leads"),Map.of("name","Test","phone","9999999999","preference","Morning"))
            .andExpect(status().isOk());
        var lead=leads.findAllByOrderByIdDesc().getFirst();
        String url="/api/leads/"+lead.getId()+"/enrol";
        call(coach,post(url),Map.of()).andExpect(status().isForbidden());
        call(owner,post(url),Map.of("trainerId",user(coach).getId())).andExpect(status().isOk())
            .andExpect(jsonPath("$.user.mustChangePassword").value(true)).andExpect(jsonPath("$.user.validUntil").isEmpty());
        assertThat(lead.getStatus()).isEqualTo("JOINED");
        call(owner,post(url),Map.of()).andExpect(status().isBadRequest());
    }

    @Test
    void reservationsAreIdempotentAndWaitlistPromotesInOrder() throws Exception {
        var gymClass=classes.findAll().getFirst();
        gymClass.setCapacity(1);
        String url="/api/classes/"+gymClass.getId()+"/booking?date="+LocalDate.now(clock).plusDays(1);
        for (int i=0;i<2;i++) call(member,put(url),null).andExpect(status().isOk());
        call(second,put(url),null).andExpect(status().isBadRequest());
        call(second,put(url+"&waitlist=true"),null).andExpect(status().isOk());
        call(second,get("/api/classes"),null).andExpect(jsonPath("$[0].waitPosition").value(1))
            .andExpect(jsonPath("$[0].roster").isEmpty());
        call(coach,get("/api/classes"),null).andExpect(jsonPath("$[0].roster[0]").value(user(member).getName()));
        for (int i=0;i<2;i++) call(member,delete(url),null).andExpect(status().isOk());
        call(second,get("/api/classes"),null).andExpect(jsonPath("$[0].mine").value(true))
            .andExpect(jsonPath("$[0].waitPosition").value(0)).andExpect(jsonPath("$[0].booked").value(1));
        call(second,put("/api/classes/"+gymClass.getId()+"/booking?date="+LocalDate.now(clock)),null)
            .andExpect(status().isBadRequest());
    }

    @Test
    void passIsPrivateSingleUseAndAssignmentScoped() throws Exception {
        call(member,post(path(member)+"/attendance"),Map.of()).andExpect(status().isBadRequest());
        var old=read(call(member,post("/api/gate/pass"),null)).path("code").asText();
        var code=read(call(member,post("/api/gate/pass"),null)).path("code").asText();
        var scan=Map.of("code",code);
        call(coach,post("/api/gate/scan"),Map.of("code",old)).andExpect(status().isBadRequest());
        call(member,post("/api/gate/scan"),scan).andExpect(status().isForbidden());
        call(coach,post("/api/gate/scan"),scan).andExpect(status().isOk());
        call(owner,post("/api/gate/scan"),scan).andExpect(status().isBadRequest());
        var other=read(call("9000000004",post("/api/gate/pass"),null)).path("code").asText();
        call(coach,post("/api/gate/scan"),Map.of("code",other)).andExpect(status().isNotFound());
    }

    @Test
    void expiredPassDoesNotCreateAttendance() throws Exception {
        var code=read(call(member,post("/api/gate/pass"),null)).path("code").asText();
        passes.findByCode(code).orElseThrow().setExpiresAt(clock.instant().minusSeconds(1));
        call(owner,post("/api/gate/scan"),Map.of("code",code)).andExpect(status().isBadRequest());
        call("9000000003",post("/api/gate/pass"),null).andExpect(status().isBadRequest());
    }

    @Test
    void coachingUpdatesStayWithTheMemberAndCurrentCoach() throws Exception {
        var url=path(member)+"/journal";
        call(member,post(url),Map.of("message","My session","author","Owner"))
            .andExpect(jsonPath("$.author").value(user(member).getName()));
        call(second,get(url),null).andExpect(status().isNotFound());
        call(coach,get(url),null).andExpect(jsonPath("$[0].message").value("My session"));
        user(member).setTrainerId(null);
        call(coach,get(url),null).andExpect(status().isNotFound());
        call(owner,get(url),null).andExpect(status().isOk());
    }

    @Test
    void duplicateDeskRequestsCreditOnlyOnce() throws Exception {
        var until=user(member).getValidUntil();
        var plan=memberships.findAll().getFirst();
        var payload=Map.of("membershipId",plan.getId(),"requestId",UUID.randomUUID(),"mode","UPI");
        var count=payments.count();
        for(int i=0;i<2;i++) call(owner,post(path(member)+"/payments"),payload).andExpect(status().isOk());
        assertThat(payments.count()).isEqualTo(count+1);
        assertThat(user(member).getValidUntil()).isEqualTo(until.plusMonths(plan.getMonths()));
        call(owner,post(path(second)+"/payments"),payload).andExpect(status().isBadRequest());
    }

    private ObjectNode link(Renewal r) {
        return json.createObjectNode().put("id","plink_Test").put("reference_id",r.getReference())
            .put("amount",r.getRupees()*100L).put("currency","INR").put("status","created")
            .put("short_url","https://rzp.io/test");
    }

    private Renewal startRenewal() throws Exception {
        var plan=memberships.findAll().getFirst();
        when(provider.enabled()).thenReturn(true);
        when(provider.create(any())).thenAnswer(call->link(call.getArgument(0)));
        call(member,post("/api/renewals/"+plan.getId()),null).andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("created"));
        return renewals.findAll().getFirst();
    }

    @Test
    void pendingAndMismatchedAmountsCannotRenew() throws Exception {
        var before=user(member).getValidUntil();
        var r=startRenewal();
        when(provider.fetch(r.getLinkId())).thenReturn(link(r));
        call(member,post("/api/renewals/refresh"),null).andExpect(jsonPath("$.status").value("created"));
        when(provider.fetch(r.getLinkId())).thenReturn(link(r).put("status","paid").put("amount_paid",1));
        call(member,post("/api/renewals/refresh"),null).andExpect(status().isBadRequest());
        assertThat(user(member).getValidUntil()).isEqualTo(before);
        assertThat(r.getPaymentId()).isNull();
    }

    @Test
    void paidWebhookIsIdempotentAndUsesTheOriginalPrice() throws Exception {
        var count=payments.count();
        var before=user(member).getValidUntil();
        var r=startRenewal();
        memberships.findById(r.getMembershipId()).orElseThrow().setPrice(100);
        var paid=link(r).put("status","paid").put("amount_paid",r.getRupees()*100);
        when(provider.fetch(r.getLinkId())).thenReturn(paid);
        var payload=Map.of("event","payment_link.paid","payload",Map.of("payment_link",Map.of("entity",paid)));
        for (int i=0;i<2;i++) call(null,post("/api/public/razorpay/webhook"),payload).andExpect(status().isOk());
        verify(provider,times(2)).verify(any(),isNull());
        verify(provider,times(1)).fetch(any());
        assertThat(payments.count()).isEqualTo(count+1);
        assertThat(payments.findById(r.getPaymentId()).orElseThrow().getAmount()).isEqualTo(1200);
        assertThat(user(member).getValidUntil()).isEqualTo(before.plusMonths(r.getMonths()));
    }

    @Test
    void webhookChecksSignatureAgainstUnmodifiedBytesAndDefaultsOff() throws Exception {
        var disabled=new PaymentLinks("","","");
        assertThat(disabled.enabled()).isFalse();
        assertThatThrownBy(()->disabled.fetch("plink_Example")).isInstanceOf(ResponseStatusException.class);
        var real=new PaymentLinks("test","test","example-test-fixture");
        byte[] raw="{ \"event\": \"payment_link.paid\" }".getBytes(StandardCharsets.UTF_8);
        var mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("example-test-fixture".getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
        var signature=HexFormat.of().formatHex(mac.doFinal(raw));
        assertThatCode(()->real.verify(raw,signature)).doesNotThrowAnyException();
        assertThatThrownBy(()->real.verify(new byte[0],signature)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(()->real.verify(raw,null)).isInstanceOf(ResponseStatusException.class);
    }
}
