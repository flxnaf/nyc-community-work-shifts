# Class Diagram

UMLetino version: [class-diagram.uxf](class-diagram.uxf). Open it at umletino.com with File Import.

![Class diagram](class-diagram.png)

## Explanation

Here, I have included the ProfileService, ShiftService, BookingService, and DemoDataSeeder classes, along with the Resident, Organizer, Shift, ShiftInput, ShiftAvailability, SignUp, RosterEntry, and ResidentShift classes. The three service classes are considered to be control classes since they do all the work like looking up profiles, posting shifts, booking, completing sign-ups, etc. The other classes are entity classes that hold the data, specifically, the Shift class will hold the task, worksite, borough, date, start and end time, capacity, and pay. The boundary classes are the controllers that interact with the user, and they are shown in the sequence diagrams.

The ProfileService finds the residents and organizers for the demo profile picker. The ShiftService posts shifts and lists them for organizers and residents, and the BookingService handles booking, rosters, completion, and the resident's history. Both the ShiftService and BookingService use the same New York clock so that every part of the app agrees on what time it is. Additionally, the DemoDataSeeder adds the demo organizer, residents, and shifts the first time the app starts, which is why it realizes the ApplicationRunner interface. The ShiftRowMapper turns a database row into a Shift, which is why it realizes the RowMapper interface.

For the relationships, an Organizer can post many shifts, which is why there is a 1 to 0..* association between Organizer and Shift. Following this, a Shift can have many sign-ups and a Resident can make many sign-ups, but each SignUp belongs to exactly one shift and one resident. The dashed arrows are dependencies where a service uses a class or returns it, like how the ShiftService uses ShiftInput and returns ShiftAvailability. Furthermore, Borough, SignupStatus, BookingResult, and CompletionResult are enumerations since they only have a fixed set of values, like the five boroughs or BOOKED and COMPLETED.

```mermaid
classDiagram
    direction TB

    class Resident {
        +long id
        +String displayName
    }
    class Organizer {
        +long id
        +String displayName
    }
    class ShiftInput {
        +String task
        +String worksite
        +Borough borough
        +LocalDate shiftDate
        +LocalTime startTime
        +LocalTime endTime
        +int capacity
        +int payCents
    }
    class Shift {
        +long id
        +long organizerId
        +String task
        +String worksite
        +Borough borough
        +LocalDate shiftDate
        +LocalTime startTime
        +LocalTime endTime
        +int capacity
        +int payCents
    }
    class ShiftAvailability {
        +Shift shift
        +int remainingSpots
    }
    class SignUp {
        +long id
        +long shiftId
        +long residentId
        +SignupStatus status
    }
    class RosterEntry {
        +long signupId
        +long residentId
        +String residentName
        +SignupStatus status
    }
    class ResidentShift {
        +long signupId
        +Shift shift
        +SignupStatus status
        +int earnedCents
    }
    class Borough {
        <<enumeration>>
        BRONX
        BROOKLYN
        MANHATTAN
        QUEENS
        STATEN_ISLAND
    }
    class SignupStatus {
        <<enumeration>>
        BOOKED
        COMPLETED
    }
    class BookingResult {
        <<enumeration>>
        BOOKED
        DUPLICATE
        FULL
        SHIFT_UNAVAILABLE
    }
    class CompletionResult {
        <<enumeration>>
        COMPLETED
        ALREADY_COMPLETED
        UNAVAILABLE
    }

    class ProfileService {
        -JdbcTemplate jdbc
        +listResidents() List~Resident~
        +listOrganizers() List~Organizer~
        +findResident(long id) Optional~Resident~
        +findOrganizer(long id) Optional~Organizer~
    }
    class ShiftService {
        -JdbcTemplate jdbc
        -Clock clock
        +createShift(long organizerId, ShiftInput input) Shift
        +listOrganizerShifts(long organizerId) List~ShiftAvailability~
        +listOpenShifts(Borough borough) List~ShiftAvailability~
    }
    class BookingService {
        -JdbcTemplate jdbc
        -Clock clock
        +book(long residentId, long shiftId) BookingResult
        +getRoster(long organizerId, long shiftId) Optional~List~RosterEntry~~
        +complete(long organizerId, long signupId) CompletionResult
        +getResidentShifts(long residentId) List~ResidentShift~
    }
    class ShiftRowMapper {
        +String SHIFT_COLUMNS$
        +mapRow(ResultSet rs, int rownum) Shift
    }
    class DemoDataSeeder {
        +String DEMO_MARKER$
        +run(ApplicationArguments args)
        +seedIfNeeded() boolean
    }
    class RowMapper~T~ {
        <<interface>>
    }
    class ApplicationRunner {
        <<interface>>
    }

    Organizer "1" --> "0..*" Shift : posts
    Shift "1" --> "0..*" SignUp : has
    Resident "1" --> "0..*" SignUp : makes
    Shift --> Borough
    SignUp --> SignupStatus
    ShiftAvailability --> Shift
    ResidentShift --> Shift
    RosterEntry --> SignupStatus

    ShiftService ..> ShiftInput : uses
    ShiftService ..> ShiftAvailability : returns
    ShiftService ..> ShiftRowMapper : uses
    BookingService ..> BookingResult : returns
    BookingService ..> CompletionResult : returns
    BookingService ..> RosterEntry : returns
    BookingService ..> ResidentShift : returns
    ProfileService ..> Resident : returns
    ProfileService ..> Organizer : returns

    ShiftRowMapper ..|> RowMapper
    DemoDataSeeder ..|> ApplicationRunner
```
