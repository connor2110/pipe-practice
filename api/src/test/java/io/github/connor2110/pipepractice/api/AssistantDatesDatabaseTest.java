package io.github.connor2110.pipepractice.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.connor2110.pipepractice.api.assistant.DateChanges;
import io.github.connor2110.pipepractice.api.assistant.DateChanges.Asked;
import io.github.connor2110.pipepractice.api.assistant.PiperChanges;
import io.github.connor2110.pipepractice.api.assistant.Proposals;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * The dates to be ready for through the assistant (builder note 54): dates to add as one card with a
 * tick each, and one date changed or removed; nothing saved until the piper's yes, and Undo. Days
 * are counted from today, so the tests hold whenever they run. All data is made up.
 */
@DatabaseTest
class AssistantDatesDatabaseTest {

    private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Europe/London"));

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DateChanges dates;

    @Autowired
    private PiperChanges changes;

    @BeforeEach
    void startEmpty() {
        Tables.empty(jdbc);
    }

    private MvcTestResult apply(Object proposalId, String json) {
        return mvc.post().uri("/assistant/proposals/" + proposalId + "/apply").contentType(MediaType.APPLICATION_JSON)
                .content(json).exchange();
    }

    private MvcTestResult undo(Object proposalId) {
        return mvc.post().uri("/assistant/proposals/" + proposalId + "/undo").contentType(MediaType.APPLICATION_JSON)
                .content("{}").exchange();
    }

    private List<String> kept() {
        return jdbc.queryForList("SELECT name || ' ' || day FROM ready_date ORDER BY day, name", String.class);
    }

