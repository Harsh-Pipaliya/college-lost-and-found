package campus.lostfound;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Run the workflow regression checks with a disposable in-memory database. */
public final class WorkflowTest {
    public static void main(String[] args) throws Exception {
        LostFoundService service = new LostFoundService("jdbc:h2:mem:workflow;DB_CLOSE_DELAY=-1");
        char[] password = "Campus test password".toCharArray();
        User admin = service.createAdministrator("Office", "office@example.edu", password);
        User finder = service.register("Finder", "finder@example.edu", password);
        User first = service.register("First student", "first@example.edu", password);
        User second = service.register("Second student", "second@example.edu", password);

        long item = publishFoundItem(service, admin, finder, "Calculator");
        service.claim(first, item, "My initials are on the back.");
        service.claim(second, item, "I can identify the serial number.");
        long firstClaim = service.claims(first).get(0).id();
        long secondClaim = service.claims(second).get(0).id();

        expectDenied(() -> service.reviewClaim(first, secondClaim, true));
        service.setStudentActive(admin, first.id(), false);
        expectDenied(() -> service.login(first.email(), password));
        expectDenied(() -> service.items(first));
        expectDenied(() -> service.reviewClaim(admin, firstClaim, true));
        check(service.claims(admin).stream().allMatch(c -> c.status() == ClaimStatus.PENDING),
                "Disabling an account or denying a review must preserve its pending claims.");
        check(service.items(admin).get(0).status() == ItemStatus.AVAILABLE,
                "A failed approval must keep the item available.");
        service.setStudentActive(admin, first.id(), true);
        check(service.claims(first).size() == 1, "Reactivation must restore account access.");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch start = new CountDownLatch(1);
            Future<Boolean> a = pool.submit(approveAtStart(service, admin, firstClaim, start));
            Future<Boolean> b = pool.submit(approveAtStart(service, admin, secondClaim, start));
            start.countDown();
            boolean firstApproved = a.get(15, TimeUnit.SECONDS);
            boolean secondApproved = b.get(15, TimeUnit.SECONDS);
            check(firstApproved != secondApproved, "Exactly one simultaneous approval must succeed.");
        } finally {
            pool.shutdownNow();
        }
        List<Claim> claims = service.claims(admin);
        check(claims.stream().filter(c -> c.status() == ClaimStatus.APPROVED).count() == 1
                && claims.stream().filter(c -> c.status() == ClaimStatus.REJECTED).count() == 1,
                "Approving a claim must reject its competitor.");
        check(service.items(finder).get(0).status() == ItemStatus.RETURNED,
                "The item must be returned after approval.");
        check(service.items(first).isEmpty(), "Returned items must leave the public board.");

        long nextItem = publishFoundItem(service, admin, finder, "Notebook");
        service.claim(second, nextItem, "My name is inside the cover.");
        service.closeItem(admin, nextItem);
        Claim closedClaim = service.claims(second).stream().filter(c -> c.itemId() == nextItem)
                .findFirst().orElseThrow();
        check(closedClaim.status() == ClaimStatus.REJECTED, "Closing an item must reject pending claims.");
        expectDenied(() -> service.reviewClaim(admin, closedClaim.id(), true));
        System.out.println("Passed claim decision, account access, and item closure checks.");
    }

    private static long publishFoundItem(LostFoundService service, User admin, User finder, String title) {
        service.report(finder, ReportType.FOUND, title, "Supplies", "Library", LocalDate.now(), "Left on a desk.");
        long item = service.items(finder).get(0).id();
        service.reviewItem(admin, item, true);
        return item;
    }

    private static Callable<Boolean> approveAtStart(LostFoundService service, User admin, long claim,
                                                    CountDownLatch start) {
        return () -> {
            start.await();
            try {
                service.reviewClaim(admin, claim, true);
                return true;
            } catch (IllegalArgumentException denied) {
                return false;
            }
        };
    }

    private static void expectDenied(Runnable operation) {
        try {
            operation.run();
        } catch (IllegalArgumentException denied) {
            return;
        }
        throw new AssertionError("The operation should have been denied.");
    }

    private static void check(boolean passed, String message) {
        if (!passed) {
            throw new AssertionError(message);
        }
    }
}
