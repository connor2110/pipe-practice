package io.github.connor2110.pipepractice.api.tune;

import io.github.connor2110.pipepractice.engine.model.PiobaireachdLength;

import io.github.connor2110.pipepractice.api.ConflictException;
import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetEntity;
import io.github.connor2110.pipepractice.api.fixedset.FixedSetRepository;
import io.github.connor2110.pipepractice.api.name.TuneKeys;
import io.github.connor2110.pipepractice.api.name.UnlistedTuneNames;
import io.github.connor2110.pipepractice.engine.model.TuneKey;
import io.github.connor2110.pipepractice.engine.model.TuneType;
import io.github.connor2110.pipepractice.api.session.PracticeSessionRepository;
import io.github.connor2110.pipepractice.api.settings.UsualLengths;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TuneService {

    private final TuneRepository tunes;
    private final FixedSetRepository fixedSets;
    private final UsualLengths usualLengths;
    private final PracticeSessionRepository sessions;
    private final UnlistedTuneNames unlisted;
    private final TuneKeys keys;

    TuneService(TuneRepository tunes, FixedSetRepository fixedSets, UsualLengths usualLengths,
            PracticeSessionRepository sessions, UnlistedTuneNames unlisted, TuneKeys keys) {
        this.keys = keys;
        this.tunes = tunes;
        this.fixedSets = fixedSets;
        this.usualLengths = usualLengths;
        this.sessions = sessions;
        this.unlisted = unlisted;
    }

    @Transactional(readOnly = true)
    public List<TuneResponse> list() {
        return tunes.findAllByArchivedFalseOrderById().stream().map(TuneResponse::of).toList();
    }

    @Transactional(readOnly = true)
    public TuneResponse get(long id) {
        return TuneResponse.of(find(id));
    }

    @Transactional
    public TuneResponse add(TuneRequest request) {
        TuneEntity tune = new TuneEntity(request.name().strip(), request.type(),
                request.resolvedLengthSeconds(usualLengths::of, usualLengths::ofSize), request.resolvedParts(),
                request.resolvedNotes(), request.resolvedInRotation());
        tune.setFocus(Boolean.TRUE.equals(request.focus()));
        if (request.key() != null && request.resolvedKey() != null) {
            keys.noteKey(tune.getName(), tune.getType(), request.resolvedKey());
            tune.setKey(request.resolvedKey());
        }
        unlisted.noteAdded(tune.getName(), tune.getType());
        return TuneResponse.of(tunes.save(tune));
    }

    @Transactional
    public TuneResponse change(long id, TuneRequest request) {
        return change(id, request, null);
    }

    /** @param expected the version the change was made from (Versions); null checks nothing */
    @Transactional
    public TuneResponse change(long id, TuneRequest request, Long expected) {
        TuneEntity tune = find(id);
        io.github.connor2110.pipepractice.api.Versions.check(expected, tune.getVersion());
        // A new name or type counts as adding it; a change of length, notes or rotation doesn't.
        boolean renamed = !tune.getName().equals(request.name().strip()) || tune.getType() != request.type();
        if (renamed) {
            unlisted.noteAdded(request.name(), request.type());
        }
        TuneKey keyBefore = tune.getKey();
        String nameBefore = tune.getName();
        TuneType typeBefore = tune.getType();
        tune.update(request.name().strip(), request.type(),
                request.resolvedLengthSeconds(usualLengths::of, usualLengths::ofSize), request.resolvedParts(),
                request.resolvedNotes(), request.resolvedInRotation());
        if (request.focus() != null) {
            tune.setFocus(request.focus());
        }
        // A key given anew (a new key, or the same tune renamed or retyped) is a vote for it.
        // The tune's key after this change: as given, or (left out) the one it had.
        TuneKey key = request.key() == null ? keyBefore : request.resolvedKey();
        if (key != keyBefore || renamed) {
            // Its vote moves with it: the old one goes, and the new one counts, so a correction or
            // a rename leaves one vote, under the name and type the tune has now.
            if (keyBefore != null) {
                keys.takeBack(nameBefore, typeBefore, keyBefore);
            }
            if (key != null) {
                keys.noteKey(request.name(), request.type(), key);
            }
        }
        tune.setKey(key);
        // Saved now, so the answer carries the new version for the app's next change.
        tunes.flush();
        return TuneResponse.of(tune);
    }

    /**
     * A new name or type for a tune (the assistant's tune changes, builder note 32), the rest kept.
     * With a new type, a length that was the old type's usual becomes the new type's usual (as a
     * new tune of that type would start); one the piper set stays. To or from a piobaireachd, its
     * length and parts start afresh, as they're measured differently.
     */
    @Transactional
    public TuneResponse rename(long id, String name, TuneType type) {
        TuneEntity tune = find(id);
        Integer length = tune.getLengthSeconds();
        Integer parts = tune.getParts();
        PiobaireachdLength size = null;
        if (type != tune.getType()) {
            TuneRequest usual = new TuneRequest(tune.getName(), tune.getType(), null,
                    tune.getType() == TuneType.PIOBAIREACHD ? PiobaireachdLength.MEDIUM : null, null, null, null, null, null);
            boolean wasUsual = usual.resolvedLengthSeconds(usualLengths::of, usualLengths::ofSize) == tune.getLengthSeconds();
            if (wasUsual || type == TuneType.PIOBAIREACHD || tune.getType() == TuneType.PIOBAIREACHD) {
                length = null;
                parts = null;
                size = type == TuneType.PIOBAIREACHD ? PiobaireachdLength.MEDIUM : null;
            }
        }
        return change(id, new TuneRequest(name, type, length, size, type == TuneType.PIOBAIREACHD ? null : parts,
                tune.getNotes(), tune.isInRotation(), null, null));
    }

    /** A tune put back as it was (Undo of the assistant's tune changes): its name, type, length and parts. */
    @Transactional
    public TuneResponse restore(TuneResponse before) {
        return change(before.id(), new TuneRequest(before.name(), before.type(), before.lengthSeconds(), null,
                before.type() == TuneType.PIOBAIREACHD ? null : before.parts(), before.notes(), before.inRotation(), null, null));
    }

    /** Pauses (false) or unpauses (true) one tune, changing nothing else about it. */
    @Transactional
    public void setInRotation(long id, boolean inRotation) {
        find(id).setInRotation(inRotation);
    }

    /**
     * Deletes a tune (Connor's decision): it leaves the repertoire and any fixed set it is in, but
     * the log keeps its entries, so the nights it was played on still count towards the streak. A
     * tune the log mentions is marked deleted rather than removed. A set can't be left empty: if
     * the tune is the only one in a set, delete the set first.
     */
    @Transactional
    public void delete(long id) {
        TuneEntity tune = find(id);
        List<FixedSetEntity> sets = fixedSets.containingTune(id);
        List<String> onlyTuneOf = sets.stream()
                .filter(set -> set.getTuneIds().stream().allMatch(tuneId -> tuneId == id))
                .map(FixedSetEntity::getName)
                .toList();
        if (!onlyTuneOf.isEmpty()) {
            throw new ConflictException(tune.getName() + " is the only tune in " + String.join(", ", onlyTuneOf)
                    + ": delete the set first, or pause the tune instead");
        }
        sets.forEach(set -> set.removeTune(id));
        if (tune.getKey() != null) {
            keys.takeBack(tune.getName(), tune.getType(), tune.getKey());
        }
        if (sessions.hasPlayedTune(id)) {
            tune.markDeleted();
        } else {
            tunes.delete(tune);
        }
    }

    private TuneEntity find(long id) {
        return tunes.findOneById(id).orElseThrow(() -> new NotFoundException("tune", id));
    }
}
