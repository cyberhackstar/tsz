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
    @Autowired ExpenseRepo expenses;
    @Autowired in.sweatzone.integrations.Reminders reminders;
    @MockitoBean in.sweatzone.integrations.Messenger messenger;
    @MockitoBean in.sweatzone.integrations.Planner planner;

    @Test
    void attributionFollowsTheLeadAndHistoricalBranchEvenAfterTransfer() throws Exception {
        var branch=read(call(owner,post("/api/branches"),Map.of("name","North","address","Test studio","phone","9777777777"))
            .andExpect(status().isOk())).get("id").asLong();
        call(null,post("/api/public/leads"),Map.of("name","North visitor","phone","9999999998","source","open-day","branchId",branch))
            .andExpect(status().isOk());
        var lead=leads.findAllByOrderByIdDesc().getFirst();
        call(owner,post("/api/leads/"+lead.getId()+"/enrol"),Map.of("trainerId",user(coach).getId())).andExpect(status().isOk());
        var uid=lead.getMemberId();
        call(owner,post("/api/members/"+uid+"/payments"),Map.of("membershipId",memberships.findAll().getFirst().getId(),
            "requestId",UUID.randomUUID(),"mode","Card")).andExpect(status().isOk());
        var receipt=payments.findByMemberIdOrderByIdDesc(uid).getFirst();
        users.findById(uid).orElseThrow().setBranchId(1L);
        users.findById(uid).orElseThrow().setTrainerId(null);
        assertThat(receipt.getBranchId()).isEqualTo(branch);
        assertThat(receipt.getCoachId()).isEqualTo(user(coach).getId());
        call(owner,get("/api/business?days=30"),null).andExpect(status().isOk())
            .andExpect(jsonPath("$.locations[1].channels[0].channel").value("open-day"))
            .andExpect(jsonPath("$.locations[1].channels[0].paid").value(1))
            .andExpect(jsonPath("$.locations[1].collected").value(1200));
        call(member,get("/api/business"),null).andExpect(status().isForbidden());
        call(coach,post("/api/branches"),Map.of("name","Test","address","West","phone","9888888888")).andExpect(status().isForbidden());
    }

    @Test
    void followUpOutcomesAreOwnerOnlyAndSynchroniseWithTheLead() throws Exception {
        var lead=leads.findAllByOrderByIdDesc().getFirst();
        var url="/api/business/contacts/LEAD/"+lead.getId();
        var next=LocalDate.now(clock).plusDays(3);
        var form=Map.of("outcome","SPOKE","next",next,"note","Visit after work");
        call(coach,post(url),form).andExpect(status().isForbidden());
        call(owner,post(url),form).andExpect(status().isOk());
        assertThat(lead.getFollowUp()).isEqualTo(next);
        assertThat(lead.getStatus()).isEqualTo("CONTACTED");
        call(owner,get(url),null).andExpect(jsonPath("$[0].note").value("Visit after work"));
        call(owner,post(url),Map.of("outcome","SPOKE","next",LocalDate.now(clock))).andExpect(status().isBadRequest());
        call(owner,get("/api/control"),null).andExpect(status().isOk()).andExpect(jsonPath("$.events[0].status").value(400));
        call(member,get("/api/control"),null).andExpect(status().isForbidden());
    }

    @Test
    void payrollIsClosedMonthOnlyAndCreatesExactlyOneLockedExpense() throws Exception {
        var month=YearMonth.now(clock).minusMonths(1);
        var id=user(coach).getId();
        var p=new Payment();
        p.setMemberId(user(member).getId());
        p.setCoachId(id);
        p.setAmount(1055);
        p.setPaidOn(month.atDay(1));
        payments.save(p);
        var before=expenses.count();
        var url="/api/payroll/"+id;
        var preview=read(call(owner,get("/api/payroll?period="+month),null).andExpect(status().isOk())).get(0);
        var sales=preview.path("sales").asLong();
        assertThat(sales).isGreaterThanOrEqualTo(1055);
        var body=new HashMap<String,Object>(Map.of("basePay",10000,"rate",10,"period",month,"expectedSales",sales));
        call(coach,post(url),body).andExpect(status().isForbidden());
        var run=read(call(owner,post(url),body).andExpect(status().isOk()));
        assertThat(run.get("commission").asInt()).isEqualTo((int)Math.round(sales*0.1));
        call(owner,post(url),body).andExpect(status().isBadRequest());
        call(owner,delete("/api/expenses/"+run.get("expenseId").asLong()),null).andExpect(status().isBadRequest());
        body.put("period",YearMonth.now(clock));
        call(owner,post(url),body).andExpect(status().isBadRequest());
        assertThat(expenses.count()).isEqualTo(before+1);
        call(coach,get("/api/payroll/mine"),null).andExpect(jsonPath("$[0].basePay").value(10000));
        call(member,get("/api/payroll/mine"),null).andExpect(status().isForbidden());
    }

    @Test
    void gatewayNeedsCurrentKeyAndBadgeAndDoesNotRepeatCheckIns() throws Exception {
        var url="/api/control/terminals/1";
        var issue="/api/control/badges/"+user(member).getId();
        var terminal="/api/public/terminal/check-in";
        var key=read(call(owner,post(url),null)).path("value").asText();
        var badge=read(call(owner,post(issue),null)).path("value").asText();
        var body=Map.of("badge",badge);
        call(null,post(terminal),body).andExpect(status().isUnauthorized());
        call(null,post(terminal).header("X-TSZ-Terminal",key),body).andExpect(status().isOk());
        call(null,post(terminal).header("X-TSZ-Terminal",key),body).andExpect(status().isBadRequest());
        call(owner,delete(url),null).andExpect(status().isOk());
        call(null,post(terminal).header("X-TSZ-Terminal",key),body).andExpect(status().isUnauthorized());
        call(null,get("/api/public/club"),null).andExpect(jsonPath("$.branches[0].deviceHash").doesNotExist());
        call(coach,post(issue),null).andExpect(status().isForbidden());
    }

    @Test
    void matchingUsesConsentAndOnlyReturnsAnEditableClubPlan() throws Exception {
        var url=path(member)+"/suggest?type=WORKOUT&ai=true";
        call(coach,post(url),null).andExpect(status().isOk()).andExpect(jsonPath("$.template.title").value("Strength · three day split"));
        verifyNoInteractions(planner);
        call(member,put("/api/routine"),Map.of("weeklyGoal",2,"aiConsent",true)).andExpect(status().isOk());
        when(planner.choose(any())).thenReturn(OptionalInt.of(0));
        call(coach,post(url),null).andExpect(jsonPath("$.method").value("AI match"));
        verify(planner).choose(any());
        call(member,post(url),null).andExpect(status().isForbidden());
        call(coach,post(path("9000000004")+"/suggest?type=DIET"),null).andExpect(status().isNotFound());
        call(member,get(path(member)+"/plans"),null).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void reminderIsOptInAndNeverResubmittedEvenAfterAnUncertainResponse() throws Exception {
        when(messenger.enabled()).thenReturn(true);
        var date=LocalDate.now(clock).plusDays(3);
        user(member).setValidUntil(date);
        user(second).setValidUntil(date);
        call(member,put("/api/routine"),Map.of("weeklyGoal",4,"reminders",true)).andExpect(status().isOk());
        when(messenger.send(member,date)).thenThrow(new IllegalStateException("timeout"));
        reminders.remind();
        reminders.remind();
        verify(messenger,times(1)).send(member,date);
        verify(messenger,never()).send(second,date);
        call(owner,get("/api/deliveries"),null).andExpect(jsonPath("$.recent[0].state").value("CHECK"));
        call(owner,post("/api/control/sessions/"+user(member).getId()),null).andExpect(status().isOk());
        call(member,get("/api/routine"),null).andExpect(status().isUnauthorized());
    }
    @Autowired AppointmentRepo appointments;
    @Autowired SessionPackRepo packs;

    @Test
    void trainingSaleIsSeparateFromDuesAndCreditIsRestoredOnce() throws Exception {
        var m=user(member);
        var until=m.getValidUntil();
        var slot=appointments.findAll().getFirst();
        var date=LocalDate.now(clock);
        var sale=Map.of("count",4,"mode","UPI","requestId",UUID.randomUUID(),"amount",6000,"expiresOn",date.plusDays(15));
        String url="/api/training/packs/"+m.getId();
        var before=payments.count();
        var slotUrl="/api/training/slots/"+slot.getId();
        call(member,put(slotUrl),null).andExpect(status().isBadRequest());
        call(coach,post(url),sale).andExpect(status().isForbidden());
        for(int i=0;i<2;i++)call(owner,post(url),sale).andExpect(status().isOk());
        assertThat(payments.count()).isEqualTo(before+1);
        assertThat(m.getValidUntil()).isEqualTo(until);
        assertThat(payments.latest().stream().noneMatch(Payment::isTraining)).isTrue();
        for(int i=0;i<2;i++)call(member,put(slotUrl),null).andExpect(status().isOk());
        appointments.flush();
        long revision=slot.getRevision();
        assertThat(packs.findAll().getFirst().getRemaining()).isEqualTo(3);
        call(second,get("/api/training"),null).andExpect(jsonPath("$.slots.length()").value(2));
        call(second,delete(slotUrl+"?revision="+revision),null).andExpect(status().isNotFound());
        call(member,delete(slotUrl+"?revision="+revision),null).andExpect(status().isOk());
        appointments.flush();
        assertThat(packs.findAll().getFirst().getRemaining()).isEqualTo(4);
        call(member,put(slotUrl),null).andExpect(status().isOk());
        appointments.flush();
        call(coach,delete(slotUrl+"?revision="+revision),null).andExpect(status().isBadRequest());
        assertThat(packs.findAll().getFirst().getRemaining()).isEqualTo(3);
    }

    @Test
    void coachesCannotPublishOverlappingGroupAndPrivateSessions() throws Exception {
        var tomorrow=LocalDate.now(clock).plusDays(1);
        call(coach,post("/api/training/slots"),Map.of("date",tomorrow,"hour",6)).andExpect(status().isBadRequest());
        call(owner,post("/api/classes"),Map.of("name","Clash","capacity",5,"dayOfWeek",tomorrow.getDayOfWeek(),
            "startTime","10:30","trainerId",user(coach).getId())).andExpect(status().isBadRequest());
        call(member,post("/api/training/slots"),Map.of("date",tomorrow,"hour",11)).andExpect(status().isForbidden());
        call(coach,post("/api/training/slots"),Map.of("date",tomorrow,"hour",11)).andExpect(status().isOk());
    }
    private static final String BENEFITS="/api/benefits", PAUSES=BENEFITS+"/pauses";

    @Test
    void aPauseProtectsAccessAndReturnsUnusedDaysWhenResumed() throws Exception {
        var today=LocalDate.now(clock);
        var original=user(member).getValidUntil();
        var period=Map.of("startsOn",today,"endsOn",today.plusDays(1));
        call(member,post("/api/gate/pass"),null).andExpect(status().isOk());
        call(member,post(PAUSES),Map.of("startsOn",today,"endsOn",today.plusDays(14))).andExpect(status().isBadRequest());
        call(member,post(PAUSES),Map.of("startsOn",today.minusDays(1),"endsOn",today)).andExpect(status().isBadRequest());
        var id=read(call(member,post(PAUSES),period).andExpect(status().isOk())).path("id").asLong();
        var url=PAUSES+"/"+id;
        call(member,post(PAUSES),period).andExpect(status().isBadRequest());
        call(second,delete(url),null).andExpect(status().isNotFound());
        call(coach,get(BENEFITS+"/desk"),null).andExpect(status().isForbidden());
        var approval=Map.of("state","APPROVED");
        call(member,post(url+"/review"),approval).andExpect(status().isForbidden());
        call(owner,post(url+"/review"),approval).andExpect(status().isOk());
        call(owner,post(url+"/review"),approval).andExpect(status().isBadRequest());
        assertThat(user(member).getValidUntil()).isEqualTo(original.plusDays(2));
        assertThat(passes.existsById(user(member).getId())).isFalse();
        call(member,get(BENEFITS+"/mine"),null).andExpect(jsonPath("$.requests[0].state").value("ACTIVE"));
        call(owner,get("/api/dashboard"),null).andExpect(jsonPath("$.paused").value(1));
        call(member,post("/api/gate/pass"),null).andExpect(status().isBadRequest());
        call(coach,post(path(member)+"/attendance"),null).andExpect(status().isBadRequest());
        call(member,put("/api/classes/"+classes.findAll().getFirst().getId()+"/booking?date="+today.plusDays(1)),null)
            .andExpect(status().isBadRequest());
        call(member,post(BENEFITS+"/invite"),null).andExpect(status().isBadRequest());
        call(owner,post(url+"/resume"),null).andExpect(status().isOk());
        call(owner,post(url+"/resume"),null).andExpect(status().isBadRequest());
        assertThat(user(member).getValidUntil()).isEqualTo(original);
        call(member,post("/api/gate/pass"),null).andExpect(status().isOk());
        call(owner,post(path(member)+"/attendance"),null).andExpect(status().isOk());
        call(member,post(PAUSES),period).andExpect(status().isBadRequest());
    }

    @Test
    void classConflictIsCheckedAgainAtApprovalAndWithdrawalsAreFinal() throws Exception {
        var day=LocalDate.now(clock).plusDays(1);
        var period=Map.of("startsOn",day,"endsOn",day);
        var id=read(call(member,post(PAUSES),period).andExpect(status().isOk())).path("id").asLong();
        var url="/api/classes/"+classes.findAll().getFirst().getId()+"/booking?date="+day;
        call(member,put(url),null).andExpect(status().isOk());
        call(owner,post(PAUSES+"/"+id+"/review"),Map.of("state","APPROVED")).andExpect(status().isBadRequest());
        call(member,delete(PAUSES+"/"+id),null).andExpect(status().isOk());
        call(member,post(PAUSES),period).andExpect(status().isBadRequest());
        call(member,delete(url),null).andExpect(status().isOk());
        call(owner,post(PAUSES+"/"+id+"/review"),Map.of("state","APPROVED")).andExpect(status().isBadRequest());
        call(member,post(PAUSES),period).andExpect(status().isOk());
    }

    @Test
    void privateTrainingAndPausesCannotOverlapInEitherOrder() throws Exception {
        var slot=appointments.findAll().getFirst();
        var day=slot.getStartsAt().toLocalDate();
        var period=Map.of("startsOn",day,"endsOn",day);
        var sale=Map.of("count",2,"mode","UPI","requestId",UUID.randomUUID(),"amount",2000,"expiresOn",day);
        call(owner,post("/api/training/packs/"+user(member).getId()),sale).andExpect(status().isOk());
        var url="/api/training/slots/"+slot.getId();
        call(member,put(url),null).andExpect(status().isOk());
        call(member,post(PAUSES),period).andExpect(status().isBadRequest());
        appointments.flush();
        call(member,delete(url+"?revision="+slot.getRevision()),null).andExpect(status().isOk());
        var id=read(call(member,post(PAUSES),period).andExpect(status().isOk())).path("id").asLong();
        call(owner,post(PAUSES+"/"+id+"/review"),Map.of("state","APPROVED")).andExpect(status().isOk());
        call(member,put(url),null).andExpect(status().isBadRequest());
        assertThat(packs.findAll().getFirst().getRemaining()).isEqualTo(2);
    }

    @Test
    void onlyPaidReferralsEarnTheOriginalOfferExactlyOnce() throws Exception {
        var until=user(member).getValidUntil();
        var before=read(call(owner,get(BENEFITS+"/desk"),null)).path("rules");
        var code=read(call(member,post(BENEFITS+"/invite"),null)).path("code").asText();
        assertThat(code).hasSize(36);
        call(null,post("/api/public/leads"),Map.of("name","New visitor","phone","9999999998","invite",code))
            .andExpect(status().isOk());
        var lead=leads.findAllByOrderByIdDesc().getFirst();
        assertThat(lead.getSource()).isEqualTo("Member invite");
        var rules=Map.of("pauseDays",0,"referralDays",3,"version",before.path("version").asLong());
        call(coach,put(BENEFITS+"/rules"),rules).andExpect(status().isForbidden());
        call(owner,put(BENEFITS+"/rules"),rules).andExpect(status().isOk());
        call(owner,put(BENEFITS+"/rules"),rules).andExpect(status().isBadRequest());
        var credit=BENEFITS+"/referrals/"+lead.getId()+"/credit";
        call(owner,post(credit),null).andExpect(status().isBadRequest());
        call(owner,post("/api/leads/"+lead.getId()+"/enrol"),Map.of()).andExpect(status().isOk());
        call(owner,post(credit),null).andExpect(status().isBadRequest());
        var payload=Map.of("membershipId",memberships.findAll().getFirst().getId(),"requestId",UUID.randomUUID(),"mode","UPI");
        call(owner,post("/api/members/"+lead.getMemberId()+"/payments"),payload).andExpect(status().isOk());
        var original=payments.findByMemberIdOrderByIdDesc(lead.getMemberId()).getFirst();
        call(owner,get("/api/dashboard"),null).andExpect(jsonPath("$.rewards").value(1));
        call(owner,get(BENEFITS+"/desk"),null).andExpect(jsonPath("$.referrals[0].state").value("PAID"))
            .andExpect(jsonPath("$.referrals[0].receipt.id").value(original.getId()))
            .andExpect(jsonPath("$.referrals[0].receipt.amount").value(original.getAmount()));
        var count=payments.count();
        call(member,post(credit),null).andExpect(status().isForbidden());
        for(int i=0;i<2;i++) call(owner,post(credit),null).andExpect(status().isOk());
        assertThat(payments.count()).isEqualTo(count);
        call(owner,get("/api/dashboard"),null).andExpect(jsonPath("$.rewards").value(0));
        assertThat(user(member).getValidUntil()).isEqualTo(until.plusDays(7));
        var report=call(member,get(BENEFITS+"/mine"),null).andExpect(jsonPath("$.earned").value(7))
            .andExpect(jsonPath("$.paid").value(1)).andReturn().getResponse().getContentAsString();
        assertThat(report).doesNotContain("New visitor","9999999998");
        call(second,get(BENEFITS+"/mine"),null).andExpect(jsonPath("$.enquiries").value(0));
    }

    @Test
    void selfReferralsAndRevokedLinksCannotEarnCredit() throws Exception {
        var url=BENEFITS+"/invite";
        var code=read(call(member,post(url),null)).path("code").asText();
        call(null,post("/api/public/leads"),Map.of("name","Self","phone",member,"invite",code)).andExpect(status().isOk());
        call(member,delete(url),null).andExpect(status().isOk());
        call(null,post("/api/public/leads"),Map.of("name","Other","phone","9999999999","invite",code,"source","Member invite"))
            .andExpect(status().isOk());
        assertThat(leads.findAllByOrderByIdDesc().getFirst().getSource()).isNotEqualTo("Member invite");
        call(member,get(BENEFITS+"/mine"),null).andExpect(jsonPath("$.enquiries").value(0));
        call(member,post(url),null).andExpect(jsonPath("$.code").value(org.hamcrest.Matchers.not(code)));
    }

    @Test
    void complimentaryPlansAndTrainingDoNotUnlockReferralDays() throws Exception {
        var code=read(call(member,post(BENEFITS+"/invite"),null)).path("code").asText();
        call(null,post("/api/public/leads"),Map.of("name","Visitor","phone","9999999997","invite",code))
            .andExpect(status().isOk());
        var lead=leads.findAllByOrderByIdDesc().getFirst();
        call(owner,post("/api/leads/"+lead.getId()+"/enrol"),Map.of("trainerId",user(coach).getId())).andExpect(status().isOk());
        var plan=read(call(owner,post("/api/memberships"),Map.of("name","Trial","months",1,"price",0,"active",true))
            .andExpect(status().isOk()));
        call(owner,post("/api/members/"+lead.getMemberId()+"/payments"),
            Map.of("membershipId",plan.path("id").asLong(),"requestId",UUID.randomUUID(),"mode","Cash")).andExpect(status().isOk());
        var sale=Map.of("count",1,"mode","UPI","requestId",UUID.randomUUID(),"amount",500,"expiresOn",LocalDate.now(clock).plusDays(1));
        call(owner,post("/api/training/packs/"+lead.getMemberId()),sale).andExpect(status().isOk());
        call(owner,get(BENEFITS+"/desk"),null).andExpect(jsonPath("$.referrals[0].state").value("ENROLLED"))
            .andExpect(jsonPath("$.referrals[0].receipt").doesNotExist());
        call(owner,get("/api/dashboard"),null).andExpect(jsonPath("$.rewards").value(0));
        call(owner,post(BENEFITS+"/referrals/"+lead.getId()+"/credit"),null).andExpect(status().isBadRequest());
    }
    @Autowired BookingRepo bookings;

    @Test
    void cancellingOneDateSkipsAWeekAndRetainsHistoryAndPrivateNotices() throws Exception {
        var c=classes.findAll().getFirst();
        c.setCapacity(1);
        var date=LocalDate.now(clock).plusDays(1);
        String root="/api/classes/"+c.getId(),url=root+"/booking?date="+date;
        call(member,put(url),null).andExpect(status().isOk());
        call(second,put(url+"&waitlist=true"),null).andExpect(status().isOk());
        var payload=Map.of("date",date,"reason","Studio maintenance","series",false);
        call(coach,post(root+"/cancel"),payload).andExpect(status().isForbidden());
        for(int i=0;i<2;i++)call(owner,post(root+"/cancel"),payload).andExpect(status().isOk());
        assertThat(bookings.findByClassIdAndDateOrderByIdAsc(c.getId(),date)).isEmpty();
        call(member,put(url),null).andExpect(status().isBadRequest());
        call(member,put(root+"/booking?date="+date.plusWeeks(1)),null).andExpect(status().isOk());
        call(member,get("/api/classes/history"),null).andExpect(jsonPath("$.changes").isEmpty());
        call(coach,get("/api/classes/history"),null).andExpect(jsonPath("$.changes[0].affected").value(2));
        var publicClub=read(call(null,get("/api/public/club"),null));
        assertThat(publicClub.toString()).contains(date.plusWeeks(1).toString()).doesNotContain("maintenance");
        var notices=read(call(second,get("/api/alerts"),null));
        assertThat(notices.size()).isEqualTo(2);
        assertThat(notices.get(0).toString()).contains("Studio maintenance").doesNotContain("recipient");
        var ids=Map.of("ids",List.of(notices.get(0).get("id").asLong()));
        call(member,put("/api/alerts/read"),ids).andExpect(status().isOk());
        call(second,get("/api/alerts"),null).andExpect(jsonPath("$[0].seen").value(false));
        call(second,put("/api/alerts/read"),ids).andExpect(status().isOk());
        call(second,get("/api/alerts"),null).andExpect(jsonPath("$[0].seen").value(true));
        call(owner,delete(root),null).andExpect(status().isOk());
        assertThat(read(call(null,get("/api/public/club"),null)).toString()).doesNotContain(c.getName());
        assertThat(read(call(member,get("/api/classes/history"),null)).toString()).contains(c.getName());
    }

    @Test
    void rollIsCoachScopedMemberPrivateAndResistsStaleWrites() throws Exception {
        var c=classes.findAll().getFirst();
        var day=LocalDate.now(clock).minusDays(6);
        var row=bookings.findByClassIdAndMemberIdAndDate(c.getId(),user(member).getId(),day).orElseThrow();
        var url="/api/classes/attendance/"+row.getId();
        var body=Map.of("revision",row.getRevision(),"outcome","ABSENT");
        call(member,put(url),body).andExpect(status().isForbidden());
        c.setTrainerId(null);
        call(coach,put(url),body).andExpect(status().isNotFound());
        assertThat(read(call(coach,get("/api/classes/history"),null)).toString()).doesNotContain(c.getName());
        c.setTrainerId(user(coach).getId());
        call(coach,put(url),body).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(1));
        call(owner,put(url),body).andExpect(status().isBadRequest());
        var history=read(call(member,get("/api/classes/history"),null));
        assertThat(history.toString()).contains("ABSENT").doesNotContain(user(second).getName());
        call(owner,put(url),Map.of("revision",1,"outcome","CLEAR")).andExpect(status().isOk());
        assertThat(row.getOutcome()).isNull();
        assertThat(row.getMarkedAt()).isNull();
        row.setDate(day.minusWeeks(1));
        call(owner,put(url),Map.of("revision",row.getRevision(),"outcome","PRESENT")).andExpect(status().isBadRequest());
    }

    @Test
    void noOverlapsForCoachesOrMembersAndWaitlistsCannotMarkAttendance() throws Exception {
        var c=classes.findAll().getFirst();
        c.setCapacity(1);
        var date=LocalDate.now(clock).plusDays(1);
        var form=new HashMap<String,Object>(Map.of("name","Cross training","capacity",10,"startTime","06:30",
            "dayOfWeek",date.getDayOfWeek(),"trainerId",user(coach).getId()));
        call(owner,post("/api/classes"),form).andExpect(status().isBadRequest());
        form.remove("trainerId");
        var other=read(call(owner,post("/api/classes"),form).andExpect(status().isOk())).get("id").asLong();
        var url="/api/classes/"+c.getId()+"/booking?date="+date;
        call(member,put(url),null).andExpect(status().isOk());
        call(member,put("/api/classes/"+other+"/booking?date="+date),null).andExpect(status().isBadRequest());
        call(second,put(url+"&waitlist=true"),null).andExpect(status().isOk());
        var upcoming=bookings.findByClassIdAndDateOrderByIdAsc(c.getId(),date);
        for(int i=0;i<2;i++)call(coach,put("/api/classes/attendance/"+upcoming.get(i).getId()),
            Map.of("revision",0,"outcome","PRESENT")).andExpect(status().is(i==0?400:404));
        call(owner,put("/api/users/"+user(member).getId()),Map.of("phone",member,"name","Aarav Sharma","active",false))
            .andExpect(status().isOk());
        assertThat(upcoming.get(1).isWaitlisted()).isFalse();
        call(second,get("/api/alerts"),null).andExpect(jsonPath("$[0].title").value("You’re off the waitlist"));
    }


    @Test
    void refundCannotRemoveDaysSupportingAFutureReservation() throws Exception {
        var m=user(member);
        m.setValidUntil(LocalDate.now(clock));
        var receipt=read(call(owner,post(path(member)+"/payments"),Map.of("membershipId",memberships.findAll().getFirst().getId(),
            "mode","Cash","requestId",UUID.randomUUID())).andExpect(status().isOk()));
        var day=LocalDate.now(clock).plusDays(1);
        var id=classes.findAll().getFirst().getId();
        call(member,put("/api/classes/"+id+"/booking?date="+day),null).andExpect(status().isOk());
        var url="/api/payments/"+receipt.get("id").asLong()+"/refund";
        call(owner,post(url),Map.of("reason","Correction")).andExpect(status().isBadRequest());
        assertThat(m.getValidUntil()).isAfter(day);
        assertThat(payments.findById(receipt.get("id").asLong()).orElseThrow().isRefunded()).isFalse();
        call(member,delete("/api/classes/"+id+"/booking?date="+day),null).andExpect(status().isOk());
        call(owner,post(url),Map.of("reason","Correction")).andExpect(status().isOk());
    }

    @Test
    void calendarClashesIncludeMidnightButAllowBackToBackHours() throws Exception {
        var today=LocalDate.now(clock);
        var first=read(call(owner,post("/api/classes"),Map.of("name","Night workout","capacity",5,
            "startTime","23:30","dayOfWeek",today.plusDays(1).getDayOfWeek(),"trainerId",user(coach).getId())).andExpect(status().isOk()));
        call(member,put("/api/classes/"+first.get("id").asLong()+"/booking?date="+today.plusDays(1)),null).andExpect(status().isOk());
        var form=new HashMap<String,Object>(Map.of("name","Dance","capacity",10,"startTime","00:15",
            "dayOfWeek",today.plusDays(2).getDayOfWeek(),"trainerId",user(coach).getId()));
        call(owner,post("/api/classes"),form).andExpect(status().isBadRequest());
        form.remove("trainerId");
        var overlap=read(call(owner,post("/api/classes"),form).andExpect(status().isOk()));
        call(member,put("/api/classes/"+overlap.get("id").asLong()+"/booking?date="+today.plusDays(2)),null).andExpect(status().isBadRequest());
        form.put("startTime","00:30");
        form.put("trainerId",user(coach).getId());
        var next=read(call(owner,post("/api/classes"),form).andExpect(status().isOk()));
        call(member,put("/api/classes/"+next.get("id").asLong()+"/booking?date="+today.plusDays(2)),null).andExpect(status().isOk());
    }

    private long assignedPlan() throws Exception {
        var rows=read(call(member,get(path(member)+"/plans"),null).andExpect(status().isOk()));
        for (var plan : rows) if (plan.path("type").asText().equals("WORKOUT")) return plan.path("id").asLong();
        throw new AssertionError("Missing workout fixture");
    }

    private JsonNode beginMonday() throws Exception {
        return read(call(member,post("/api/workouts"),Map.of("planId",assignedPlan(),"day","Monday"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.targetSets").value(7)));
    }

    private long set(String url,long revision) throws Exception {
        return read(call(member,put(url+"/sets"),Map.of("revision",revision,"moveIndex",0,"reps",8,"weightKg",42.5))
            .andExpect(status().isOk())).path("revision").asLong();
    }

    @Test
    void guidedWorkoutKeepsTheSnapshotAndNeverPublishesDrafts() throws Exception {
        var run=beginMonday();
        var url="/api/workouts/"+run.path("id").asLong();
        call(coach,delete("/api/plans/"+run.get("planId").asLong()),null).andExpect(status().isOk());
        long next=set(url,0);
        assertThat(next).isEqualTo(1);
        call(member,get("/api/workouts"),null).andExpect(status().isOk())
            .andExpect(jsonPath("$.active.moves[0].exercise").value("Bench press"))
            .andExpect(jsonPath("$.active.volumeKg").value(340.0))
            .andExpect(jsonPath("$.rows").isEmpty());
        for (var who:List.of(owner,coach,second)) {
            call(who,get(url),null).andExpect(status().isNotFound());
            call(who,get("/api/workouts"),null).andExpect(status().isOk())
                .andExpect(jsonPath("$.stats.completed").value(0))
                .andExpect(jsonPath("$.active").isEmpty());
        }
        call(second,put(url+"/undo"),Map.of("revision",1)).andExpect(status().isNotFound());
        call(member,put(url+"/undo"),Map.of("revision",0)).andExpect(status().isConflict());
        call(member,put(url+"/undo"),Map.of("revision",1)).andExpect(status().isOk())
            .andExpect(jsonPath("$.sets").isEmpty()).andExpect(jsonPath("$.volumeKg").value(0.0));
        call(member,put(url+"/finish"),Map.of("revision",2,"effort",4)).andExpect(status().isBadRequest());
        call(member,delete(url+"?revision=2"),null).andExpect(status().isOk());
        call(member,get(url),null).andExpect(status().isNotFound());
        call(member,get(path(member)+"/lifts"),null).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void guidedWorkoutRequiresAnAssignedDayAndAValidSet() throws Exception {
        var form=Map.of("planId",assignedPlan(),"day","Monday");
        call(coach,post("/api/workouts"),form).andExpect(status().isForbidden());
        call(second,post("/api/workouts"),form).andExpect(status().isNotFound());
        call(member,post("/api/workouts"),Map.of("planId",assignedPlan(),"day","Sunday"))
            .andExpect(status().isBadRequest());
        var run=beginMonday();
        call(member,post("/api/workouts"),form).andExpect(status().isConflict());
        var url="/api/workouts/"+run.get("id").asLong()+"/sets";
        for (var badSet: List.of(
                Map.of("revision",0,"moveIndex",2,"reps",1,"weightKg",52),
                Map.of("revision",0,"moveIndex",0,"weightKg",52),
                Map.of("revision",0,"moveIndex",0,"reps",8,"seconds",15,"weightKg",52),
                Map.of("revision",0,"moveIndex",0,"reps",0,"weightKg",52),
                Map.of("revision",0,"moveIndex",0,"reps",2.7,"weightKg",52),
                Map.of("revision",0,"moveIndex",0,"reps",3,"weightKg",-1),
                Map.of("revision",0,"moveIndex",0,"reps",3,"weightKg",42.555))) {
            call(member,put(url),badSet).andExpect(status().isBadRequest());
        }
        for (int i=0;i<4;i++) call(member,put(url),Map.of("revision",i,"moveIndex",0,"reps",8,"weightKg",25))
            .andExpect(status().isOk());
        call(member,put(url),Map.of("revision",4,"moveIndex",0,"reps",1,"weightKg",25))
            .andExpect(status().isBadRequest());
    }

    @Test
    void completionPostsOnlyRepSetsOnceAndReviewFollowsTheCurrentAssignment() throws Exception {
        String url="/api/workouts/"+beginMonday().get("id").asLong();
        var revision=set(url,0);
        call(member,put(url+"/sets"),Map.of("revision",revision,"moveIndex",1,"seconds",30,"weightKg",0))
            .andExpect(status().isOk());
        var finish=Map.of("revision",2,"effort",7,"reflection","Steady pace.");
        call(member,put(url+"/finish"),finish).andExpect(status().isOk()).andExpect(jsonPath("$.setCount").value(2));
        call(member,put(url+"/finish"),finish).andExpect(status().isConflict());
        call(member,delete(url+"?revision=3"),null).andExpect(status().isConflict());
        call(member,get(path(member)+"/lifts"),null).andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].weightKg").value(42.5));
        call(coach,get("/api/workouts?pending=true"),null).andExpect(status().isOk())
            .andExpect(jsonPath("$.stats.loggedSets").value(2)).andExpect(jsonPath("$.stats.pending").value(1))
            .andExpect(jsonPath("$.stats.volumeKg").value(340.0)).andExpect(jsonPath("$.rows[0].memberName").value("Aarav Sharma"));
        call(second,get("/api/workouts?memberId="+user(member).getId()),null).andExpect(status().isNotFound());
        call(second,get(url),null).andExpect(status().isNotFound());
        var feedback=Map.of("revision",3,"feedback","Repeat this session.");
        call(member,put(url+"/review"),feedback).andExpect(status().isForbidden());
        user(member).setTrainerId(null);
        call(coach,get("/api/workouts"),null).andExpect(jsonPath("$.stats.pending").value(0))
            .andExpect(jsonPath("$.rows").isEmpty());
        call(coach,put(url+"/review"),feedback).andExpect(status().isNotFound());
        call(owner,put(url+"/review"),feedback).andExpect(status().isOk());
        call(owner,put(url+"/review"),feedback).andExpect(status().isConflict());
        call(member,get(url),null).andExpect(jsonPath("$.feedback").value("Repeat this session."));
        call(owner,get("/api/workouts?pending=true"),null).andExpect(jsonPath("$.rows").isEmpty());
        call(member,get("/api/alerts"),null).andExpect(jsonPath("$[0].destination").value("workouts"));
    }

    @Test
    void dailyMovementsIncludeTimedSetsWithoutCreatingLiftsAndStaffTotalsAreScoped() throws Exception {
        String unassigned="9000000004";
        var id=user(unassigned).getId();
        var plan=read(call(owner,post("/api/plans"),Map.of("memberId",id,"type","WORKOUT",
            "title","Core","items",List.of(Map.of("name","Side plank","day","Daily","reps","20s"),
                Map.of("name","Lunges","day","Tuesday","sets",2,"reps","6")))).andExpect(status().isOk()));
        String root="/api/workouts";
        var run=read(call(unassigned,post(root),Map.of("planId",plan.get("id").asLong(),"day","Tuesday"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.targetSets").value(3)));
        String url=root+"/"+run.get("id").asLong();
        call(unassigned,put(url+"/sets"),Map.of("revision",0,"moveIndex",0,"seconds",20,"weightKg",0))
            .andExpect(status().isOk());
        call(unassigned,put(url+"/finish"),Map.of("revision",1,"effort",5.5)).andExpect(status().isBadRequest());
        call(unassigned,put(url+"/finish"),Map.of("revision",1,"effort",5)).andExpect(status().isOk());
        call(unassigned,get(path(unassigned)+"/lifts"),null).andExpect(jsonPath("$").isEmpty());
        call(unassigned,get(root+"/summary"),null).andExpect(status().isForbidden());
        call(coach,get(root+"/summary"),null).andExpect(status().isOk()).andExpect(jsonPath("$.pending").value(0));
        call(coach,get(root+"?memberId="+id),null).andExpect(status().isNotFound());
        call(owner,get(root+"/summary"),null).andExpect(status().isOk()).andExpect(jsonPath("$.pending").value(1));
        call(owner,get(root+"?memberId="+id),null).andExpect(jsonPath("$.stats.loggedSets").value(1))
            .andExpect(jsonPath("$.stats.volumeKg").value(0.0));
    }

    @Test
    void demoNeverEnablesOutboundRenewalEmailEvenWithAConfiguredSender() {
        var env=new org.springframework.mock.env.MockEnvironment();
        env.setActiveProfiles("demo");
        var sender=new in.sweatzone.integrations.RenewalMail(env,"smtp.example.test",587,"test","mock","desk@example.test");
        assertThat(sender.enabled()).isFalse();
        assertThatThrownBy(()->sender.send("member@example.test",LocalDate.now(clock)))
            .isInstanceOf(IllegalStateException.class);
    }

    @MockitoBean in.sweatzone.integrations.RenewalMail mail;
    @Autowired in.sweatzone.integrations.RenewalDelivery delivery;
    @Autowired RenewalNoticeRepo notices;

    @Test
    void ownerCanDelegateDatesAndReceiptsIndependentlyAndRevokeDuringLogin() throws Exception {
        var m=user(member);
        String grant="/api/membership-desk/trainers/"+user(coach).getId();
        String root="/api/membership-desk/members/";
        String edit=root+m.getId();
        String history="/api/membership-desk/history?target="+m.getId();
        var expiry=m.getValidUntil();
        var dates=Map.of("revision",0,"start",LocalDate.now(clock),"end",expiry.plusDays(4),"reason","Transfer from paper register");
        var pay=Map.of("membershipId",memberships.findAll().getFirst().getId(),"mode","Cash","requestId",UUID.randomUUID(),
            "revision",1,"quotedPrice",1200,"quotedMonths",1);
        var allow=Map.of("revision",0,"editDates",true,"takePayments",false);
        call(coach,put(grant),allow).andExpect(status().isForbidden());
        call(coach,put(edit),dates).andExpect(status().isForbidden());
        call(owner,put(grant),allow).andExpect(status().isOk());
        call(owner,put(grant),allow).andExpect(status().isConflict());
        call(coach,put(root+user("9000000004").getId()),dates).andExpect(status().isNotFound());
        call(member,put(edit),dates).andExpect(status().isForbidden());
        call(coach,put(edit),dates).andExpect(status().isOk()).andExpect(jsonPath("$.membershipRevision").value(1));
        call(owner,put(edit),dates).andExpect(status().isConflict());
        call(coach,post(path(member)+"/payments"),pay).andExpect(status().isForbidden());
        call(owner,put(grant),Map.of("revision",1,"editDates",false,"takePayments",true)).andExpect(status().isOk());
        call(coach,put(edit),dates).andExpect(status().isForbidden());
        call(coach,post(path("9000000004")+"/payments"),pay).andExpect(status().isNotFound());
        var stale=new HashMap<String,Object>(pay);
        stale.put("quotedPrice",50);
        call(coach,post(path(member)+"/payments"),stale).andExpect(status().isBadRequest());
        for(int i=0;i<2;i++)call(coach,post(path(member)+"/payments"),pay)
            .andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(1200));
        call(coach,get(path(member)+"/payments"),null).andExpect(status().isForbidden());
        call(coach,get(history),null).andExpect(status().isForbidden());
        call(owner,get(history),null).andExpect(jsonPath("$.rows.length()").value(2))
            .andExpect(jsonPath("$.rows[0].actorName").value(user(coach).getName()))
            .andExpect(jsonPath("$.rows[0].receiptId").isNumber())
            .andExpect(jsonPath("$.rows[1].reason").value("Transfer from paper register"))
            .andExpect(jsonPath("$.rows[1].beforeEnd").value(expiry.toString()));
        assertThat(m.getValidUntil()).isEqualTo(expiry.plusDays(4).plusMonths(1));
        call(owner,put(grant),Map.of("revision",2,"editDates",false,"takePayments",false)).andExpect(status().isOk());
        call(coach,post(path(member)+"/payments"),pay).andExpect(status().isForbidden());
    }

    @Test
    void futureDatesDoNotAllowEntryAndCannotInvalidateReservations() throws Exception {
        var now=LocalDate.now(clock);
        var dates=Map.of("revision",0,"start",now.plusDays(14),"end",now.plusDays(50),"reason","Future start");
        String edit="/api/membership-desk/members/";
        var reservation="/api/classes/"+classes.findAll().getFirst().getId()+"/booking?date="+now.plusDays(1);
        call(member,put(reservation),null).andExpect(status().isOk());
        call(owner,put(edit+user(member).getId()),dates).andExpect(status().isBadRequest());
        var newMember=read(call(owner,post("/api/members"),Map.of("name","Future member","phone","9999988111"))
            .andExpect(status().isOk())).path("user").path("id").asLong();
        call(owner,put(edit+newMember),dates).andExpect(status().isOk());
        call(owner,post("/api/members/"+newMember+"/attendance"),Map.of()).andExpect(status().isBadRequest());
        assertThat(users.findById(newMember).orElseThrow().canAttend(now.plusDays(14))).isTrue();
        call(owner,put(edit+newMember),Map.of("revision",1,"start",now,"end",now.minusDays(1),"reason","Invalid period"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void takingMoneyAloneCannotScheduleAccessAndRefundUndoesFutureActivation() throws Exception {
        var firstVisit=LocalDate.now(clock).plusDays(14);
        var coachId=user(coach).getId();
        String grants="/api/membership-desk/trainers/"+coachId;
        String phone="9999988112";
        call(owner,post("/api/members"),Map.of("name","Future activation","phone",phone,"trainerId",coachId))
            .andExpect(status().isOk());
        call(owner,put(grants),Map.of("revision",0,"editDates",false,"takePayments",true))
            .andExpect(status().isOk());
        var receipt=Map.of("membershipId",memberships.findAll().getFirst().getId(),"mode","UPI",
            "revision",0,"requestId",UUID.randomUUID(),"start",firstVisit);
        call(coach,post(path(phone)+"/payments"),receipt).andExpect(status().isForbidden());
        call(owner,put(grants),Map.of("revision",1,"editDates",true,"takePayments",true))
            .andExpect(status().isOk());
        var paid=read(call(coach,post(path(phone)+"/payments"),receipt).andExpect(status().isOk()));
        assertThat(user(phone).getValidFrom()).isEqualTo(firstVisit);
        assertThat(user(phone).getValidUntil()).isEqualTo(firstVisit.plusMonths(1));
        assertThat(user(phone).canAttend(LocalDate.now(clock))).isFalse();
        String url="/api/payments/"+paid.get("id").asLong()+"/refund";
        call(coach,post(url),Map.of("reason","Cancelled")).andExpect(status().isForbidden());
        call(owner,post(url),Map.of("reason","Cancelled")).andExpect(status().isOk());
        assertThat(user(phone).canAttend(firstVisit)).isFalse();
        assertThat(user(phone).getValidFrom()).isNull();
        assertThat(user(phone).getValidUntil()).isNull();
    }

    @Test
    void optInAndAddressAndExpiryAreRecheckedAtDeliveryAndDuplicateNoticesAreSkipped() throws Exception {
        var m=user(member);
        var row=Map.of("memberId",m.getId(),"email","test@example.test","expiry",m.getValidUntil());
        var batch=Map.of("channel","EMAIL","recipients",List.of(row,row));
        String queue="/api/renewal-notices";
        call(coach,post(queue),batch).andExpect(status().isForbidden());
        call(member,get(queue),null).andExpect(status().isForbidden());
        call(owner,post(queue),batch).andExpect(status().isBadRequest());
        when(mail.enabled()).thenReturn(true);
        call(owner,post(queue),batch).andExpect(jsonPath("$.accepted").value(0));
        call(member,put(path(member)+"/intake"),Map.of("emailOptIn",true)).andExpect(status().isBadRequest());
        call(member,put(path(member)+"/intake"),Map.of("email","test@example.test","emailOptIn",true)).andExpect(status().isOk());
        call(owner,post(queue),batch).andExpect(jsonPath("$.accepted").value(1)).andExpect(jsonPath("$.skipped").value(1));
        call(owner,get(queue),null).andExpect(jsonPath("$.recent[0].address").doesNotExist());
        call(member,put(path(member)+"/intake"),Map.of("email","test@example.test","emailOptIn",false)).andExpect(status().isOk());
        delivery.deliver();
        assertThat(notices.findFirst50ByOrderByIdDesc().getFirst().getStatus()).isEqualTo("SKIPPED");
        verify(mail,never()).send(any(),any());
        var inApp=Map.of("channel","IN_APP","recipients",List.of(row));
        call(owner,post(queue),inApp).andExpect(jsonPath("$.accepted").value(1));
        call(owner,post(queue),inApp).andExpect(jsonPath("$.accepted").value(0));
        call(member,get("/api/alerts"),null).andExpect(jsonPath("$[0].destination").value("me/payments"));
        m.setValidUntil(m.getValidUntil().plusDays(1));
        m.setEmailOptIn(true);
        call(owner,post(queue),batch).andExpect(jsonPath("$.accepted").value(0));
        var current=Map.of("memberId",m.getId(),"email",m.getEmail(),"expiry",m.getValidUntil());
        call(owner,post(queue),Map.of("channel","EMAIL","recipients",List.of(current))).andExpect(jsonPath("$.accepted").value(1));
        delivery.deliver();
        delivery.deliver();
        verify(mail,times(1)).send(m.getEmail(),m.getValidUntil());
        assertThat(notices.findFirst50ByOrderByIdDesc().getFirst().getStatus()).isEqualTo("ACCEPTED");
    }

    @Test
    void enquiryCreatesEditablePlansOnceAndNeverEnablesUnconfirmedExternalMessaging() throws Exception {
        var intake=Map.of("email","signup@example.test","emailOptIn",true,"foodChoice","VEGAN","experience","NEW",
            "starterDays",2,"starterState","AUTO");
        var phone="9999988881";
        call(null,post("/api/public/leads"),Map.of("name","New member","phone",phone,"intake",intake,"goal","Strength"))
            .andExpect(status().isOk());
        var lead=leads.findAll().stream().filter(l->phone.equals(l.getPhone())).findFirst().orElseThrow();
        call(owner,post("/api/leads/"+lead.getId()+"/enrol"),Map.of("trainerId",user(coach).getId()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.user.starterState").value("READY"))
            .andExpect(jsonPath("$.user.emailOptIn").value(false));
        String base=path(phone);
        call(coach,get(base),null).andExpect(jsonPath("$.email").doesNotExist());
        call(coach,put(base+"/intake"),intake).andExpect(status().isForbidden());
        call(member,put(base+"/intake"),intake).andExpect(status().isNotFound());
        var rows=read(call(coach,get(base+"/plans"),null).andExpect(jsonPath("$.length()").value(2)));
        assertThat(rows.toString()).contains("Plant-based","Strength","Thursday").doesNotContain("chicken","curd");
        var diet=(ObjectNode)rows.get(1);
        diet.put("title","Coach-adjusted meals");
        call(coach,put("/api/plans/"+diet.get("id").asLong()),diet).andExpect(status().isOk());
        call(owner,put(base+"/intake"),intake).andExpect(status().isOk());
        call(owner,get(base+"/plans"),null).andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[1].title").value("Coach-adjusted meals"));
        call(owner,post("/api/members"),Map.of("name","Review","phone","9999988882",
            "intake",Map.of("starterState","REVIEW"))).andExpect(status().isOk());
        call(owner,get(path("9999988882")+"/plans"),null).andExpect(jsonPath("$").isEmpty());
    }
}
