package io.github.connor2110.pipepractice.api.tune;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.settings.UsualLengths;
import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** The web layer alone, with the service stood in: no database needed. */
@WebMvcTest({TuneController.class, TuneTypeController.class})
// The controllers alone: who may call them is SecurityConfig's, tested in SignInDatabaseTest.
@AutoConfigureMockMvc(addFilters = false)
class TuneControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private TuneService tunes;

    @MockitoBean
    private UsualLengths usualLengths;

    @BeforeEach
    void enginesDefaults() {
        Map<TuneType, Integer> defaults = new EnumMap<>(TuneType.class);
        for (TuneType type : TuneType.values()) {
            type.defaultLength().ifPresent(length -> defaults.put(type, (int) length.toSeconds()));
        }
        given(usualLengths.all()).willReturn(defaults);
        Map<PiobaireachdLength, Integer> sizes = new EnumMap<>(PiobaireachdLength.class);
        for (PiobaireachdLength size : PiobaireachdLength.values()) {
            sizes.put(size, (int) size.length().toSeconds());
        }
        given(usualLengths.piobaireachd()).willReturn(sizes);
        given(usualLengths.of(any())).willAnswer(call -> Optional.ofNullable(defaults.get(call.<TuneType>getArgument(0))));
    }

    @Test
    void addingATuneAnswers201WithItsAddress() {
        given(tunes.add(any())).willReturn(new TuneResponse(7, "Reel A", TuneType.REEL, 50, 4, "", true, false, null, 0));

        var result = mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "Reel A", "type": "REEL"}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.CREATED).hasHeader("Location", "/tunes/7");
        assertThat(result).bodyJson().extractingPath("$.lengthSeconds").isEqualTo(50);
    }

    @Test
    void aTuneNeedsANameAndAType() {
        var result = mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": " "}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void anUnknownTypeIsABadRequest() {
        var result = mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "Polka A", "type": "POLKA"}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void aMissingTuneIsA404ProblemDetail() {
        given(tunes.get(9)).willThrow(new NotFoundException("tune", 9));

        var result = mvc.get().uri("/tunes/9").exchange();

        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("No tune with id 9");
    }

    @Test
    void aPiobaireachdWithNoLengthIsABadRequestThatSaysWhy() {
        given(tunes.add(any())).willAnswer(call -> {
            call.<TuneRequest>getArgument(0).resolvedLengthSeconds(usualLengths::of, usualLengths::ofSize);
            throw new AssertionError("unreachable");
        });

        var result = mvc.post().uri("/tunes").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"name": "Piobaireachd A", "type": "PIOBAIREACHD"}
                        """)
                .exchange();

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.detail").asString().contains("piobaireachdLength");
    }

    @Test
    void listsTheTuneTypesWithTheirDefaults() {
        var result = mvc.get().uri("/tune-types").exchange();

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$[0].name").isEqualTo("2/4 march");
        assertThat(result).bodyJson().extractingPath("$[0].defaultLengthSeconds").isEqualTo(110);
        assertThat(result).bodyJson().extractingPath("$[13].lengthChoices[2].lengthSeconds").isEqualTo(1200);
        // 4/4 and 12/8 marches: 2 parts at 1:35 (Connor, 5 Dec 2026).
        assertThat(result).bodyJson().extractingPath("$[2].name").isEqualTo("4/4 march");
        assertThat(result).bodyJson().extractingPath("$[2].defaultLengthSeconds").isEqualTo(95);
        assertThat(result).bodyJson().extractingPath("$[2].usualParts").isEqualTo(2);
        assertThat(result).bodyJson().extractingPath("$[5].name").isEqualTo("12/8 march");
        assertThat(result).bodyJson().extractingPath("$[5].defaultLengthSeconds").isEqualTo(95);
        assertThat(result).bodyJson().extractingPath("$[5].usualParts").isEqualTo(2);
        // The parts a type's usual length assumes: a 2/4 march has four, a 3/4 two, a piobaireachd none.
        assertThat(result).bodyJson().extractingPath("$[0].usualParts").isEqualTo(4);
        assertThat(result).bodyJson().extractingPath("$[1].usualParts").isEqualTo(2);
        assertThat(result).bodyJson().extractingPath("$[13].usualParts").isNull();
        // Jigs by time signature (Connor, 8 Dec 2026): 6/8, 9/8 and 12/8, each 4 parts at 1:05.
        for (int i = 9; i <= 11; i++) {
            assertThat(result).bodyJson().extractingPath("$[" + i + "].defaultLengthSeconds").isEqualTo(65);
            assertThat(result).bodyJson().extractingPath("$[" + i + "].usualParts").isEqualTo(4);
        }
        assertThat(result).bodyJson().extractingPath("$[9].name").isEqualTo("6/8 jig");
        assertThat(result).bodyJson().extractingPath("$[10].name").isEqualTo("9/8 jig");
        assertThat(result).bodyJson().extractingPath("$[11].name").isEqualTo("12/8 jig");
    }
}
