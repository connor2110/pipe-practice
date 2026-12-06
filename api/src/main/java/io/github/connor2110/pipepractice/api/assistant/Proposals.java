package io.github.connor2110.pipepractice.api.assistant;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.name.TuneNames;
import io.github.connor2110.pipepractice.api.name.UnlistedTuneNames;
import io.github.connor2110.pipepractice.api.tune.TuneRepository;
import io.github.connor2110.pipepractice.api.tune.TuneRequest;
import io.github.connor2110.pipepractice.api.tune.TuneResponse;
import io.github.connor2110.pipepractice.api.tune.TuneService;
import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * The assistant's proposals (DESIGN.md, "Locking it down": every change is confirmed). Proposing
 * saves nothing of the piper's: it keeps what would be done. Applying, when the piper says yes, is
 * Birl's own code through the same services and checks as the screens, as the signed-in piper,
 * and notes what it made, so Undo can take it back. Nothing here deletes anything the piper made
 * themselves.
 */
@Service
public class Proposals {

    static final String ADD_TUNES = "ADD_TUNES";

    /** At most this many tunes in one list. */
    static final int MAX_TUNES = 300;

    /** A tune as the assistant read it from the piper's list. */
    public record Read(String name, String type, boolean typeFromList) {
    }

    /** A proposal as the app shows it (DESIGN.md, "Import preview"). */
    public record Proposal(UUID id, String kind, TuneImport tunes) {
    }

    /** What applying did, in one line, with what was left for the piper. */
    public record Done(String text, int added, List<String> left) {
    }

    private final ProposalRepository proposals;
    private final TuneService tunes;
    private final TuneRepository stored;
    private final FixedSetRepository fixedSets;
    private final UnlistedTuneNames catalogue;
    private final ObjectMapper json;

    Proposals(ProposalRepository proposals, TuneService tunes, TuneRepository stored, FixedSetRepository fixedSets,
            UnlistedTuneNames catalogue, ObjectMapper json) {
        this.proposals = proposals;
        this.tunes = tunes;
        this.stored = stored;
        this.fixedSets = fixedSets;
        this.catalogue = catalogue;
        this.json = json;
    }

    /**
     * Proposes adding these tunes, each placed by Birl, not by the model: the catalogue's spelling
     * and type when the catalogue has the name (one type there wins over anything else; two leave
     * it for the piper); else the type the piper's list gave, if it gave one; else none, for the
     * piper to choose. Names the piper already has are left out, and named. Nothing is added yet.
     */
    @Transactional
    public Proposal proposeTunes(List<Read> read) {
        if (read.size() > MAX_TUNES) {
            throw new IllegalArgumentException("At most " + MAX_TUNES + " tunes at once");
        }
        Set<String> have = new HashSet<>();
        for (TuneResponse tune : tunes.list()) {
            have.add(key(tune.name()));
        }
        Set<String> seen = new HashSet<>();
        List<TuneImport.Tune> toAdd = new ArrayList<>();
        List<String> alreadyHave = new ArrayList<>();
        for (Read tune : read) {
            String name = tune.name() == null ? "" : tune.name().strip();
            if (name.isEmpty() || name.length() > 200) {
                continue;
            }
            TuneImport.Tune placed = place(name, typeOf(tune.type()), tune.typeFromList());
            if (!seen.add(key(placed.name()))) {
                continue;
            }
            if (have.contains(key(placed.name()))) {
                alreadyHave.add(placed.name());
            } else {
                toAdd.add(placed);
            }
        }
        TuneImport preview = new TuneImport(List.copyOf(toAdd), List.copyOf(alreadyHave));
        ProposalEntity saved = proposals.save(new ProposalEntity(ADD_TUNES, json.writeValueAsString(preview)));
        return new Proposal(saved.getId(), ADD_TUNES, preview);
    }

