package dev.luigrocha.finance.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** A rule can be removed (design critique M3); an unknown id is a 404. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CategoryRuleDeleteIntegrationTest {

    private static final String RULES = "/api/v1/spaces/1/category-rules";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CategoryRuleRepository rules;

    @Test
    void deletesARuleOfTheSpaceAndAnswers404ForAnUnknownOne() throws Exception {
        mvc.perform(post(RULES).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pattern\":\"PADARIA DEMO\",\"category\":\"OTHER\",\"priority\":10}"))
                .andExpect(status().isCreated());
        CategoryRule created = rules.findBySpaceIdOrderByPriorityDescIdAsc(1L).stream()
                .filter(r -> r.getPattern().equals("PADARIA DEMO")).findFirst().orElseThrow();

        mvc.perform(delete(RULES + "/" + created.getId())).andExpect(status().isNoContent());
        assertThat(rules.findById(created.getId())).isEmpty();

        mvc.perform(delete(RULES + "/" + created.getId())).andExpect(status().isNotFound());
    }
}
