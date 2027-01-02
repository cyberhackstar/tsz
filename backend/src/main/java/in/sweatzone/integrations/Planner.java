package in.sweatzone.integrations;

import com.fasterxml.jackson.databind.*;
import java.util.*;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class Planner {
    private final RestClient client;
    private final String model;
    private final ObjectMapper mapper;
    public Planner(Environment env, ObjectMapper mapper, @Value("${TSZ_AI_KEY:}") String key,
                   @Value("${TSZ_AI_MODEL:}") String model) {
        this.mapper=mapper;
        this.model=model;
        client=env.matchesProfiles("demo") || model.isBlank() || key.isBlank() ? null : Messenger.provider(key);
    }
    public boolean enabled() {return client!=null;}
    public record Candidate(int trainingDays,int entries,int goalOverlap) {}
    public record Input(String kind,int weeklyTarget,int recentVisits,List<Candidate> options) {}

    /** No member, free text or plan content leaves TSZ. AI may select only a valid local candidate. */
    public OptionalInt choose(Input data) {
        if(!enabled()) return OptionalInt.empty();
        try {
            var schema=Map.of("name","plan_choice","strict",true,"schema",Map.of("type","object",
                "properties",Map.of("index",Map.of("type","integer")),"required",List.of("index"),"additionalProperties",false));
            var instructions="Pick the zero-based index of the club template that best fits the weekly target, recent visits over 28 days and goal keyword overlap. Prefer fewer scheduled days when attendance is low. Daily-only templates count as 0 scheduled days. No medical advice.";
            var messages=List.of(Map.of("role","system","content",instructions),Map.of("role","user","content",mapper.writeValueAsString(data)));
            var json=client.post().uri("https://api.openai.com/v1/chat/completions").body(Map.of(
                "model",model,"store",false,"messages",messages,"response_format",Map.of("type","json_schema","json_schema",schema)))
                .retrieve().body(JsonNode.class);
            var index=mapper.readTree(json.at("/choices/0/message/content").asText()).path("index");
            if(index.isIntegralNumber() && index.canConvertToInt() && index.intValue()>=0 && index.intValue()<data.options().size())
                return OptionalInt.of(index.intValue());
        } catch(Exception ignored) {
            // The coach can still prepare a draft when the optional model is unavailable.
        }
        return OptionalInt.empty();
    }
}
