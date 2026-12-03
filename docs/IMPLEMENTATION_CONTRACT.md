# Implementation contract

The browser views and Java services share the data types and behavior below. This document specifies the interface for the planned app. In the current scaffold, the data models and services are implementation targets.

Use the existing Spring Boot application and Java 17 baseline. Place shared domain types under `dev.flxnaf.communityshifts.domain` and service APIs under `dev.flxnaf.communityshifts.service`. The foundation includes the shared domain types, database schema, seed data, and profile lookup. The shift and booking services depend on that foundation. Booking tests can use a shift fixture inserted directly into the shared schema.

## Shared database

Use generated BIGINT IDs. Store the file-backed database under the Git-ignored local data directory. Use these names in the schema and query code.

| Table | Columns and constraints |
|---|---|
| residents | id primary key, display_name required |
| organizers | id primary key, display_name required |
| shifts | id primary key, organizer_id required foreign key to organizers, task required, worksite required, borough required, shift_date DATE required, start_time TIME required, end_time TIME required, capacity INTEGER > 0, pay_cents INTEGER > 0 |
| signups | id primary key, shift_id required foreign key to shifts, resident_id required foreign key to residents, status required with values BOOKED or COMPLETED, unique (shift_id, resident_id) |

Persist Borough values as BRONX, BROOKLYN, MANHATTAN, QUEENS, and STATEN_ISLAND. Store date and clock time as New York local values. Use a single time convention for create, browse, and signup. Both signup statuses count toward used capacity. Initialize one organizer, three residents, and upcoming sample shifts in at least two boroughs on first launch. Use stable seed markers so restart preserves existing shifts and signups and adds no duplicate seeds.

## Java interfaces

Parameters named id, organizerId, residentId, shiftId, and signupId use long. Use these names and shapes for shared boundary types.

| Type | Fields |
|---|---|
| Resident, Organizer | long id, String displayName |
| ShiftInput | String task, String worksite, Borough borough, LocalDate shiftDate, LocalTime startTime, LocalTime endTime, int capacity, int payCents |
| Shift | long id, long organizerId, and the eight ShiftInput fields |
| ShiftAvailability | Shift shift, int remainingSpots |
| SignUp | long id, long shiftId, long residentId, SignupStatus status |
| RosterEntry | long signupId, long residentId, String residentName, SignupStatus status |
| ResidentShift | long signupId, Shift shift, SignupStatus status, int earnedCents |

ProfileService provides `List<Resident> listResidents()`, `List<Organizer> listOrganizers()`, `Optional<Resident> findResident(long id)`, and `Optional<Organizer> findOrganizer(long id)`. The web controller validates the demo identity against these methods and stores the selected role and ID in the server session. Controllers pass the session identity to services as the acting user.

| Operation | Signature | Result |
|---|---|---|
| Post | ShiftService.createShift(long organizerId, ShiftInput input) → Shift | Store the shift for that organizer. Reject bad input with IllegalArgumentException. |
| Organizer shifts | ShiftService.listOrganizerShifts(long organizerId) → List of ShiftAvailability | Return only that organizer’s shifts, with remaining spots. |
| Resident browse | ShiftService.listOpenShifts(Borough borough) → List of ShiftAvailability | Include only upcoming shifts with spots left. A null borough includes all boroughs. |
| Book | BookingService.book(long residentId, long shiftId) → BookingResult | Use BOOKED, DUPLICATE, FULL, or SHIFT_UNAVAILABLE. |
| Roster | BookingService.getRoster(long organizerId, long shiftId) → Optional containing List of RosterEntry | Present with an empty list for an authorized shift with zero signups. Empty Optional for a missing shift or one that belongs to another organizer. |
| Complete | BookingService.complete(long organizerId, long signupId) → CompletionResult | Use COMPLETED, ALREADY_COMPLETED, or UNAVAILABLE. Only the organizer who posted the shift may complete its signup. |
| My shifts | BookingService.getResidentShifts(long residentId) → List of ResidentShift | Return only that resident’s bookings. earnedCents is zero for BOOKED and the shift’s fixed pay for COMPLETED. |

## Business rules

- A shift is upcoming when its start timestamp is later than the current New York time. End time must follow start time on the same date. Posting validates required fields, borough, future start, positive capacity, and positive fixed pay.
- Booking runs in one transaction. Lock the shift row, check that it is upcoming, check for a duplicate resident, count existing signups, and insert if space remains. The unique pair is the database backstop. A full or duplicate result must leave counts unchanged.
- Confirm completion for one signup. Treat the organizer’s confirmation as attestation that the work is done. Repeated completion keeps the same saved earnings. Pay is simulated data displayed in the resident’s history.
