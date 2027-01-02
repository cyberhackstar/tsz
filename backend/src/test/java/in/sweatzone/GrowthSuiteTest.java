package in.sweatzone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.sweatzone.integrations.Push;
import in.sweatzone.repo.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:growth")
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@Transactional
class GrowthSuiteTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepo users;
    @Autowired AttendanceRepo attendance;
    @Autowired Clock clock;

    private final String owner="9000000000", coach="9000000010", member="9000000001", second="9000000002",
        expired="9000000003";
    private final Map<String,String> sessions = new HashMap<>();

    private JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String auth(String phone) throws Exception {
        if (!sessions.containsKey(phone)) {
            var result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsBytes(Map.of("phone",phone,"password","demo1234")))).andExpect(status().isOk());
            sessions.put(phone,"Bearer "+read(result).path("token").asText());
        }
        return sessions.get(phone);
    }

    private ResultActions call(String phone, MockHttpServletRequestBuilder request, Object body) throws Exception {
        if (phone != null) request.header("Authorization", auth(phone));
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        return mvc.perform(request);
    }

    private long id(String phone) {
        return users.findByPhone(phone).orElseThrow().getId();
    }

    private byte[] picture(String format, int side) throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(side, side, BufferedImage.TYPE_INT_RGB), format, out);
        return out.toByteArray();
    }

    @Test
    void forecastIsOwnerOnlyAndExplainsRisk() throws Exception {
        var report = read(call(owner, get("/api/insights"), null).andExpect(status().isOk()));
        assertThat(report.path("forecast")).hasSize(3);
        assertThat(report.path("assumedRate").asBoolean()).isTrue();
        var risk = report.path("atRisk").findValuesAsText("name");
        assertThat(risk).contains("Rohit Jain");
        call(coach, get("/api/insights"), null).andExpect(status().isForbidden());
        call(member, get("/api/insights"), null).andExpect(status().isForbidden());
    }

    @Test
    void deviceAdmitsOnlyLinkedMembersWithCurrentAccess() throws Exception {
        var paired = read(call(owner, post("/api/devices"),
            Map.of("name","Front door","kind","FACE","branchId",1)).andExpect(status().isOk()));
        var url = "/api/devices/" + paired.path("id").asLong() + "/enrolments";
        call(owner, post(url), Map.of("memberId",id(member),"externalId","101","consent",false))
            .andExpect(status().isBadRequest());
        call(owner, post(url), Map.of("memberId",id(member),"externalId","101","consent",true)).andExpect(status().isOk());
        call(owner, post(url), Map.of("memberId",id(expired),"externalId","103","consent",true)).andExpect(status().isOk());

        var key = paired.path("key").asText();
        assertThat(event(key,"a","101")).isTrue();
        assertThat(attendance.existsByMemberIdAndDate(id(member), LocalDate.now(clock))).isTrue();
        var visits = attendance.count();
        assertThat(event(key,"a","101")).isTrue();
        assertThat(event(key,"b","101")).isTrue();
        assertThat(attendance.count()).isEqualTo(visits);
        assertThat(event(key,"c","103")).isFalse();
        assertThat(event(key,"d","999")).isFalse();
        call(null, post("/api/public/devices/events").header("X-TSZ-Device","0".repeat(64)),
            Map.of("eventId","e","userId","101")).andExpect(status().isUnauthorized());
        call(owner, delete("/api/devices/" + paired.path("id").asLong()), null).andExpect(status().isOk());
        call(null, post("/api/public/devices/events").header("X-TSZ-Device",key),
            Map.of("eventId","f","userId","101")).andExpect(status().isUnauthorized());
        call(member, get("/api/devices"), null).andExpect(status().isForbidden());
    }

    private boolean event(String key, String eventId, String user) throws Exception {
        return read(call(null, post("/api/public/devices/events").header("X-TSZ-Device",key),
            Map.of("eventId",eventId,"userId",user)).andExpect(status().isOk())).path("admitted").asBoolean();
    }

    @Test
    void progressPhotosStayPrivateUntilTheMemberShares() throws Exception {
        var url = "/api/members/" + id(member) + "/photos";
        call(member, post(url+"?pose=FRONT").contentType(MediaType.IMAGE_JPEG).content(picture("png",20)), null)
            .andExpect(status().isBadRequest());
        call(member, post(url+"?pose=FRONT").contentType(MediaType.IMAGE_JPEG).content(picture("jpg",20)), null)
            .andExpect(status().isOk());
        var photo = read(call(member, get(url), null)).path("photos").get(0).path("id").asLong();

        assertThat(read(call(coach, get(url), null).andExpect(status().isOk())).path("photos")).isEmpty();
        call(coach, get(url+"/"+photo), null).andExpect(status().isNotFound());
        call(owner, get(url), null).andExpect(status().isNotFound());
        call(owner, get(url+"/"+photo), null).andExpect(status().isNotFound());
        call(second, get(url+"/"+photo), null).andExpect(status().isNotFound());
        call(coach, put(url+"/sharing"), Map.of("shared",true)).andExpect(status().isForbidden());

        call(member, put(url+"/sharing"), Map.of("shared",true)).andExpect(status().isOk());
        call(coach, get(url+"/"+photo), null).andExpect(status().isOk());
        call(owner, get(url+"/"+photo), null).andExpect(status().isNotFound());
        call(coach, delete(url+"/"+photo), null).andExpect(status().isForbidden());
        call(member, delete(url+"/"+photo), null).andExpect(status().isOk());
    }

    @Test
    void trainersSeeOnlyTheirOwnResultsAndRateFeedsPayroll() throws Exception {
        var all = read(call(owner, get("/api/performance?days=90"), null).andExpect(status().isOk())).path("trainers");
        assertThat(all.get(0).path("clients").asInt()).isEqualTo(3);
        assertThat(read(call(coach, get("/api/performance"), null)).path("trainers")).hasSize(1);
        call(member, get("/api/performance"), null).andExpect(status().isForbidden());
        call(coach, put("/api/performance/"+id(coach)+"/rate"), Map.of("rate",90)).andExpect(status().isForbidden());
        call(owner, put("/api/performance/"+id(coach)+"/rate"), Map.of("rate",15)).andExpect(status().isOk());
        var month = YearMonth.now(clock).minusMonths(1);
        var preview = read(call(owner, get("/api/payroll?period="+month), null));
        assertThat(preview.get(0).path("commissionRate").asInt()).isEqualTo(15);
    }

    @Test
    void journeysAreOptInAndSendEachOccasionOnce() throws Exception {
        assertThat(run()).isZero();
        call(owner, put("/api/journeys/MISSED_WORKOUT"), Map.of("enabled",true,"days",2)).andExpect(status().isOk());
        var first = run();
        assertThat(first).isPositive();
        assertThat(run()).isZero();
        var born = LocalDate.now(clock).minusYears(25);
        call(member, put("/api/members/"+id(member)+"/birthday"), Map.of("birthDate",born.toString()))
            .andExpect(status().isOk());
        call(second, put("/api/members/"+id(member)+"/birthday"), Map.of("birthDate",born.toString()))
            .andExpect(status().isNotFound());
        call(owner, put("/api/journeys/BIRTHDAY"), Map.of("enabled",true,"days",0)).andExpect(status().isOk());
        assertThat(run()).isEqualTo(1);
        var alerts = read(call(member, get("/api/alerts"), null));
        assertThat(alerts.get(0).path("title").asText()).startsWith("Happy birthday");
        call(coach, post("/api/journeys/run"), null).andExpect(status().isForbidden());
    }

    private int run() throws Exception {
        return read(call(owner, post("/api/journeys/run"), null).andExpect(status().isOk())).path("sent").asInt();
    }

    @Test
    void brandingDrivesTheManifestAndIcons() throws Exception {
        assertThat(read(call(null, get("/api/public/brand"), null)).path("shortName").asText()).isEqualTo("TSZ");
        var form = new HashMap<String,Object>(Map.of("name","Iron House","shortName","Iron","tagline","","accent","#101010"));
        call(owner, put("/api/brand"), form).andExpect(status().isBadRequest());
        form.put("accent","#7ee0c3");
        call(member, put("/api/brand"), form).andExpect(status().isForbidden());
        call(owner, put("/api/brand"), form).andExpect(status().isOk());
        var manifest = read(call(null, get("/api/public/manifest.webmanifest"), null).andExpect(status().isOk()));
        assertThat(manifest.path("short_name").asText()).isEqualTo("Iron");
        call(null, get("/api/public/brand/icon/192"), null).andExpect(status().isNotFound());
        call(owner, post("/api/brand/logo").contentType(MediaType.IMAGE_PNG).content(picture("png",64)), null)
            .andExpect(status().isBadRequest());
        call(owner, post("/api/brand/logo").contentType(MediaType.IMAGE_PNG).content(picture("png",512)), null)
            .andExpect(status().isOk());
        call(null, get("/api/public/brand/icon/192"), null).andExpect(status().isOk());
    }

    @Test
    void notificationsStayOffWithoutKeysAndRejectOtherHosts() throws Exception {
        assertThat(read(call(member, get("/api/push"), null)).path("enabled").asBoolean()).isFalse();
        call(member, put("/api/push"), Map.of("endpoint","https://fcm.googleapis.com/x","p256dh","a","auth","b"))
            .andExpect(status().isBadRequest());
        assertThat(Push.allowed("https://fcm.googleapis.com/fcm/send/abc")).isTrue();
        assertThat(Push.allowed("https://web.push.apple.com/abc")).isTrue();
        for (var url : List.of("http://fcm.googleapis.com/x", "https://localhost/x", "https://evilpush.apple.com.example/x",
                "https://fcm.googleapis.com:8443/x", "https://user@fcm.googleapis.com/x", "not a url")) {
            assertThat(Push.allowed(url)).as(url).isFalse();
        }
    }
}
