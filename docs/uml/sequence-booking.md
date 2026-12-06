# Sequence diagram: Book a shift

**Use case:** Reserve a spot on a shift
**Primary actor:** Resident
**Service operation:** `BookingService.book(long residentId, long shiftId) → BookingResult`
**UMLetino version:** [sequence-booking.uxf](sequence-booking.uxf). Open it at umletino.com with File Import, or in the UMLet desktop app.

A resident picks an upcoming shift from the browse page and asks to reserve a spot. The booking service locks the shift's row, then runs three checks in order: is the shift still upcoming, has this resident already signed up, and is a spot left? It inserts a `BOOKED` sign-up only when all three pass. Every outcome is one of the four `BookingResult` values in the implementation contract.

```mermaid
sequenceDiagram
    autonumber
    actor R as Resident
    participant UI as Browser
    participant RC as :ResidentController
    participant S as :HttpSession
    participant BS as :BookingService
    participant DB as H2 database

    R->>UI: Click "Reserve" on an open shift
    UI->>RC: POST /shifts/{shiftId}/book
    activate RC
    RC->>S: get acting profile
    S-->>RC: RESIDENT, residentId
    RC->>BS: book(residentId, shiftId)
    activate BS
    critical One database transaction
        BS->>DB: SELECT shift WHERE id = shiftId FOR UPDATE
        DB-->>BS: shift row, now locked (or no row)
        alt no such shift, or it starts at or before now (New York time)
            Note right of BS: result = SHIFT_UNAVAILABLE
        else shift is upcoming
            BS->>DB: SELECT COUNT(*) FROM signups WHERE shift_id AND resident_id match
            DB-->>BS: existing
            alt existing > 0
                Note right of BS: result = DUPLICATE
            else resident has no sign-up for this shift
                BS->>DB: SELECT COUNT(*) FROM signups WHERE shift_id matches
                DB-->>BS: usedSpots (BOOKED + COMPLETED)
                alt usedSpots >= capacity
                    Note right of BS: result = FULL
                else a spot is left
                    BS->>DB: INSERT INTO signups (shift_id, resident_id, status = BOOKED)
                    DB-->>BS: new signup id
                    Note right of BS: result = BOOKED
                end
            end
        end
    end
    Note over BS,DB: Commit releases the row lock. DUPLICATE, FULL and<br/>SHIFT_UNAVAILABLE write nothing, so spot counts stay unchanged.
    BS-->>RC: BookingResult
    deactivate BS
    RC-->>UI: Redirect to the browse page with a message for the result
    deactivate RC
    UI-->>R: "Booked", "Already booked", "Shift is full" or "Shift no longer available"
```

## Notes

- **The resident's ID comes from the server session (steps 3–4), never from the submitted form.** One resident can't book on behalf of another by editing the request.
- **The row lock (step 6) makes the three checks and the insert one atomic step.** Two residents booking the last spot at the same moment are handled one after the other, so the second one gets `FULL`. The `unique (shift_id, resident_id)` constraint is a second line of defense against duplicates: if it ever fires, the service reports `DUPLICATE`.
- **Both statuses use up a spot (step 11).** A `COMPLETED` sign-up still occupies its place on the shift.
- **Demo mapping:**
  - Resident A books: `BOOKED`.
  - A tries again while one spot remains: `DUPLICATE`.
  - B takes the last spot: `BOOKED`.
  - Resident C submits a form that was opened before the shift filled: `FULL`.
