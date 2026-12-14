# Sequence diagrams: Complete a shift

**Use case:** Confirm a resident's completed work
**Primary actor:** Organizer (the resident sees the result in Part 2)
**Service operations:**
- `BookingService.getRoster(long organizerId, long shiftId) → Optional<List<RosterEntry>>`
- `BookingService.complete(long organizerId, long signupId) → CompletionResult`
- `BookingService.getResidentShifts(long residentId) → List<ResidentShift>`

**UMLetino version:** [sequence-completion.uxf](sequence-completion.uxf), with both parts on one canvas. Open it at umletino.com with File Import, or in the UMLet desktop app.

The organizer opens the roster for a shift they posted and marks one resident's sign-up complete. The resident then sees that shift as completed, with its fixed pay shown as simulated earnings. Only the organizer who posted the shift can see its roster or complete its sign-ups.

## Part 1: Organizer opens the roster and marks a sign-up complete

```mermaid
sequenceDiagram
    autonumber
    actor O as Organizer
    participant UI as Browser
    participant OC as :OrganizerController
    participant S as :HttpSession
    participant BS as :BookingService
    participant DB as H2 database

    O->>UI: Open the roster for one of my shifts
    UI->>OC: GET /organizer/shifts/{shiftId}/roster
    activate OC
    OC->>S: get acting profile
    S-->>OC: ORGANIZER, organizerId
    OC->>BS: getRoster(organizerId, shiftId)
    activate BS
    BS->>DB: SELECT organizer_id FROM shifts WHERE id = shiftId
    DB-->>BS: owner id (or no row)
    opt shift exists and owner id = organizerId
        BS->>DB: SELECT signups JOIN residents WHERE shift_id = shiftId
        DB-->>BS: signup rows with resident names
    end
    BS-->>OC: Optional of List of RosterEntry
    deactivate BS
    alt Optional is empty (no such shift, or another organizer's shift)
        OC-->>UI: Redirect to posted shifts with "This shift roster is unavailable."
    else roster is present (the list may be empty)
        OC-->>UI: Roster page with "Mark complete" on each BOOKED row
    end
    deactivate OC

    O->>UI: Click "Mark complete" for a resident
    UI->>OC: POST /organizer/signups/{signupId}/complete
    activate OC
    OC->>S: get acting profile
    S-->>OC: ORGANIZER, organizerId
    OC->>BS: complete(organizerId, signupId)
    activate BS
    critical One database transaction
        BS->>DB: SELECT id, shift_id, resident_id, status FROM signups WHERE id = signupId FOR UPDATE
        DB-->>BS: sign-up row, now locked (or no row)
        opt sign-up exists
            BS->>DB: SELECT organizer_id FROM shifts WHERE id = shiftId
            DB-->>BS: owner id
        end
        alt no such sign-up, or its shift belongs to another organizer
            Note right of BS: result = UNAVAILABLE
        else status is already COMPLETED
            Note right of BS: result = ALREADY_COMPLETED
        else status is BOOKED
            BS->>DB: UPDATE signups SET status = COMPLETED WHERE id = signupId AND status = BOOKED
            DB-->>BS: 1 row updated
            Note right of BS: result = COMPLETED
        end
    end
    BS-->>OC: CompletionResult
    deactivate BS
    alt COMPLETED or ALREADY_COMPLETED
        OC-->>UI: Redirect to the roster with a message for the result
    else UNAVAILABLE
        OC-->>UI: Redirect to posted shifts with "This sign-up is unavailable."
    end
    deactivate OC
    UI-->>O: Page shows the result message
```

## Part 2: Resident sees the completed shift and earnings

```mermaid
sequenceDiagram
    autonumber
    actor R as Resident
    participant UI as Browser
    participant RC as :ResidentController
    participant S as :HttpSession
    participant BS as :BookingService
    participant DB as H2 database

    R->>UI: Open "My Shifts"
    UI->>RC: GET /my-shifts
    activate RC
    RC->>S: get acting profile
    S-->>RC: RESIDENT, residentId
    RC->>BS: getResidentShifts(residentId)
    activate BS
    BS->>DB: SELECT signups JOIN shifts WHERE resident_id = residentId
    DB-->>BS: one row per sign-up, with its shift
    loop each row
        Note right of BS: earnedCents = shift payCents if COMPLETED, otherwise 0<br/>add ResidentShift(signupId, shift, status, earnedCents)
    end
    BS-->>RC: List of ResidentShift
    deactivate BS
    RC-->>UI: My Shifts page with booked and completed shifts
    deactivate RC
    UI-->>R: Completed shift shows its pay as simulated earnings
```

## Notes

- **Ownership is checked inside the service, not just hidden in the UI.**
  - `getRoster` returns an empty `Optional` for a missing shift and for another organizer's shift alike, so an organizer can't tell whether someone else's shift exists.
  - `complete` returns `UNAVAILABLE` in both cases for the same reason.
- **Completion is idempotent.** Clicking "Mark complete" twice returns `ALREADY_COMPLETED` and changes nothing. The `AND status = BOOKED` condition on the update makes the same guarantee at the database level.
- **Earnings are derived, not stored.** `earnedCents` is the shift's fixed `pay_cents` for a `COMPLETED` sign-up and `0` for a `BOOKED` one. Shift pay can't be edited after posting, so a resident's earnings for a shift never change once it's completed.
- **No time check on completion.** The contract treats the organizer's confirmation as attestation that the work is done, so the demo can complete a shift right after booking it.
- **Persistence:** both the status change and the earnings it implies come from the H2 file database, so they survive an app restart. This is the last step of the proposal's demo.
- **Demo mapping:**
  - The organizer completes A's sign-up: `COMPLETED`.
  - A's My Shifts page shows the shift's pay as simulated earnings.
  - B's sign-up stays `BOOKED` with `0` earned.
