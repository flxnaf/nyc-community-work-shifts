# Sequence Diagrams: Post a Shift

**Use case:** Post a Shift
**Primary actor:** Organizer (the resident sees the result in Part 2)
**Service operations:**

* `ShiftService.createShift(long organizerId, ShiftInput input) → Shift`
* `ShiftService.listOrganizerShifts(long organizerId) → List<ShiftAvailability>`
* `ShiftService.listOpenShifts(Borough borough) → List<ShiftAvailability>`

UMLetino version: [sequence-posting.uxf](sequence-posting.uxf), with both parts on one canvas. Open it at umletino.com with File Import.

## Part 1: Organizer posts a shift

![Part 1](sequence-posting-part1.png)

Here, the organizer fills in the post form and clicks submit, which sends a POST request to the OrganizerController. The controller first gets the acting profile from the HttpSession to find out which organizer is posting. Following this, the controller does a self check on the form to make sure every field is filled in, the borough is real, the end time is after the start time, and the pay has at most two decimal places. If the form is incomplete or invalid, the organizer is sent back to the posted shifts page with an error message.

If the form is okay, the controller calls createShift(organizerId, ShiftInput) on the ShiftService. The ShiftService then validates the input again, checking that the start time is later than the current New York time and that the capacity and pay are above 0. It also queries the database to make sure the organizer actually exists. If any of these checks fail, the ShiftService throws an IllegalArgumentException, and the organizer sees the page again with the message to make sure the shift starts in the future. If all the checks pass, the ShiftService inserts the shift into the database, gets back the generated id, and returns the new Shift to the controller. Once this is done, the controller redirects the organizer to their posted shifts page with the message "Shift posted."

```mermaid
sequenceDiagram
    autonumber
    actor O as Organizer
    participant B as Browser
    participant C as :OrganizerController
    participant S as :HttpSession
    participant SS as :ShiftService
    participant DB as :Database
    O->>B: Fill in the post form and submit
    B->>+C: POST /organizer/shifts (ShiftForm)
    C->>S: get acting profile
    S-->>C: ORGANIZER, organizerId
    C->>C: check form: fields filled, borough, end after start, pay format
    alt form incomplete or invalid
        C-->>B: Posted shifts page with form error
    else form ok
        C->>+SS: createShift(organizerId, ShiftInput)
        Note over SS: validate: required fields, borough, start after New York now, capacity > 0, pay > 0
        SS->>DB: SELECT COUNT(*) FROM organizers WHERE id = organizerId
        DB-->>SS: count (0 = unknown organizer)
        alt any check fails
            SS-->>C: throw IllegalArgumentException
            C-->>B: Posted shifts page with "make sure it starts in the future"
        else all checks pass
            SS->>DB: INSERT INTO shifts (organizer_id, task, worksite, borough, shift_date, start_time, end_time, capacity, pay_cents)
            DB-->>SS: generated id
            SS-->>-C: Shift
            C-->>B: Redirect to /organizer/shifts with "Shift posted."
        end
    end
    deactivate C
    B-->>O: Page shows the result
```

## Part 2: Organizer and resident see the new shift

![Part 2](sequence-posting-part2.png)

Here, the organizer opens their posted shifts page, which sends a GET request to the OrganizerController. The controller gets the acting profile from the HttpSession and calls listOrganizerShifts(organizerId) on the ShiftService. The ShiftService then reads this organizer's shifts from the database along with how many sign-ups each shift has, and works out the remaining spots for each one. The remaining spots are the capacity minus both the BOOKED and COMPLETED sign-ups. The list of ShiftAvailability is returned, and the organizer sees the new shift with 2 spots left.

Following this, a resident opens Browse and picks Queens, which sends a GET request to the ResidentController. The controller gets the resident's profile from the HttpSession and calls listOpenShifts(QUEENS) on the ShiftService. The ShiftService reads all the upcoming shifts in Queens from the database, and then goes through each row and only keeps the shifts that still have a spot left. Once this is done, the list is returned and the resident sees the new shift with its pay and the spots left.

```mermaid
sequenceDiagram
    autonumber
    actor O as Organizer
    actor R as Resident
    participant B as Browser
    participant OC as :OrganizerController
    participant RC as :ResidentController
    participant S as :HttpSession
    participant SS as :ShiftService
    participant DB as :Database
    O->>B: Open my posted shifts
    B->>+OC: GET /organizer/shifts
    OC->>S: get acting profile
    S-->>OC: ORGANIZER, organizerId
    OC->>+SS: listOrganizerShifts(organizerId)
    SS->>DB: SELECT shifts with signup count WHERE organizer_id = organizerId
    DB-->>SS: this organizer's shifts only
    Note over SS: remainingSpots = capacity - (BOOKED + COMPLETED signups)
    SS-->>-OC: List of ShiftAvailability
    OC-->>-B: Posted shifts page with spots left
    B-->>O: New shift shows 2 spots left
    R->>B: Open Browse and pick Queens
    B->>+RC: GET /shifts?borough=QUEENS
    RC->>S: get acting profile
    S-->>RC: RESIDENT, residentId
    RC->>+SS: listOpenShifts(QUEENS)
    SS->>DB: SELECT shifts with signup count WHERE start is after New York now AND borough = QUEENS
    DB-->>SS: upcoming Queens shifts
    loop each row
        Note over SS: keep only if remainingSpots > 0
    end
    SS-->>-RC: List of ShiftAvailability
    RC-->>-B: Shifts page filtered to Queens
    B-->>R: New shift shows its pay and spots left
```

## Notes

The shift is checked in three places. The controller checks the form first so the organizer gets quick feedback, the ShiftService checks everything again since it cannot trust whoever calls it, and the database checks the values one last time with its own rules. Because every check happens before the insert, a shift that fails is never saved.

Additionally, the organizer's id always comes from the session and never from the form, which means an organizer cannot post a shift under someone else's name. The pay is typed in dollars but saved in cents, so $20.50 becomes 2050. Furthermore, after a successful post the page redirects instead of reloading, so refreshing the page does not post the same shift twice.

That being said, the organizer's own list still shows past and full shifts so they can open those rosters, while residents only see shifts that are upcoming and still have room. The controllers actually reach the ShiftService through the BrowserServices adapter, but like the booking and completion diagrams, the adapter is left out to keep the diagrams readable.

For the demo, the organizer posts a two-spot park cleanup in Queens for a future date at $20.50. It shows up in the organizer's posted shifts with 2 spots left and under the residents' Queens filter. If the same shift is posted with yesterday's date, the organizer sees the message to make sure it starts in the future, and nothing is saved.
