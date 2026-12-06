package io.github.connor2110.pipepractice.api.plan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.format.FormatRepository;
import io.github.connor2110.pipepractice.engine.model.Block;
import io.github.connor2110.pipepractice.engine.model.ItemKind;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** How a plan's blocks are checked, with the database stood in. */
@WebMvcTest(SessionPlanController.class)
// The checks are PlanService's, with the database stood in for below.
@Import(PlanService.class)
// The controllers alone: who may call them is SecurityConfig's, tested in SignInDatabaseTest.
@AutoConfigureMockMvc(addFilters = false)
class SessionPlanControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private SessionPlanRepository plans;

    @MockitoBean
    private FormatRepository formats;

    @MockitoBean
    private FixedSetRepository fixedSets;

    @MockitoBean
    private EntityManager entities;

    private MvcTestResult add(String blocks) {
        return mvc.post().uri("/session-plans").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Plan A\", \"blocks\": " + blocks + "}").exchange();
    }

    @Test
    void eachKindTakesOnlyItsOwnFields() {
        assertThat(add("[{\"kind\": \"FORMAT\", \"format\": \"msr\", \"type\": \"REEL\"}]"))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail")
                .isEqualTo("A FORMAT block needs a format, and nothing else");
        assertThat(add("[{\"kind\": \"TYPE\", \"size\": 3}]"))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail")
                .isEqualTo("A TYPE block needs a type (and a size), nothing else");
        assertThat(add("[{\"kind\": \"ANY_FIXED_SET\", \"fixedSetId\": 1}]"))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail")
                .isEqualTo("An ANY_FIXED_SET block takes only a count");
        assertThat(add("[{\"kind\": \"FIXED_SET\"}]"))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail")
                .isEqualTo("A FIXED_SET block needs a fixedSetId, and nothing else");
    }

    @Test
    void aPlanNeedsANameAndAtLeastOneBlock() {
        assertThat(mvc.post().uri("/session-plans").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Plan A\", \"blocks\": []}").exchange()).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(add("[{\"kind\": \"FORMAT\", \"format\": \"msr\", \"count\": 0}]")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aBuiltInFormatIsKnownWithoutTheDatabase() {
        given(plans.save(any())).willAnswer(call -> {
            SessionPlanEntity saved = call.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 1L); // As the database would.
            return saved;
        });

        assertThat(add("[{\"kind\": \"FORMAT\", \"format\": \"hornpipe-and-jig\"}]")).hasStatus(HttpStatus.CREATED);
        assertThat(add("[{\"kind\": \"FORMAT\", \"format\": \"polka\"}]")).hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson().extractingPath("$.detail").isEqualTo("No format with id polka");
    }

    @Test
    void severalTunesOfOneTypeAreSavedAsOneItem() {
        given(plans.save(any())).willAnswer(call -> {
            SessionPlanEntity saved = call.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 1L); // As the database would.
            return saved;
        });

        // "Two sets of three" is one block of six, and the engine sees one item of six.
        MvcTestResult added = add("[{\"kind\": \"TYPE\", \"type\": \"MARCH_6_8\", \"size\": 3, \"count\": 2}]");
        assertThat(added).hasStatus(HttpStatus.CREATED).bodyJson().extractingPath("$.blocks[0].size").isEqualTo(6);
        assertThat(added).bodyJson().extractingPath("$.blocks[0].count").isEqualTo(1);
        assertThat(new PlanBlock(PlanBlock.Kind.TYPE, null, TuneType.MARCH_6_8, 6, null, 1).toEngine())
                .isEqualTo(new Block(new ItemKind.OfType(TuneType.MARCH_6_8, 6), 1));

        // Piobaireachd are each an item of their own, so a short night can drop the second.
        MvcTestResult piobaireachd = add("[{\"kind\": \"TYPE\", \"type\": \"PIOBAIREACHD\", \"size\": 1, \"count\": 2}]");
        assertThat(piobaireachd).hasStatus(HttpStatus.CREATED).bodyJson().extractingPath("$.blocks[0].size").isEqualTo(1);
        assertThat(piobaireachd).bodyJson().extractingPath("$.blocks[0].count").isEqualTo(2);
        assertThat(add("[{\"kind\": \"TYPE\", \"type\": \"PIOBAIREACHD\", \"size\": 3}]")).bodyJson()
                .extractingPath("$.blocks[0].count").isEqualTo(3);
        assertThat(new PlanBlock(PlanBlock.Kind.TYPE, null, TuneType.PIOBAIREACHD, 1, null, 2).toEngine())
                .isEqualTo(new Block(new ItemKind.OfType(TuneType.PIOBAIREACHD, 1), 2));

        assertThat(add("[{\"kind\": \"TYPE\", \"type\": \"REEL\", \"size\": 5, \"count\": 5}]"))
                .hasStatus(HttpStatus.BAD_REQUEST).bodyJson().extractingPath("$.detail")
                .isEqualTo("A TYPE block takes at most 20 tunes");
    }

    @Test
    void anOwnFormatMustBeNamedByItsIdExactly() {
        given(formats.existsById(7L)).willReturn(true);

        // Stored as typed, "007" would never match the engine's "7".
        for (String spelling : new String[] {"007", "+7", "7 "}) {
            assertThat(add("[{\"kind\": \"FORMAT\", \"format\": \"" + spelling + "\"}]"))
                    .hasStatus(HttpStatus.BAD_REQUEST);
        }
    }
}
