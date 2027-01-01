package in.sweatzone;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.sweatzone.repo.UserRepo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:test;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop"})
@AutoConfigureMockMvc
@ActiveProfiles("demo")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class AccessRulesTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepo users;
    final ObjectMapper json = new ObjectMapper();

    String token(String phone, String password) throws Exception {
        var body = "{\"phone\":\"%s\",\"password\":\"%s\"}".formatted(phone, password);
        var res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode node = json.readTree(res);
        return "Bearer " + node.get("token").asText();
    }

    long id(String phone) {
        return users.findByPhone(phone).orElseThrow().getId();
    }

    @Test
    void memberSeesOnlyOwnRecords() throws Exception {
        var t = token("9000000001", "demo1234");
        mvc.perform(get("/api/members/" + id("9000000001")).header("Authorization", t)).andExpect(status().isOk());
        mvc.perform(get("/api/members/" + id("9000000002") + "/plans").header("Authorization", t)).andExpect(status().isNotFound());
        mvc.perform(get("/api/members").header("Authorization", t)).andExpect(status().isForbidden());
    }

    @Test
    void trainerSeesAssignedMembersButNoMoney() throws Exception {
        var t = token("9000000010", "demo1234");
        mvc.perform(get("/api/members").header("Authorization", t)).andExpect(jsonPath("$.length()").value(3));
        mvc.perform(get("/api/members/" + id("9000000004")).header("Authorization", t)).andExpect(status().isNotFound());
        mvc.perform(get("/api/members/" + id("9000000001") + "/payments").header("Authorization", t)).andExpect(status().isForbidden());
        mvc.perform(get("/api/dashboard").header("Authorization", t)).andExpect(status().isForbidden());
    }

    @Test
    void newAccountMustChangePasswordFirst() throws Exception {
        var admin = token("9000000000", "demo1234");
        var res = mvc.perform(post("/api/members").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"New\",\"phone\":\"9876543210\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var temp = json.readTree(res).get("temporaryPassword").asText();
        var t = token("9876543210", temp);
        mvc.perform(get("/api/classes").header("Authorization", t)).andExpect(status().isForbidden());
        mvc.perform(get("/api/me").header("Authorization", t)).andExpect(status().isOk());
    }

    @Test
    void deactivationEndsTheSession() throws Exception {
        var admin = token("9000000000", "demo1234");
        var member = token("9000000001", "demo1234");
        mvc.perform(put("/api/users/" + id("9000000001")).header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Aarav\",\"phone\":\"9000000001\",\"active\":false}"))
            .andExpect(status().isOk());
        mvc.perform(get("/api/me").header("Authorization", member)).andExpect(status().isUnauthorized());
    }

    @Test
    void expiredMemberCannotCheckIn() throws Exception {
        var t = token("9000000003", "demo1234");
        mvc.perform(post("/api/members/" + id("9000000003") + "/attendance").header("Authorization", t))
            .andExpect(status().isBadRequest());
    }
}
