package dev.luigrocha.finance.space;

import static dev.luigrocha.finance.space.SpaceRole.EDITOR;
import static dev.luigrocha.finance.space.SpaceRole.OWNER;
import static dev.luigrocha.finance.space.SpaceRole.VIEWER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.support.SpaceData;
import dev.luigrocha.finance.support.SpaceTeam;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * Security review 2026-12-07, findings #3 and #4: {@code ASSETS = NONE} hides asset values and net worth everywhere,
 * and moving money in or out of an asset needs {@code ASSETS EDIT}, not only {@code PAYMENTS EDIT}. Overrides are
 * written straight into {@code member_permission} so the test does not depend on the member-management rules.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AssetVisibilityIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SpaceService spaces;

    @Autowired
    private MemberService members;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private CurrentUser currentUser;

    private SpaceTeam team;
    private SpaceData data;
    private String base;

    @BeforeEach
    void setUp() throws Exception {
        team = SpaceTeam.create(jdbc, spaces, members);
        base = team.base();
        actAs(OWNER);
        data = SpaceData.populate(mvc, team.spaceId());
    }

    @Test
    void assetsNoneHidesTheListNetWorthAndTheProjectionStart() throws Exception {
        override(EDITOR, Section.ASSETS, AccessLevel.NONE);
        actAs(EDITOR);
        mvc.perform(get(base + "/assets")).andExpect(status().isForbidden());
        mvc.perform(get(base + "/goals")).andExpect(status().isForbidden());
        mvc.perform(get(base + "/dashboard/overview")).andExpect(status().isOk())
                .andExpect(jsonPath("$.kpis.netWorth").value(nullValue()))
                .andExpect(jsonPath("$.kpis.liquidAssets").value(nullValue()))
                .andExpect(jsonPath("$.kpis.reserveMonths").value(nullValue()));
        mvc.perform(get(base + "/dashboard/projection")).andExpect(status().isOk())
                .andExpect(jsonPath("$.startBalance").value(0))
                .andExpect(jsonPath("$.includesAssets").value(false));
    }

    @Test
    void assetsViewSeesTheFigures() throws Exception {
        actAs(VIEWER); // ASSETS VIEW by default
        mvc.perform(get(base + "/assets")).andExpect(status().isOk());
        mvc.perform(get(base + "/dashboard/overview")).andExpect(status().isOk())
                .andExpect(jsonPath("$.kpis.netWorth").value(4000.00)); // 5000 - the paid rent of SpaceData
        mvc.perform(get(base + "/dashboard/projection")).andExpect(jsonPath("$.startBalance").value(4000.00))
                .andExpect(jsonPath("$.includesAssets").value(true));
    }

    @Test
    void payingFromAnAssetNeedsAssetsEdit() throws Exception {
        override(VIEWER, Section.PAYMENTS, AccessLevel.EDIT); // ASSETS stays VIEW
        BigDecimal before = assetValue();
        long payment = scheduledPayment();

        actAs(VIEWER);
        mvc.perform(post(base + "/scheduled-payments/" + payment + "/pay").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2030-01\",\"fromAssetId\":" + data.asset() + ",\"amount\":3999.99}"))
                .andExpect(status().isForbidden());
        assertThat(assetValue()).isEqualByComparingTo(before);
        mvc.perform(post(base + "/scheduled-payments/" + payment + "/pay").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2030-01\"}"))
                .andExpect(status().isCreated());
        // A record that moved money from an asset cannot be deleted (which would give the money back) either.
        mvc.perform(delete(base + "/payment-records/" + data.paymentRecord())).andExpect(status().isForbidden());
        assertThat(assetValue()).isEqualByComparingTo(before);

        actAs(OWNER);
        mvc.perform(post(base + "/scheduled-payments/" + payment + "/pay").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"2030-02\",\"fromAssetId\":" + data.asset() + "}"))
                .andExpect(status().isCreated());
        assertThat(assetValue()).isEqualByComparingTo(before.subtract(new BigDecimal("10.00")));
    }

    private long scheduledPayment() throws Exception {
        String json = mvc.perform(post(base + "/scheduled-payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Gym (test)\",\"dayOfMonth\":3,\"amount\":10.00,\"currency\":\"BRL\","
                                + "\"type\":\"OTHER\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) com.jayway.jsonpath.JsonPath.read(json, "$.id")).longValue();
    }

    private BigDecimal assetValue() {
        return jdbc.queryForObject("SELECT \"value\" FROM asset WHERE id = ?", BigDecimal.class, data.asset());
    }

    private void override(SpaceRole role, Section section, AccessLevel level) {
        jdbc.update("INSERT INTO member_permission (member_id, section, access_level) VALUES (?, ?, ?)",
                team.member(role), section.name(), level.name());
    }

    private void actAs(SpaceRole role) {
        when(currentUser.id()).thenReturn(team.user(role));
    }
}
