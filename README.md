# NYC Community Work Shifts

[Try the live demo on Vercel](https://nyc-community-work-shifts-demo.vercel.app/)

A Java web app where city organizers post short, paid public-service shifts and residents in any of New York City's five boroughs book them. Organizers open the roster for each shift they posted and confirm completed work. Residents see their booked and completed shifts, with the fixed pay of completed shifts shown as simulated earnings.

The app uses Spring Boot, Thymeleaf pages and an H2 database stored in a local file.

## Requirements

You need JDK 17 or newer. Check with `java -version`. The Maven wrapper downloads Maven and the project's dependencies on its first run, so nothing else needs installing.

## Run the app

From the project folder:

```sh
./mvnw spring-boot:run
```

On Windows PowerShell, run `.\mvnw.cmd spring-boot:run`.

When the log shows `Started CommunityShiftsApplication`, open <http://127.0.0.1:8080/>. Press Ctrl+C in the terminal to stop the app.

If the wrapper says `JAVA_HOME` is not set or points to an older Java, set `JAVA_HOME` to a JDK 17 or newer installation and run the command again.

## Demo accounts

The app has no passwords. On the home page, choose **Choose a demo profile**, then press **Continue** next to an account. The app remembers the account for that browser session. Use **Switch profile** in the header to change it.

| Role | Account | In the demo below |
|---|---|---|
| Resident | Avery Chen | Resident A |
| Resident | Bea Rivera | Resident B |
| Resident | Cam Patel | Resident C |
| City organizer | Harbor District Volunteer Desk | Organizer |

On first launch the app also adds upcoming sample shifts in more than one borough.

## Where the data lives

The app keeps its H2 database in the `data/` folder of the project, which Git ignores. Shifts, sign-ups and completions stay there when you stop and restart the app. Restarting doesn't add the demo accounts or sample shifts a second time.

To start over with a fresh database, stop the app, delete the `data/` folder and run the app again.

## Demo: a two-spot litter cleanup

This demo follows one shift from posting through completion. It shows a repeat booking rejected while a spot remains, a new booking rejected once the shift is full, and earnings that survive a restart.

Start with a fresh database. You need two browser sessions, because each one acts as one account at a time. Use a normal window and a private (incognito) window of the same browser.

1. **Post the shift.** In the normal window, continue as **Harbor District Volunteer Desk**. Under **Post a shift**, enter:
   - Task: `Litter cleanup`
   - Worksite: `Union Square Park`
   - Borough: Manhattan
   - Date: any future date
   - Start time `10:00 AM`, end time `1:00 PM`
   - Capacity `2`, pay per worker `45.00`

   Press **Post shift**. The shift appears under **My posted shifts** with 2 open.
2. **Find it as a resident.** Choose **Switch profile** and continue as **Avery Chen** (A). Filter **Open shifts** by Manhattan. Check the worksite, the time, the $45.00 pay and "2 spots left".
3. **Open resident C's form before the shift fills.** In the private window, continue as **Cam Patel** (C) and filter by Manhattan. Leave this page open with the litter cleanup's **Reserve** button showing. Don't press it yet.
4. **Book A.** In the normal window, as A, press **Reserve**. You see "Shift booked. You can find it in My shifts." The shift now has 1 spot left.
5. **Retry A.** Press **Reserve** on the same shift again. You see "You already booked this shift." The shift still has 1 spot left.
6. **Book B.** Switch to **Bea Rivera** (B) and reserve the shift. You see the same booking message as in step 4. The shift is now full, so it no longer appears under **Open shifts**.
7. **Submit C's form.** In the private window, press **Reserve** on the page you left open. You see "This shift is full." C's **My shifts** page stays empty.
8. **Complete A's sign-up.** In the normal window, switch to **Harbor District Volunteer Desk** and press **View roster** on the litter cleanup. Press **Mark complete** next to Avery Chen. You see "Sign-up marked complete." Avery now shows Completed and Work confirmed. Bea still shows Booked.
9. **Check earnings.** Switch to **Avery Chen** and open **My shifts**. The litter cleanup shows Completed with $45.00 simulated earnings. As **Bea Rivera**, it shows Booked with $0.00.
10. **Restart.** Stop the app with Ctrl+C and start it again with the same command. Browser sessions don't survive a restart, so choose a profile again. Avery Chen's **My shifts** still shows Completed and $45.00. The organizer's roster still shows Avery as Completed and Bea as Booked. The profile page lists the same four accounts.

## Run the tests

```sh
./mvnw test
```

On Windows PowerShell, run `.\mvnw.cmd test`. GitHub Actions runs the same tests on every pull request and on every push to `main`.

## Design documents

- The [implementation contract](docs/IMPLEMENTATION_CONTRACT.md) gives the database schema, the Java interfaces and the business rules shared by the pages and services.
- The [editable UML sources and images](docs/uml) contain the class diagram and the posting, booking, and completion sequences.
- The [unified UML design](docs/uml/NYC_Community_Work_Shifts_Unified_UML.pdf) has the use cases with their descriptions, the class diagram, the sequence diagrams and the browser routes.
