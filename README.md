# College Lost and Found Management System Using Java

Campus Return is a Java Swing application for a college lost-and-found desk. Students report and search for items. An administrator verifies reports, reviews ownership evidence, and records returns. JDBC stores the records in a local H2 database.

## Run the application

Use Java 17 or later. On Windows, double-click **Run.cmd**. On any supported desktop with Java installed, open a terminal in the project folder and run:

```sh
java -jar CampusReturn.jar
```

Keep the `lib` folder beside the application JAR. The H2 driver is included, so the application works offline.

The first launch asks you to create the administrator account. To create a student account, sign out, choose **Register as a student**, and enter a name, email address, and password. The same sign-in form opens the appropriate workspace for each role.

## Try the complete workflow

1. Register a student and select **Report an item**. Choose **Found**, describe the item, and submit it. **My reports** shows it as **Pending**.
2. Sign in as the administrator. Under **Item reports**, select the item, choose **View report**, and approve it. It becomes **Available** in the searchable student directory. The same review process applies to lost reports.
3. Register a second student. In **Browse items**, search by name or location, select the found item, and choose **Claim this item**. Enter a detail that identifies its owner. The claim appears under **My claims**.
4. As the administrator, open **Claims** and choose **View claim**. Review the evidence and record the decision. Approval marks the item **Returned** and rejects any competing pending claims in the same database transaction. Rejecting an individual claim keeps the item available.
5. Sign back in as the claimant to see the decision. The reporting student can also see the item's final status under **My reports**.

Administrators can close an available report, including a lost report after the owner recovers the item. Closing the report removes it from the directory and rejects its pending claims. The **Students** register lets the administrator deactivate or reactivate accounts while keeping the students' records.

## Data and design

- The default database is `%USERPROFILE%\.campus-return\records.mv.db` on Windows or `~/.campus-return/records.mv.db` on macOS and Linux. All application accounts using this database share its records. Each computer and operating-system profile uses its own database by default.
- To choose a separate data directory, run `java "-Dcampusreturn.dataDir=PATH_TO_FOLDER" -jar CampusReturn.jar`. Close the application before copying the database for a backup.
- The abstract `User` class encapsulates account fields. `Student` and `Administrator` inherit from it and override `isAdmin()`. The application uses this polymorphic behavior to choose the workspace. Immutable `Item` and `Claim` records carry report data and decisions.
- `LostFoundService` owns the JDBC schema and operations for `accounts`, `item_reports`, and `item_claims`. It validates inputs, checks current account permissions, uses prepared statements, and rolls back incomplete operations. Passwords are salted and hashed using PBKDF2-HMAC-SHA-256.

## Rebuild and test

On Windows, use a JDK version 17 or later. In the project folder, run:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\build.ps1 -Test
```

The script compiles the source in `src/main/java`, includes the resources from `src/main/resources`, runs the regression tests against an in-memory database, and produces `CampusReturn.jar`. Omit `-Test` to build only.

The regression test covers simultaneous approvals, account deactivation and reactivation, and pending claims on a closed report.

The bundled [H2 database driver](https://h2database.com/html/download.html) is version 2.5.252. Its license is in `lib/H2-LICENSE.txt`. The sign-in photograph in `src/main/resources/campus/lostfound/campus.jpg` was generated with OpenAI ImageGen.
