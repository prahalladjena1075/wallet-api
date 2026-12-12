package wallet;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

/** Plain-Java tests (no framework). Run with ./test.sh. Exits non-zero on failure. */
public class WalletServiceTest {
    static int passed = 0;

    public static void main(String[] args) throws Exception {
        transferThatWorks();
        transferThatIsRefused();
        sameIdempotencyKeyMovesMoneyOnce();
        concurrentTransfersKeepTotalMoneyConstant();
        System.out.println("\nAll " + passed + " tests passed.");
    }

    static void transferThatWorks() {
        var s = new WalletService();
        var a = s.createAccount(); var b = s.createAccount();
        s.deposit(a.id, 10_000);
        s.transfer(a.id, b.id, 2_500, null);
        check(s.balance(a.id) == 7_500 && s.balance(b.id) == 2_500, "transfer that works");
    }

    static void transferThatIsRefused() {
        var s = new WalletService();
        var a = s.createAccount(); var b = s.createAccount();
        s.deposit(a.id, 1_000);
        try {
            s.transfer(a.id, b.id, 1_001, null);
            check(false, "transfer that is refused (should have thrown)");
        } catch (WalletException e) {
            check(e.status == 422 && s.balance(a.id) == 1_000 && s.balance(b.id) == 0,
                    "transfer that is refused (balance unchanged)");
        }
    }

    static void sameIdempotencyKeyMovesMoneyOnce() {
        var s = new WalletService();
        var a = s.createAccount(); var b = s.createAccount();
        s.deposit(a.id, 5_000);
        s.transfer(a.id, b.id, 1_000, "key-1");
        s.transfer(a.id, b.id, 1_000, "key-1"); // retry
        check(s.balance(a.id) == 4_000 && s.balance(b.id) == 1_000, "idempotency key applies once");
    }

    static void concurrentTransfersKeepTotalMoneyConstant() throws Exception {
        var s = new WalletService();
        var a = s.createAccount(); var b = s.createAccount();
        s.deposit(a.id, 100_000); s.deposit(b.id, 100_000);

        ExecutorService pool = Executors.newFixedThreadPool(16);
        List<Future<?>> jobs = new ArrayList<>();
        for (int i = 0; i < 5_000; i++) {
            final boolean forward = i % 2 == 0;
            jobs.add(pool.submit(() -> {
                try {
                    if (forward) s.transfer(a.id, b.id, 37, null);
                    else s.transfer(b.id, a.id, 41, null);
                } catch (WalletException ignored) { /* refused is fine */ }
            }));
        }
        for (Future<?> f : jobs) f.get();
        pool.shutdown();

        long total = s.balance(a.id) + s.balance(b.id);
        check(total == 200_000 && s.balance(a.id) >= 0 && s.balance(b.id) >= 0,
                "concurrent transfers: no money created or lost");
    }

    static void check(boolean ok, String name) {
        if (!ok) { System.out.println("FAIL: " + name); System.exit(1); }
        System.out.println("PASS: " + name);
        passed++;
    }
}
