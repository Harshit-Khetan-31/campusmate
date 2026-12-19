package com.campusmate.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Whole API against the real database, every test rolled back. Clock fixed at Sat 19 Dec 2026, 11:00 IST
 * (sample baseline = Fri 18 Dec, so Saturday's 09:00 DBMS class is "to mark").
 */
@SpringBootTest(properties = "app.rate-limit-enabled=false")
@AutoConfigureMockMvc
@Transactional
@EnabledIf("com.campusmate.api.DbAvailable#yes")
class ApiFlowIT {

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock fixedClock() {
            ZoneId ist = ZoneId.of("Asia/Kolkata");
            return Clock.fixed(ZonedDateTime.of(2026, 12, 19, 11, 0, 0, 0, ist).toInstant(), ist);
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    String register() throws Exception {
        String email = "it-" + UUID.randomUUID() + "@example.com";
        String body = "{\"name\":\"Test Student\",\"email\":\"" + email + "\",\"password\":\"password123\"}";
        JsonNode r = json.readTree(mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        return "Bearer " + r.path("data").path("token").asText();
    }

    @Autowired
    com.campusmate.importer.SampleDataService sample;

    @Autowired
    com.campusmate.auth.JwtService jwt;

    /** Real accounts can't load sample data through the API any more, so tests put it in directly. */
    void loadSample(String bearer) {
        sample.loadInto(jwt.userId(bearer.substring(7)).orElseThrow());
    }

    JsonNode getJson(String path, String token) throws Exception {
        return json.readTree(mvc.perform(get(path).header("Authorization", token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
    }

    @Test
    void sampleDataGivesTheNumbersFromTheSkill() throws Exception {
        String a = register();
        loadSample(a);

        JsonNode summary = getJson("/attendance/summary", a);
        assertThat(summary.path("thresholdPercent").asInt()).isEqualTo(75);
        JsonNode dbms = find(summary.path("subjects"), "CS301");
        assertThat(dbms.path("attended").asInt()).isEqualTo(31);
        assertThat(dbms.path("total").asInt()).isEqualTo(40);
        assertThat(dbms.path("percent").asDouble()).isEqualTo(77.5);
        assertThat(dbms.path("status").asText()).isEqualTo("WARNING");
        assertThat(dbms.path("canSkip").asInt()).isEqualTo(1);
        JsonNode os = find(summary.path("subjects"), "CS302");
        assertThat(os.path("status").asText()).isEqualTo("DANGER");
        assertThat(os.path("mustAttend").asInt()).isEqualTo(12);
        // Saturday 09:00-10:00 DBMS ended before 11:00 and isn't marked yet.
        assertThat(summary.path("pendingCount").asInt()).isEqualTo(1);
    }

    @Test
    void bunkingUsesUpTheLastSpareClassAndCanBeUndone() throws Exception {
        String a = register();
        loadSample(a);

        String entry = "{\"entries\":[{\"date\":\"2026-12-19\",\"start\":\"09:00\",\"subjectCode\":\"CS301\",\"status\":\"BUNKED\"}]}";
        JsonNode res = json.readTree(mvc.perform(post("/checkin").header("Authorization", a)
                        .contentType(MediaType.APPLICATION_JSON).content(entry))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        JsonNode dbms = find(res.path("summary").path("subjects"), "CS301");
        assertThat(dbms.path("total").asInt()).isEqualTo(41);
        assertThat(dbms.path("canSkip").asInt()).isZero();
        assertThat(res.path("summary").path("pendingCount").asInt()).isZero();

        // Marking the same class again changes the mark instead of counting twice.
        mvc.perform(post("/checkin").header("Authorization", a).contentType(MediaType.APPLICATION_JSON)
                .content(entry.replace("BUNKED", "WENT"))).andExpect(status().isOk());
        JsonNode after = find(getJson("/attendance/summary", a).path("subjects"), "CS301");
        assertThat(after.path("attended").asInt()).isEqualTo(32);
        assertThat(after.path("total").asInt()).isEqualTo(41);

        long id = getJson("/checkin/recent", a).path(0).path("id").asLong();
        mvc.perform(delete("/checkin/" + id).header("Authorization", a)).andExpect(status().isOk());
        assertThat(find(getJson("/attendance/summary", a).path("subjects"), "CS301").path("total").asInt()).isEqualTo(40);
    }

    @Test
    void oneStudentNeverSeesOrChangesAnothersData() throws Exception {
        String a = register();
        String b = register();
        loadSample(a);
        mvc.perform(post("/checkin").header("Authorization", a).contentType(MediaType.APPLICATION_JSON)
                .content("{\"entries\":[{\"date\":\"2026-12-19\",\"start\":\"09:00\",\"subjectCode\":\"CS301\",\"status\":\"BUNKED\"}]}"))
                .andExpect(status().isOk());
        long aCheckin = getJson("/checkin/recent", a).path(0).path("id").asLong();

        assertThat(getJson("/attendance/summary", b).path("subjects")).isEmpty();
        assertThat(getJson("/deadlines?days=0", b)).isEmpty();
        mvc.perform(delete("/checkin/" + aCheckin).header("Authorization", b)).andExpect(status().isNotFound());
        mvc.perform(post("/checkin").header("Authorization", b).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"entries\":[{\"date\":\"2026-12-19\",\"start\":\"09:00\",\"subjectCode\":\"CS301\",\"status\":\"WENT\"}]}"))
                .andExpect(status().isBadRequest());
        assertThat(find(getJson("/attendance/summary", a).path("subjects"), "CS301").path("total").asInt()).isEqualTo(41);
    }

    @Test
    void dropAllSampleFilesAtOnce() throws Exception {
        String a = register();
        MockMultipartHttpServletRequestBuilder req = multipart("/import/auto");
        req.param("mode", "commit").param("replace", "true");
        for (String f : new String[]{"timetable.csv", "subjects.csv", "attendance-summary.csv", "deadlines.csv", "exams.csv",
                "grades.csv", "holidays.csv"}) {
            req.file(new MockMultipartFile("files", f, "text/csv", Files.readAllBytes(Path.of("..", "sample-data", f))));
        }
        JsonNode results = json.readTree(mvc.perform(req.header("Authorization", a))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(results).hasSize(7);
        for (JsonNode r : results) {
            assertThat(r.path("errors")).as(r.toString()).isEmpty();
            assertThat(r.path("type").asText()).isNotBlank();
            assertThat(r.path("imported").asInt()).isEqualTo(r.path("rowsRead").asInt());
        }
        assertThat(find(getJson("/attendance/summary", a).path("subjects"), "CS301").path("total").asInt()).isEqualTo(40);
    }

    @Test
    void badRowsAreReportedAndNothingIsSaved() throws Exception {
        String a = register();
        loadSample(a);
        byte[] bad = "subject_code,attended,total,as_of\nCS301,45,40,2026-12-18\nZZ999,1,2,2026-12-18\n".getBytes();
        JsonNode preview = json.readTree(mvc.perform(multipart("/import/preview").file(new MockMultipartFile("file", "a.csv", "text/csv", bad))
                        .param("type", "attendance-summary").header("Authorization", a))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(preview.path("errors")).hasSize(2);
        mvc.perform(multipart("/import/commit").file(new MockMultipartFile("file", "a.csv", "text/csv", bad))
                        .param("type", "attendance-summary").param("mode", "append").header("Authorization", a))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("IMPORT_INVALID"));
        assertThat(find(getJson("/attendance/summary", a).path("subjects"), "CS301").path("attended").asInt()).isEqualTo(31);
    }

    @Test
    void mateAsksAboutTheUnmarkedClassFirstAndGivesButtons() throws Exception {
        String a = register();
        loadSample(a);
        JsonNode r = json.readTree(mvc.perform(post("/chat").header("Authorization", a).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"can I bunk dbms?\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("data");
        assertThat(r.path("reply").asText()).contains("DBMS");
        assertThat(r.path("actions")).hasSize(3);
        assertThat(getJson("/mate/brief", a).path("verdict").asText()).contains("mark");
    }

    @Test
    void demoAccountIsReadyInOneClick() throws Exception {
        JsonNode r = json.readTree(mvc.perform(post("/auth/demo")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).path("data");
        assertThat(r.path("user").path("hasData").asBoolean()).isTrue();
        assertThat(r.path("user").path("demo").asBoolean()).isTrue();
        String token = "Bearer " + r.path("token").asText();
        assertThat(getJson("/gpa", token).path("cgpa").decimalValue()).isPositive();
        assertThat(getJson("/timetable/week", token).path("days").size()).isEqualTo(6);
    }

    @Test
    void realAccountsCannotLoadSampleData() throws Exception {
        String a = register();
        mvc.perform(post("/demo/sample").header("Authorization", a)).andExpect(status().isForbidden());
    }

    @Test
    void deletingMyDataLeavesOtherStudentsAlone() throws Exception {
        String a = register(), b = register();
        loadSample(a);
        loadSample(b);
        mvc.perform(delete("/me/data").header("Authorization", a)).andExpect(status().isOk());
        assertThat(getJson("/attendance/summary", a).path("subjects").size()).isZero();
        assertThat(getJson("/me", a).path("hasData").asBoolean()).isFalse();
        assertThat(getJson("/attendance/summary", b).path("subjects").size()).isPositive();
    }

    private static JsonNode find(JsonNode subjects, String code) {
        for (JsonNode s : subjects) {
            if (s.path("subjectCode").asText().equals(code)) {
                return s;
            }
        }
        throw new AssertionError("no subject " + code + " in " + subjects);
    }
}
