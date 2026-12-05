package io.github.connor2110.pipepractice.api.tune;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** The web layer alone, with the service stood in: no database needed. */
@WebMvcTest({TuneController.class, TuneTypeController.class})
class TuneControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private TuneService tunes;

    @Test
    void addingATuneAnswers201WithItsAddress() {
        given(tunes.add(any())).willReturn(new TuneResponse(7, "Reel A", TuneType.REEL, 50, "", true));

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
            call.<TuneRequest>getArgument(0).resolvedLengthSeconds();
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
        assertThat(result).bodyJson().extractingPath("$[9].lengthChoices[2].lengthSeconds").isEqualTo(1200);
    }
}
