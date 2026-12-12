package io.github.connor2110.pipepractice.api.settings;

import io.github.connor2110.pipepractice.api.NotFoundException;
import io.github.connor2110.pipepractice.api.Versions;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The piper's dates to be ready for (builder note 54; DESIGN.md, "Several dates to be ready for"):
 * added, changed and removed one at a time, each saved at once. The nearest still to come is the
 * one in charge; it is also kept in the settings row's old columns (migration V27).
 */
@Service
public class DatesService {

    /** No limit a piper would meet (DESIGN.md): 50 still to come. */
    static final int MAX_DATES = 50;
    /** The name column's size. */
    static final int MAX_NAME_LENGTH = 100;
    /** "Today" for the date in charge, as everywhere else in Birl. */
    static final ZoneId UK = ZoneId.of("Europe/London");

    /**
     * @param id the date's id, in an answer; ignored in a request
     * @param name its name ("Winter competition"), at most 100 characters once stripped
     * @param day the day itself
     * @param version its version (Versions), in an answer; a request's is ignored (the If-Match
     *     header carries the one a change was made from)
     */
    public record DateBody(Long id, String name, LocalDate day, Long version) {
    }

    private final ReadyDateRepository dates;
    private final SettingsRepository settings;
    private final Clock clock;

    @Autowired
    DatesService(ReadyDateRepository dates, SettingsRepository settings) {
        this(dates, settings, Clock.system(UK));
    }

    DatesService(ReadyDateRepository dates, SettingsRepository settings, Clock clock) {
        this.dates = dates;
        this.settings = settings;
        this.clock = clock;
    }

    /** Every date kept, soonest first, past ones too (the app shows only those still to come). */
    @Transactional(readOnly = true)
    public List<DateBody> list() {
        return dates.findAllByOrderByDayAscNameAscIdAsc().stream().map(DatesService::body).toList();
    }

    @Transactional
    public DateBody add(DateBody asked) {
        String name = name(asked.name());
        LocalDate day = day(asked.day());
        List<ReadyDateEntity> kept = dates.findAllByOrderByDayAscNameAscIdAsc();
        refuseTheSame(kept, null, name, day);
        refuseMoreThanTheMost(kept, null, day);
        ReadyDateEntity date = dates.saveAndFlush(new ReadyDateEntity(name, day));
        fillOldColumns();
        return body(date);
    }

    /** @param expected the version the change was made from (Versions); null checks nothing */
    @Transactional
    public DateBody change(long id, DateBody asked, Long expected) {
        ReadyDateEntity date = find(id);
        Versions.check(expected, date.getVersion());
        String name = name(asked.name());
        LocalDate day = day(asked.day());
        List<ReadyDateEntity> kept = dates.findAllByOrderByDayAscNameAscIdAsc();
        refuseTheSame(kept, date.getId(), name, day);
        refuseMoreThanTheMost(kept, date.getId(), day);
        date.change(name, day);
        dates.saveAndFlush(date);
        fillOldColumns();
        return body(date);
    }

    /** @param expected the version the removal was asked from (Versions); null checks nothing */
    @Transactional
    public void remove(long id, Long expected) {
        ReadyDateEntity date = find(id);
        Versions.check(expected, date.getVersion());
        dates.delete(date);
        dates.flush();
        fillOldColumns();
    }

    /** The date in charge on this night: the nearest on or after it, if there's one. */
    @Transactional(readOnly = true)
    public Optional<ReadyDateEntity> inCharge(LocalDate night) {
        return dates.findAllByOrderByDayAscNameAscIdAsc().stream().filter(date -> !date.getDay().isBefore(night))
                .findFirst();
    }

    /** The date in charge today, as Settings shows it to an app from before several dates. */
    @Transactional(readOnly = true)
    public Optional<ReadyDateEntity> inChargeToday() {
        return inCharge(today());
    }

