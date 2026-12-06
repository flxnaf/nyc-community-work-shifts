# NYC Community Work Shifts

A Java web app for posting and booking short public-service shifts across New York City. The starter serves a Thymeleaf home page. Upcoming milestones add demo profiles, shift browsing and posting, booking, rosters, and completion.

## Run locally

Use JDK 17 or newer. The Maven wrapper downloads Maven and dependencies on its first run.

```sh
./mvnw spring-boot:run
```

On Windows, run `mvnw.cmd spring-boot:run`. Open <http://127.0.0.1:8080/>.

Run the smoke test with `./mvnw test` or `mvnw.cmd test`.

## Implementation reference

Read the [implementation contract](docs/IMPLEMENTATION_CONTRACT.md) for the planned schema, Java interfaces, and rules shared by the UI and services.

See the [unified UML design](docs/uml/NYC_Community_Work_Shifts_Unified_UML.pdf) for the use cases, class diagrams, request sequences, and browser routes.
