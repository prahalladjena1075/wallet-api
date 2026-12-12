package wallet;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** All wallet rules live here. Money is stored in paise (long), never float. */
public class WalletService {

    public static class Account {
        public final String id;
        long balance; // paise; only touched while holding this account's lock
        Account(String id) { this.id = id; }
    }

    public record Receipt(String from, String to, long amount, long fromBalance, long toBalance) {}

    private final ConcurrentHashMap<String, Account> accounts = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Receipt> idempotency = new ConcurrentHashMap<>();

    public Account createAccount() {
        Account a = new Account(UUID.randomUUID().toString().substring(0, 8));
        accounts.put(a.id, a);
        return a;
    }

    public long balance(String id) {
        Account a = find(id);
        synchronized (a) { return a.balance; }
    }

    public long deposit(String id, long amount) {
        if (amount <= 0) throw new WalletException(400, "amount must be positive (in paise)");
        Account a = find(id);
        synchronized (a) {
            a.balance = Math.addExact(a.balance, amount);
            return a.balance;
        }
    }

    /** Same idempotency key = same result, money moves only once. Key is optional. */
    public Receipt transfer(String from, String to, long amount, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) return doTransfer(from, to, amount);
        // computeIfAbsent is atomic per key: two parallel requests with one key run once.
        // If the transfer is refused (exception), nothing is stored, so the client can retry.
        return idempotency.computeIfAbsent(idempotencyKey, k -> doTransfer(from, to, amount));
    }

    private Receipt doTransfer(String fromId, String toId, long amount) {
        if (amount <= 0) throw new WalletException(400, "amount must be positive (in paise)");
        if (fromId.equals(toId)) throw new WalletException(400, "cannot transfer to the same account");
        Account from = find(fromId);
        Account to = find(toId);

        // Always lock in the same order (by id) so two opposite transfers can't deadlock.
        Account first = fromId.compareTo(toId) < 0 ? from : to;
        Account second = first == from ? to : from;

        synchronized (first) {
            synchronized (second) {
                if (from.balance < amount) throw new WalletException(422, "insufficient balance");
                from.balance -= amount;
                to.balance = Math.addExact(to.balance, amount);
                return new Receipt(fromId, toId, amount, from.balance, to.balance);
            }
        }
    }

    private Account find(String id) {
        Account a = accounts.get(id);
        if (a == null) throw new WalletException(404, "account not found: " + id);
        return a;
    }
}
