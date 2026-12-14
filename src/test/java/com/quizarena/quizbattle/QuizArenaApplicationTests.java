package com.quizarena.quizbattle;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizarena.quizbattle.config.GameSettingsBean;
import com.quizarena.quizbattle.model.Question;
import com.quizarena.quizbattle.service.QuestionParserService;
import com.quizarena.quizbattle.service.ScoringStrategy;
import com.quizarena.quizbattle.service.StandardScoringStrategy;
import com.quizarena.quizbattle.service.StreakScoringStrategy;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:quizarena_test;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.show-sql=false"
})
class QuizArenaApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private GameSettingsBean gameSettingsBean;

    @Autowired
    private ScoringStrategy scoringStrategy;

    @Autowired
    private QuestionParserService parserService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoadsXmlBeanAndStreakScoringProfile() {
        assertThat(gameSettingsBean.getDefaultRoomSize()).isEqualTo(20);
        assertThat(gameSettingsBean.getQuestionTimerSeconds()).isEqualTo(20);
        assertThat(scoringStrategy).isInstanceOf(StreakScoringStrategy.class);
    }

    @Test
    void parserHandlesMalformedLinesAndSanitizesAnswers() {
        String raw = "\n"
                + "  What is 2+2?  | 3 | 4 | 5 | 6 | b |  math \n"
                + "malformed line without pipes\n"
                + "Bad option|A|B|C|D|Z|Science\n"
                + "Empty field||B|C|D|A|Science\n"
                + "Capital of France? | Berlin | Madrid | Paris | Rome | c | geography\n";

        List<Question> parsed = parserService.parseBulkQuestions(raw);
        assertThat(parsed).hasSize(2);
        assertThat(parsed.get(0).getCorrectOption()).isEqualTo("B");
        assertThat(parsed.get(0).getCategory()).isEqualTo("Math");
        assertThat(parsed.get(1).getCorrectOption()).isEqualTo("C");
        assertThat(parsed.get(1).getCategory()).isEqualTo("Geography");

        assertThat(parserService.sanitizeAnswer("  a ")).isEqualTo("A");
        assertThat(parserService.sanitizeAnswer("invalid")).isEmpty();
        assertThat(parserService.sanitizeAnswer(null)).isEmpty();
    }

    @Test
    void parserHandlesSimpleQaBlocksAndTabSeparatedRows() {
        String qaAndTsv = """
                1. What planet is known as the Red Planet?
                A) Venus
                B) Mars
                C) Jupiter
                D) Saturn
                Answer: B
                Category: Science

                Which ocean is the largest?
                A. Atlantic
                B. Indian
                C. Pacific
                D. Arctic
                Answer: Pacific

                What is 5 + 7?\t10\t11\t12\t13\tC
                """;

        List<Question> parsed = parserService.parseBulkQuestions(qaAndTsv, "General Knowledge");
        assertThat(parsed).hasSize(3);
        assertThat(parsed.get(0).getPrompt()).isEqualTo("What planet is known as the Red Planet?");
        assertThat(parsed.get(0).getCorrectOption()).isEqualTo("B");
        assertThat(parsed.get(0).getCategory()).isEqualTo("Science");

        assertThat(parsed.get(1).getCorrectOption()).isEqualTo("C");
        assertThat(parsed.get(1).getCategory()).isEqualTo("General Knowledge");

        assertThat(parsed.get(2).getCorrectOption()).isEqualTo("C");
        assertThat(parsed.get(2).getCategory()).isEqualTo("General Knowledge");
    }

    @Test
    void structuredJsonImportWorks() throws Exception {
        String jsonPayload = """
                {
                  "defaultCategory": "Space",
                  "questions": [
                    {
                      "prompt": "Which planet has the most prominent rings?",
                      "optionA": "Mercury",
                      "optionB": "Saturn",
                      "optionC": "Mars",
                      "optionD": "Earth",
                      "correctOption": "B",
                      "category": ""
                    }
                  ]
                }
                """;

        mockMvc.perform(post("/api/questions/bulk")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.savedCount").value(1))
                .andExpect(jsonPath("$.stats[?(@.category=='Space')].count").value(1));

        jdbcTemplate.update("DELETE FROM questions WHERE category = 'Space'");
    }

    @Test
    void standardVsStreakScoringCalculation() {
        StandardScoringStrategy standard = new StandardScoringStrategy();
        StreakScoringStrategy streak = new StreakScoringStrategy();

        assertThat(standard.calculatePoints(true, 3, 2000L, 20)).isEqualTo(1000);
        assertThat(standard.calculatePoints(false, 0, 2000L, 20)).isZero();

        int firstStreak = streak.calculatePoints(true, 1, 2000L, 20);
        int thirdStreak = streak.calculatePoints(true, 3, 2000L, 20);
        assertThat(thirdStreak).isGreaterThan(firstStreak);
        assertThat(streak.calculatePoints(false, 0, 2000L, 20)).isZero();
    }

    @Test
    void fullEndToEndGameplayFlowWorks() throws Exception {
        String bulkPayload = """
                What planet is known as the Red Planet?|Venus|Mars|Jupiter|Saturn|B|Science
                What chemical symbol represents Gold?|Ag|Gd|Au|Go|C|Science
                What is the capital city of Japan?|Osaka|Kyoto|Tokyo|Sapporo|C|Geography
                """;

        // 1. Import bulk questions via JdbcTemplate batch insert
        mockMvc.perform(post("/api/questions/bulk")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content(bulkPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.savedCount").value(3));

        // 2. Query category stats via JdbcTemplate RowMapper GROUP BY
        mockMvc.perform(get("/api/questions/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalQuestions").value(3));

        // 3. Create a Science room
        MvcResult createResult = mockMvc.perform(post("/api/rooms/create")
                        .param("category", "Science"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomCode").isString())
                .andExpect(jsonPath("$.questionCount").value(2))
                .andReturn();

        JsonNode roomJson = objectMapper.readTree(createResult.getResponse().getContentAsString());
        String roomCode = roomJson.get("roomCode").asText();
        assertThat(roomCode).hasSize(4);

        // 4. Join two players
        MvcResult p1Result = mockMvc.perform(post("/api/rooms/{code}/join", roomCode)
                        .param("nickname", "Alice"))
                .andExpect(status().isOk())
                .andReturn();
        long aliceId = objectMapper.readTree(p1Result.getResponse().getContentAsString()).get("participantId").asLong();

        MvcResult p2Result = mockMvc.perform(post("/api/rooms/{code}/join", roomCode)
                        .param("nickname", "Bob"))
                .andExpect(status().isOk())
                .andReturn();
        long bobId = objectMapper.readTree(p2Result.getResponse().getContentAsString()).get("participantId").asLong();

        // 5. Pop Question 1 (must not leak correctOption)
        MvcResult q1Result = mockMvc.perform(get("/api/rooms/{code}/next", roomCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finished").value(false))
                .andExpect(jsonPath("$.correctOption").doesNotExist())
                .andReturn();
        long q1Id = objectMapper.readTree(q1Result.getResponse().getContentAsString()).get("questionId").asLong();

        // 6. Both players answer Question 1 (Alice correct & fast, Bob wrong)
        mockMvc.perform(post("/api/rooms/{code}/answer", roomCode)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"participantId\":" + aliceId + ",\"questionId\":" + q1Id + ",\"selectedOption\":\"b\",\"responseTimeMs\":1500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.streak").value(1));

        mockMvc.perform(post("/api/rooms/{code}/answer", roomCode)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"participantId\":" + bobId + ",\"questionId\":" + q1Id + ",\"selectedOption\":\"A\",\"responseTimeMs\":4000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(false))
                .andExpect(jsonPath("$.pointsEarned").value(0));

        // 7. Pop Question 2 and complete
        MvcResult q2Result = mockMvc.perform(get("/api/rooms/{code}/next", roomCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finished").value(false))
                .andReturn();
        long q2Id = objectMapper.readTree(q2Result.getResponse().getContentAsString()).get("questionId").asLong();

        mockMvc.perform(post("/api/rooms/{code}/answer", roomCode)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"participantId\":" + aliceId + ",\"questionId\":" + q2Id + ",\"selectedOption\":\"C\",\"responseTimeMs\":1200}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.correct").value(true))
                .andExpect(jsonPath("$.streak").value(2));

        // 8. Next call finishes room and returns ListIterator review summary
        mockMvc.perform(get("/api/rooms/{code}/next", roomCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.finished").value(true))
                .andExpect(jsonPath("$.reviewSummary.length()").value(2));

        // 9. Leaderboard returns TreeSet standings + formatted scorecard
        MvcResult lbResult = mockMvc.perform(get("/api/rooms/{code}/leaderboard", roomCode))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.standings[0].nickname").value("Alice"))
                .andExpect(jsonPath("$.standings[1].nickname").value("Bob"))
                .andReturn();

        JsonNode lbJson = objectMapper.readTree(lbResult.getResponse().getContentAsString());
        assertThat(lbJson.get("scorecard").asText()).contains("QUIZARENA MATCH SCORECARD");
        assertThat(lbJson.get("scorecard").asText()).contains("Alice");
    }
}