    /**
     * The one-date change made with the settings: by an app from before several dates, and by the
     * assistant until it has date tools of its own. Nothing, if it's the date in charge already or
     * one the piper has; with none in charge, the date is added.
     *
     * @param mayMove whether it may change or remove the date in charge. The assistant may: its card
     *     showed the piper the date before and after, and they confirmed it. An app from before
     *     several dates may not: its date may be one changed or removed on another device since it
     *     loaded, and the settings' version no longer moves with the dates, so it's refused as
     *     "changed on another device" (a 409) and the piper reloads into this release (drone's
     *     review of #171).
     */
    @Transactional
    public void setInCharge(LocalDate day, String name, boolean mayMove) {
        Optional<ReadyDateEntity> current = inChargeToday();
        if (day == null) {
            if (name != null && !name.isBlank()) {
                throw new IllegalArgumentException("A date to be ready for needs a name, and a name needs a date");
            }
            if (current.isPresent() && !mayMove) {
                throw new io.github.connor2110.pipepractice.api.ConflictException(Versions.CHANGED);
            }
            current.ifPresent(date -> remove(date.getId(), null));
            return;
        }
        String stripped = name(name);
        if (current.isPresent() && current.get().getDay().equals(day) && current.get().getName().equals(stripped)) {
            return;
        }
        // A date the piper already has, in charge or not: a page loaded before several dates sends
        // back its one date, now past or no longer the nearest. That's no change, not a second copy
        // refused, nor the date in charge moved onto it (drone's review of #171).
        String key = sameNameKey(stripped);
        if (dates.findAllByOrderByDayAscNameAscIdAsc().stream()
                .anyMatch(date -> date.getDay().equals(day) && sameNameKey(date.getName()).equals(key))) {
            return;
        }
        DateBody asked = new DateBody(null, stripped, day, null);
        if (current.isPresent() && !mayMove) {
            throw new io.github.connor2110.pipepractice.api.ConflictException(Versions.CHANGED);
        }
        if (current.isPresent()) {
            change(current.get().getId(), asked, null);
        } else {
            add(asked);
        }
    }

    private ReadyDateEntity find(long id) {
        return dates.findOneById(id).orElseThrow(() -> new NotFoundException("date", id));
    }

    /** The date in charge today into the settings row's old columns, or none. */
    private void fillOldColumns() {
        Optional<ReadyDateEntity> current = inChargeToday();
        dates.fillOldColumns(settings.current().getId(), current.map(ReadyDateEntity::getDay).orElse(null),
                current.map(ReadyDateEntity::getName).orElse(null));
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private static String name(String asked) {
        String name = asked == null ? "" : asked.strip();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Give the date a name");
        }
        // Checked once stripped, so spaces round a name that fits don't count against it.
        if (name.length() > MAX_NAME_LENGTH) {
            throw new IllegalArgumentException("A date's name can be at most " + MAX_NAME_LENGTH + " characters");
        }
        return name;
    }

    private static LocalDate day(LocalDate asked) {
        if (asked == null) {
            throw new IllegalArgumentException("Choose the date as well");
        }
        return asked;
    }

    /**
     * At most MAX_DATES still to come, counting this one at its new day (a past date moved to come
     * counts too: drone's review of #171). Past ones don't count.
     */
    private void refuseMoreThanTheMost(List<ReadyDateEntity> kept, Long except, LocalDate day) {
        LocalDate today = today();
        if (day.isBefore(today)) {
            return;
        }
        long others = kept.stream().filter(date -> !date.getId().equals(except) && !date.getDay().isBefore(today)).count();
        if (others >= MAX_DATES) {
            throw new IllegalArgumentException("That's " + MAX_DATES + " dates to come already: remove one first");
        }
    }

    /** The same date twice: the same day, and the same name bar case and spaces (builder note 54). */
    private static void refuseTheSame(List<ReadyDateEntity> kept, Long except, String name, LocalDate day) {
        String key = sameNameKey(name);
        for (ReadyDateEntity date : kept) {
            if (!date.getId().equals(except) && date.getDay().equals(day) && sameNameKey(date.getName()).equals(key)) {
                throw new IllegalArgumentException("You already have " + date.getName() + " on that day");
            }
        }
    }

    /** A name in lower case with its spaces evened out, for "the same name", as tune names are (Proposals). */
    static String sameNameKey(String name) {
        return name.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static DateBody body(ReadyDateEntity date) {
        return new DateBody(date.getId(), date.getName(), date.getDay(), date.getVersion());
    }
}