    private TuneImport.Tune place(String name, TuneType given, boolean fromList) {
        List<TuneNames.Suggestion> known = catalogue.matching(name);
        if (known.size() == 1) {
            return new TuneImport.Tune(known.getFirst().name(), known.getFirst().type(), TuneImport.Source.CATALOGUE);
        }
        if (known.size() > 1) {
            // The catalogue has it under two types: the list may say which; if not, the piper.
            return known.stream().filter(entry -> fromList && entry.type() == given).findFirst()
                    .map(entry -> new TuneImport.Tune(entry.name(), entry.type(), TuneImport.Source.CATALOGUE))
                    .orElse(new TuneImport.Tune(known.getFirst().name(), null, TuneImport.Source.UNKNOWN));
        }
        if (fromList && given != null) {
            return new TuneImport.Tune(name, given, TuneImport.Source.LIST);
        }
        return new TuneImport.Tune(name, null, TuneImport.Source.UNKNOWN);
    }

    private static TuneType typeOf(String code) {
        if (code == null) {
            return null;
        }
        try {
            return TuneType.valueOf(code);
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    /**
     * Adds the proposal's tunes, as the piper confirmed it: each with its type, or the one the
     * piper chose for it ({@code chosen}, by name); a tune with neither is left out and named.
     */
    @Transactional
    public Done apply(UUID id, Map<String, TuneType> chosen) {
        ProposalEntity proposal = find(id);
        if (proposal.isApplied()) {
            throw new ConflictException("That's already done");
        }
        TuneImport preview = json.readValue(proposal.getPayload(), TuneImport.class);
        List<Long> added = new ArrayList<>();
        List<String> left = new ArrayList<>();
        for (TuneImport.Tune tune : preview.tunes()) {
            TuneType type = tune.type() != null ? tune.type() : chosen.get(tune.name());
            if (type == null) {
                left.add(tune.name());
                continue;
            }
            PiobaireachdLength size = type == TuneType.PIOBAIREACHD ? PiobaireachdLength.MEDIUM : null;
            added.add(tunes.add(new TuneRequest(tune.name(), type, null, size, null, null, null, null, null)).id());
        }
        proposal.applied(json.writeValueAsString(added));
        String text = "Added " + count(added.size()) + "."
                + (left.isEmpty() ? "" : " " + left.size() + " still need" + (left.size() == 1 ? "s" : "") + " a type.");
        return new Done(text, added.size(), left);
    }

    /**
     * Takes back what applying the proposal added. A tune the piper has since put in a fixed set
     * stays (it's theirs now), and is counted.
     */
    @Transactional
    public Done undo(UUID id) {
        ProposalEntity proposal = find(id);
        if (!proposal.isApplied() || proposal.isUndone()) {
            throw new ConflictException("There's nothing to undo");
        }
        List<Long> added = json.readValue(proposal.getMade(), new TypeReference<List<Long>>() { });
        int removed = 0;
        int kept = 0;
        // Checked first, not caught: an exception out of TuneService.delete would mark this whole
        // transaction for rollback, and the undo would fail.
        for (long tune : added) {
            if (stored.findOneById(tune).isEmpty()) {
                continue; // Deleted by the piper since: nothing to take back.
            }
            if (!fixedSets.containingTune(tune).isEmpty()) {
                kept++; // In a set since: it's theirs now.
                continue;
            }
            tunes.delete(tune);
            removed++;
        }
        proposal.undone();
        String text = "Took " + count(removed) + " back out."
                + (kept == 0 ? "" : " " + kept + " stay" + (kept == 1 ? "s" : "") + ", as you've put them in a set.");
        return new Done(text, removed, List.of());
    }

    private ProposalEntity find(UUID id) {
        return proposals.findOneById(id).orElseThrow(() -> new NotFoundException("proposal", id.toString()));
    }

    private static String count(int tunes) {
        return tunes == 1 ? "1 tune" : tunes + " tunes";
    }

    private static String key(String name) {
        return name.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