    private void have(String name, LocalDate day) {
        mvc.post().uri("/dates").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"" + name + "\", \"day\": \"" + day + "\"}").exchange();
    }

    @Test
    void datesAreProposedAsOneCardSavedOnlyWithTheYesAndUndone() {
        have("Winter competition", TODAY.plusDays(20));
        Proposals.Proposal card = dates.proposeDates(List.of(
                new Asked("Spring competition", TODAY.plusDays(90), true),
                new Asked("winter  Competition", TODAY.plusDays(20), true),
                new Asked("Band dinner", TODAY.plusDays(30), false),
                new Asked("Spring competition", TODAY.plusDays(90), true)), TODAY);

        // The piper's own date is left out and counted; the one asked twice is there once; the one
        // the assistant wasn't sure of is unticked.
        assertThat(card.kind()).isEqualTo("ADD_DATES");
        assertThat(card.dates().dates()).extracting(date -> date.name() + " " + date.ticked())
                .containsExactly("Spring competition true", "Band dinner false");
        assertThat(card.dates().alreadyHave()).singleElement().asString().startsWith("winter  Competition, ");
        assertThat(kept()).containsExactly("Winter competition " + TODAY.plusDays(20));

        assertThat(apply(card.id(), "{}")).hasStatusOk().bodyJson().extractingPath("$.text").isEqualTo("Added 1 date.");
        assertThat(kept()).containsExactly("Winter competition " + TODAY.plusDays(20),
                "Spring competition " + TODAY.plusDays(90));

        assertThat(undo(card.id())).hasStatusOk().bodyJson().extractingPath("$.text").isEqualTo("Removed 1 date again.");
        assertThat(kept()).containsExactly("Winter competition " + TODAY.plusDays(20));
    }

    @Test
    void theTicksThePiperLeftAreWhatIsAdded() {
        Proposals.Proposal card = dates.proposeDates(List.of(
                new Asked("Spring competition", TODAY.plusDays(90), true),
                new Asked("Band dinner", TODAY.plusDays(30), false),
                new Asked("Summer games", TODAY.plusDays(150), true)), TODAY);

        // Spring cleared, the unsure one ticked.
        assertThat(apply(card.id(), "{\"dates\": [1, 2]}")).hasStatusOk().bodyJson().extractingPath("$.added").isEqualTo(2);
        assertThat(kept()).containsExactly("Band dinner " + TODAY.plusDays(30), "Summer games " + TODAY.plusDays(150));
    }

    @Test
    void aDateAddedMeanwhileIsPassedOverAndSaid() {
        Proposals.Proposal card = dates.proposeDates(List.of(new Asked("Spring competition", TODAY.plusDays(90), true),
                new Asked("Summer games", TODAY.plusDays(150), true)), TODAY);
        have("Spring Competition", TODAY.plusDays(90));

        assertThat(apply(card.id(), "{}")).hasStatusOk().bodyJson().extractingPath("$.text").asString()
                .isEqualTo("Added 1 date. Left out: Spring competition (you have it already).");
        // Undo takes back only what the yes added.
        undo(card.id());
        assertThat(kept()).containsExactly("Spring Competition " + TODAY.plusDays(90));
    }

    // drone's review of #177: a date the piper has changed since the yes is theirs, and Undo leaves it.
    @Test
    void undoLeavesAnAddedDateThePiperHasChangedSince() {
        Proposals.Proposal card = dates.proposeDates(List.of(new Asked("Spring competition", TODAY.plusDays(90), true),
                new Asked("Summer games", TODAY.plusDays(150), true)), TODAY);
        apply(card.id(), "{}");
        long spring = jdbc.queryForObject("SELECT id FROM ready_date WHERE name = 'Spring competition'", Long.class);
        mvc.put().uri("/dates/" + spring).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Spring championship\", \"day\": \"" + TODAY.plusDays(91) + "\"}").exchange();

        assertThat(undo(card.id())).bodyJson().extractingPath("$.text")
                .isEqualTo("Removed 1 date again. 1 left as you've changed it since.");
        assertThat(kept()).containsExactly("Spring championship " + TODAY.plusDays(91));
    }

    // drone's review of #177: checked when proposed, so the piper never confirms a card that fails.
    @Test
    void aChangeThatWouldFailIsRefusedWhenProposed() {
        have("Winter competition", TODAY.plusDays(20));
        have("Spring competition", TODAY.plusDays(90));
        long winter = jdbc.queryForObject("SELECT id FROM ready_date WHERE name = 'Winter competition'", Long.class);

        assertThatIllegalArgumentException().isThrownBy(() -> dates.proposeChange(winter, "a".repeat(101), null, false))
                .withMessageContaining("at most 100");
        assertThatIllegalArgumentException().isThrownBy(() -> dates.proposeChange(winter, "spring  Competition",
                TODAY.plusDays(90), false)).withMessageContaining("already has");
        // The same name on another day is fine.
        assertThat(dates.proposeChange(winter, "Spring competition", TODAY.plusDays(30), false).kind()).isEqualTo("CHANGE_DATE");
    }

    @Test
    void aPastDateANamelessOneOrTooManyAreRefusedForTheAssistantToMend() {
        assertThatIllegalArgumentException().isThrownBy(() -> dates.proposeDates(
                List.of(new Asked("Last year's games", TODAY.minusDays(1), true)), TODAY)).withMessageContaining("has passed");
        assertThatIllegalArgumentException().isThrownBy(() -> dates.proposeDates(
                List.of(new Asked(" ", TODAY.plusDays(1), true)), TODAY));
        assertThatIllegalArgumentException().isThrownBy(() -> dates.proposeDates(
                List.of(new Asked("Games", null, true)), TODAY));
        assertThatIllegalArgumentException().isThrownBy(() -> dates.proposeDates(List.of(), TODAY));
        assertThat(kept()).isEmpty();
    }

    @Test
    void oneDateIsChangedOrRemovedWithTheYesAndPutBackWithUndo() {
        have("Winter competition", TODAY.plusDays(20));
        long id = jdbc.queryForObject("SELECT id FROM ready_date", Long.class);
        assertThat(dates.toCome(TODAY)).extracting(date -> date.name()).containsExactly("Winter competition");

        Proposals.Proposal change = dates.proposeChange(id, "Winter championship", TODAY.plusDays(21), false);
        assertThat(change.change().lines()).singleElement().satisfies(line -> assertThat(line.after())
                .startsWith("Winter championship, "));
        assertThat(kept()).containsExactly("Winter competition " + TODAY.plusDays(20));
        apply(change.id(), "{}");
        assertThat(kept()).containsExactly("Winter championship " + TODAY.plusDays(21));
        undo(change.id());
        assertThat(kept()).containsExactly("Winter competition " + TODAY.plusDays(20));

        Proposals.Proposal removal = dates.proposeChange(id, null, null, true);
        apply(removal.id(), "{}");
        assertThat(kept()).isEmpty();
        undo(removal.id());
        assertThat(kept()).containsExactly("Winter competition " + TODAY.plusDays(20));
    }

    @Test
    void aChangeToADateChangedSinceIsRefusedAndAnUndoLeavesIt() {
        have("Winter competition", TODAY.plusDays(20));
        long id = jdbc.queryForObject("SELECT id FROM ready_date", Long.class);
        Proposals.Proposal change = dates.proposeChange(id, "Winter championship", null, false);
        // Changed on another device before the yes.
        mvc.put().uri("/dates/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Winter games\", \"day\": \"" + TODAY.plusDays(20) + "\"}").exchange();
        assertThat(apply(change.id(), "{}")).hasStatus(HttpStatus.CONFLICT);
        assertThat(kept()).containsExactly("Winter games " + TODAY.plusDays(20));

        Proposals.Proposal again = dates.proposeChange(id, "Winter championship", null, false);
        apply(again.id(), "{}");
        mvc.put().uri("/dates/" + id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"Winter final\", \"day\": \"" + TODAY.plusDays(20) + "\"}").exchange();
        assertThat(undo(again.id())).bodyJson().extractingPath("$.text").asString().startsWith("You've changed that date since");
        assertThat(kept()).containsExactly("Winter final " + TODAY.plusDays(20));
    }

    // drone's review of #171: a settings card leaves the dates alone, so another date taking charge
    // between the card and the yes (or the Undo) neither refuses it nor is undone by it.
    @Test
    void aSettingsCardLeavesTheDatesAlone() {
        have("Winter competition", TODAY.plusDays(20));
        Proposals.Proposal card = changes.proposeSettings(new PiperChanges.SettingsAsked(45, null, null, null, false,
                null, null, null));
        have("Christmas concert", TODAY.plusDays(5));
        assertThat(apply(card.id(), "{}")).hasStatusOk();
        assertThat(kept()).containsExactly("Christmas concert " + TODAY.plusDays(5), "Winter competition " + TODAY.plusDays(20));

        long christmas = jdbc.queryForObject("SELECT id FROM ready_date WHERE name = 'Christmas concert'", Long.class);
        mvc.delete().uri("/dates/" + christmas).exchange();
        assertThat(undo(card.id())).hasStatusOk().bodyJson().extractingPath("$.text").isEqualTo("Put your settings back as they were.");
        assertThat(kept()).containsExactly("Winter competition " + TODAY.plusDays(20));
        assertThat(jdbc.queryForObject("SELECT usual_minutes FROM settings WHERE account_id = 1", Integer.class)).isEqualTo(30);
    }
}
