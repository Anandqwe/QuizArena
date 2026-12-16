package com.quizarena.quizbattle;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:quizarena_v1_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class RestApiIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM match_history");
        jdbcTemplate.update("DELETE FROM participants");
        jdbcTemplate.update("DELETE FROM quiz_rooms");
        jdbcTemplate.update("DELETE FROM questions");
    }

    @Test
    void healthAndOpenApiEndpointsReturnMetadata() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("UP"))
                .andExpect(jsonPath("$.scoringProfile").isNotEmpty());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").value("3.0.3"))
                .andExpect(jsonPath("$.paths['/api/v1/questions']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/rooms']").exists());
    }

    @Test
    void questionCrudPaginationSearchAndValidationWork() throws Exception {
        // Validation error returns 400 with structured fieldErrors
        String invalidQuestion = """
                {
                  "prompt": "",
                  "optionA": "A",
                  "optionB": "B",
                  "optionC": "C",
                  "optionD": "D",
                  "correctOption": "Z",
                  "category": "Java"
                }
                """;
        mockMvc.perform(post("/api/v1/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidQuestion))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors.prompt").exists())
                .andExpect(jsonPath("$.fieldErrors.correctOption").exists());

        // Create question -> 201 Created + Location
        String validQuestion = """
                {
                  "prompt": "Which keyword is used to inherit a class in Java?",
                  "optionA": "implements",
                  "optionB": "extends",
                  "optionC": "inherits",
                  "optionD": "super",
                  "correctOption": "b",
                  "category": "java"
                }
                """;
        MvcResult createResult = mockMvc.perform(post("/api/v1/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validQuestion))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.correctOption").value("B"))
                .andExpect(jsonPath("$.category").value("Java"))
                .andReturn();

        long id = objectMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asLong();

        // Get by ID -> 200
        mockMvc.perform(get("/api/v1/questions/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id));

        // Search & filter -> 200 paginated
        mockMvc.perform(get("/api/v1/questions")
                        .param("category", "Java")
                        .param("search", "inherit")
                        .param("page", "0")
                        .param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(id));

        // Update -> 200
        String updatedQuestion = """
                {
                  "prompt": "Which keyword declares class inheritance in Java?",
                  "optionA": "implements",
                  "optionB": "extends",
                  "optionC": "using",
                  "optionD": "import",
                  "correctOption": "B",
                  "category": "Java"
                }
                """;
        mockMvc.perform(put("/api/v1/questions/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updatedQuestion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.prompt").value("Which keyword declares class inheritance in Java?"));

        // Delete -> 204, then GET -> 404
        mockMvc.perform(delete("/api/v1/questions/{id}", id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/v1/questions/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void v1RoomLifecycleGameplayAndMatchHistoryWork() throws Exception {
        // Seed 1 question
        String qPayload = """
                {
                  "prompt": "Which HTTP status means Created?",
                  "optionA": "200",
                  "optionB": "201",
                  "optionC": "204",
                  "optionD": "400",
                  "correctOption": "B",
                  "category": "Web"
                }
                """;
        MvcResult qRes = mockMvc.perform(post("/api/v1/questions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(qPayload))
                .andExpect(status().isCreated())
                .andReturn();
        long qId = objectMapper.readTree(qRes.getResponse().getContentAsString()).get("id").asLong();

        // Create room -> 201
        MvcResult roomRes = mockMvc.perform(post("/api/v1/rooms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"Web\",\"maxPlayers\":10,\"questionTimerSeconds\":15}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.maxPlayers").value(10))
                .andExpect(jsonPath("$.questionTimerSeconds").value(15))
                .andReturn();
        String code = objectMapper.readTree(roomRes.getResponse().getContentAsString()).get("roomCode").asText();

        // List & Get room
        mockMvc.perform(get("/api/v1/rooms").param("status", "WAITING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].roomCode").value(code));

        mockMvc.perform(get("/api/v1/rooms/{code}", code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomCode").value(code));

        // Join room -> 201
        MvcResult pRes = mockMvc.perform(post("/api/v1/rooms/{code}/participants", code)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"Priya\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long pId = objectMapper.readTree(pRes.getResponse().getContentAsString()).get("participantId").asLong();

        mockMvc.perform(get("/api/v1/rooms/{code}/participants", code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nickname").value("Priya"));

        // Fetch next question (does not leak correctOption)
        mockMvc.perform(get("/api/v1/rooms/{code}/questions/next", code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questionId").value(qId))
                .andExpect(jsonPath("$.correctOption").doesNotExist());

        // Submit answer
        mockMvc.perform(post("/api/v1/rooms/{code}/answers", code)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"participantId\":" + pId + ",\"questionId\":" + qId + ",\"selectedOption\":\"B\",\"responseTimeMs\":1100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(true));

        // Duplicate answer -> 409 Conflict
        mockMvc.perform(post("/api/v1/rooms/{code}/answers", code)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"participantId\":" + pId + ",\"questionId\":" + qId + ",\"selectedOption\":\"B\",\"responseTimeMs\":1100}"))
                .andExpect(status().isConflict());

        // Leaderboard & History
        mockMvc.perform(get("/api/v1/rooms/{code}/leaderboard", code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.standings[0].nickname").value("Priya"));

        mockMvc.perform(get("/api/v1/rooms/{code}/history", code)
                        .param("participantId", String.valueOf(pId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].participantNickname").value("Priya"))
                .andExpect(jsonPath("$[0].correct").value(true));

        // Deleting question referenced by match history -> 409 Conflict
        mockMvc.perform(delete("/api/v1/questions/{id}", qId))
                .andExpect(status().isConflict());

        // Close room -> FINISHED
        mockMvc.perform(post("/api/v1/rooms/{code}/close", code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FINISHED"));

        // Delete room -> 204
        mockMvc.perform(delete("/api/v1/rooms/{code}", code))
                .andExpect(status().isNoContent());

        JsonNode roomList = objectMapper.readTree(
                mockMvc.perform(get("/api/v1/rooms")).andReturn().getResponse().getContentAsString());
        assertThat(roomList).isEmpty();
    }
}
