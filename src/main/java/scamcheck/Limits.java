package scamcheck;

import java.time.Clock;
import java.time.LocalDate;

/** Counts what costs money, and says no after the daily limit. */
class Limits {

    private final Clock clock;
    private final int callsADay;
    private final int familyContactsADay;
    private LocalDate day;
    private int calls;
    private int familyContacts;

    Limits(Clock clock, int callsADay, int familyContactsADay) {
        this.clock = clock;
        this.callsADay = callsADay;
        this.familyContactsADay = familyContactsADay;
    }

    synchronized boolean takeCall() {
        startNewDay();
        return calls < callsADay && ++calls > 0;
    }

    synchronized boolean takeFamilyContact() {
        startNewDay();
        return familyContacts < familyContactsADay && ++familyContacts > 0;
    }

    synchronized boolean familyContactsLeft() {
        startNewDay();
        return familyContacts < familyContactsADay;
    }

    private void startNewDay() {
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(day)) {
            day = today;
            calls = 0;
            familyContacts = 0;
        }
    }
}
