package in.sweatzone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import in.sweatzone.integrations.Messenger;
import in.sweatzone.security.OtpCodes;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:otp")
@AutoConfigureMockMvc
@ActiveProfiles("demo")
class OtpSignInTest {
    @Autowired MockMvc mvc;
    @MockitoBean Messenger messenger;

    private org.springframework.test.web.servlet.ResultActions send(String path, String json) throws Exception {
        return mvc.perform(post("/api/auth/otp/" + path).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void memberSignsInOnceWithTheSentCodeAndTheOwnerCannot() throws Exception {
        when(messenger.otpEnabled()).thenReturn(true);
        send("request", "{\"phone\":\"9000000000\"}").andExpect(status().isOk());
        send("request", "{\"phone\":\"9000000001\"}").andExpect(status().isOk());
        var code = ArgumentCaptor.forClass(String.class);
        verify(messenger, timeout(3000)).sendOtp(eq("9000000001"), code.capture());
        verify(messenger, never()).sendOtp(eq("9000000000"), anyString());
        var body = "{\"phone\":\"9000000001\",\"code\":\"" + code.getValue() + "\"}";
        send("verify", body).andExpect(status().isOk()).andExpect(jsonPath("$.token").exists());
        send("verify", body).andExpect(status().isUnauthorized());
    }

    @Test
    void disabledWithoutAProvider() throws Exception {
        mvc.perform(get("/api/auth/otp")).andExpect(jsonPath("$.enabled").value(false));
        send("request", "{\"phone\":\"9000000001\"}").andExpect(status().isServiceUnavailable());
    }

    @Test
    void codesExpireAndLimitGuessesAndResends() {
        var now = new Instant[] {Instant.parse("2027-01-02T05:00:00Z")};
        var codes = new OtpCodes(new Clock() {
            public ZoneId getZone() { return ZoneId.of("Asia/Kolkata"); }
            public Clock withZone(ZoneId zone) { return this; }
            public Instant instant() { return now[0]; }
        });
        var first = codes.issue("a").orElseThrow();
        assertThat(codes.issue("a")).isEmpty();
        var wrong = first.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) assertThat(codes.redeem("a", wrong)).isFalse();
        assertThat(codes.redeem("a", first)).isFalse();
        now[0] = now[0].plusSeconds(61);
        var second = codes.issue("a").orElseThrow();
        now[0] = now[0].plusSeconds(300);
        assertThat(codes.redeem("a", second)).isFalse();
        for (int i = 0; i < 3; i++) {
            assertThat(codes.issue("a")).isPresent();
            now[0] = now[0].plusSeconds(61);
        }
        assertThat(codes.issue("a")).isEmpty();
    }
}
